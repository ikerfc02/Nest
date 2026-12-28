package com.cuentascasa.app.data.cloud

import android.content.Context
import com.cuentascasa.app.data.backup.BackupCodec
import com.cuentascasa.app.data.backup.BackupData
import com.cuentascasa.app.data.backup.BudgetBackup
import com.cuentascasa.app.data.backup.CardBackup
import com.cuentascasa.app.data.backup.CardBudgetBackup
import com.cuentascasa.app.data.backup.MonthlyCardTotalBudgetBackup
import com.cuentascasa.app.data.backup.CategoryBackup
import com.cuentascasa.app.data.backup.PlannedExpenseBackup
import com.cuentascasa.app.data.backup.RecurringBackup
import com.cuentascasa.app.data.backup.SavingsGoalBackup
import com.cuentascasa.app.data.backup.TransactionBackup
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.time.Instant

/**
 * Optional Firebase Auth + Firestore synchronization.
 *
 * When `app/google-services.json` is absent, [isConfigured] is false and all
 * methods are safe no-ops so the app continues working 100% locally.
 *
 * Reads and writes the exact same `users/{uid}/nest/state` document used by
 * the Nest Web PWA.
 */
class CloudSync(context: Context) {

    /** True when Firebase was initialized via `google-services.json`. */
    val isConfigured: Boolean = FirebaseApp.getApps(context).isNotEmpty() ||
        runCatching { FirebaseApp.initializeApp(context) != null }.getOrDefault(false)

    private val auth: FirebaseAuth? = if (isConfigured) FirebaseAuth.getInstance() else null
    private val firestore: FirebaseFirestore? = if (isConfigured) FirebaseFirestore.getInstance() else null

    private val _currentUser = MutableStateFlow<FirebaseUser?>(auth?.currentUser)

    /** Currently signed-in Firebase user, or null. */
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    private val _householdId = MutableStateFlow<String?>(null)

    /** Active 6-character shared household code, or null for personal workspace. */
    val householdId: StateFlow<String?> = _householdId.asStateFlow()

    private var userDocRegistration: ListenerRegistration? = null
    private var snapshotRegistration: ListenerRegistration? = null
    private var lastPushedExportedAt: String? = null

    init {
        auth?.addAuthStateListener { firebaseAuth ->
            _currentUser.value = firebaseAuth.currentUser
        }
    }

    /** Signs in with email and password. Throws on failure. */
    suspend fun signIn(email: String, password: String) {
        val a = auth ?: error("Firebase not configured")
        a.signInWithEmailAndPassword(email.trim(), password).await()
    }

    /** Signs in with a Google ID token obtained from Google Sign-In. */
    suspend fun signInWithGoogleToken(idToken: String) {
        val a = auth ?: error("Firebase not configured")
        a.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    /** Creates a new account with email and password. Throws on failure. */
    suspend fun register(email: String, password: String) {
        val a = auth ?: error("Firebase not configured")
        a.createUserWithEmailAndPassword(email.trim(), password).await()
    }

    /** Signs out and stops listening for remote updates. */
    fun signOut() {
        stopListening()
        _householdId.value = null
        auth?.signOut()
    }

    private fun stateRef(uid: String, hid: String?): DocumentReference? {
        val db = firestore ?: return null
        return if (hid != null) {
            db.collection("households").document(hid).collection("nest").document("state")
        } else {
            db.collection("users").document(uid).collection("nest").document("state")
        }
    }

    /**
     * Listens to `users/{uid}` for `householdId` changes and automatically switches
     * the active workspace listener between personal and shared household state.
     */
    fun startListening(
        uid: String,
        onRemoteData: (BackupData) -> Unit,
        onCloudEmpty: () -> Unit,
    ) {
        stopListening()
        val db = firestore ?: return
        userDocRegistration = db.collection("users").document(uid).addSnapshotListener { snap, err ->
            if (err != null) return@addSnapshotListener
            val hid = snap?.getString("householdId")
            _householdId.value = hid
            listenWorkspace(uid, hid, onRemoteData, onCloudEmpty)
        }
    }

    private fun listenWorkspace(
        uid: String,
        hid: String?,
        onRemoteData: (BackupData) -> Unit,
        onCloudEmpty: () -> Unit,
    ) {
        snapshotRegistration?.remove()
        val ref = stateRef(uid, hid) ?: return
        snapshotRegistration = ref.addSnapshotListener { snap, error ->
            if (error != null || snap == null) return@addSnapshotListener
            if (!snap.exists()) {
                if (hid == null) onCloudEmpty()
                return@addSnapshotListener
            }
            val map = snap.data ?: return@addSnapshotListener
            val remoteExportedAt = map["exportedAt"] as? String
            if (remoteExportedAt != null && remoteExportedAt == lastPushedExportedAt) {
                return@addSnapshotListener
            }
            runCatching { mapToBackup(map) }.getOrNull()?.let(onRemoteData)
        }
    }

    /** Stops listening for remote Firestore updates. */
    fun stopListening() {
        userDocRegistration?.remove()
        userDocRegistration = null
        snapshotRegistration?.remove()
        snapshotRegistration = null
    }

    /** Uploads [data] to the active workspace (`users/{uid}` or `households/{id}`). */
    suspend fun push(data: BackupData) {
        val uid = auth?.currentUser?.uid ?: return
        val ref = stateRef(uid, _householdId.value) ?: return
        val timestamp = Instant.now().toString()
        lastPushedExportedAt = timestamp
        val stamped = data.copy(formatVersion = BackupCodec.CURRENT_VERSION, exportedAt = timestamp)
        ref.set(backupToMap(stamped)).await()
    }

    /** Creates a new shared household with a 6-character code seeded with [currentData]. */
    suspend fun createHousehold(currentData: BackupData): String {
        val uid = auth?.currentUser?.uid ?: error("Not signed in")
        val db = firestore ?: error("Firestore not configured")
        val code = buildString {
            repeat(6) { append(CODE_CHARS.random()) }
        }
        val timestamp = Instant.now().toString()
        lastPushedExportedAt = timestamp
        val stamped = currentData.copy(formatVersion = BackupCodec.CURRENT_VERSION, exportedAt = timestamp)
        db.collection("households").document(code).set(
            mapOf("members" to listOf(uid), "createdBy" to uid, "createdAt" to timestamp),
        ).await()
        db.collection("households").document(code).collection("nest").document("state")
            .set(backupToMap(stamped))
            .await()
        db.collection("users").document(uid).set(mapOf("householdId" to code), SetOptions.merge()).await()
        return code
    }

    /** Joins an existing shared household by its 6-character [rawCode]. */
    suspend fun joinHousehold(rawCode: String): String {
        val uid = auth?.currentUser?.uid ?: error("Not signed in")
        val db = firestore ?: error("Firestore not configured")
        val code = rawCode.trim().uppercase()
        require(code.isNotEmpty())
        val hRef = db.collection("households").document(code)
        val snap = hRef.get().await()
        if (!snap.exists()) error("NOT_FOUND")
        hRef.update("members", FieldValue.arrayUnion(uid)).await()
        db.collection("users").document(uid).set(mapOf("householdId" to code), SetOptions.merge()).await()
        return code
    }

    /** Leaves the current shared household and returns to the user's personal workspace. */
    suspend fun leaveHousehold() {
        val uid = auth?.currentUser?.uid ?: return
        val db = firestore ?: return
        val hid = _householdId.value ?: return
        runCatching { db.collection("households").document(hid).update("members", FieldValue.arrayRemove(uid)).await() }
        db.collection("users").document(uid).set(mapOf("householdId" to null), SetOptions.merge()).await()
    }

    private companion object {
        const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    }

    private fun backupToMap(data: BackupData): Map<String, Any?> = mapOf(
        "formatVersion" to data.formatVersion,
        "exportedAt" to data.exportedAt,
        "categories" to data.categories.map { c ->
            mapOf(
                "id" to c.id,
                "type" to c.type,
                "colorHex" to c.colorHex,
                "builtInKey" to c.builtInKey,
                "customName" to c.customName,
            )
        },
        "transactions" to data.transactions.map { t ->
            mapOf(
                "id" to t.id,
                "amountCents" to t.amountCents,
                "type" to t.type,
                "categoryId" to t.categoryId,
                "date" to t.date,
                "note" to t.note,
                "recurringId" to t.recurringId,
                "paymentMethod" to t.paymentMethod,
                "cardId" to t.cardId,
                "plannedExpenseId" to t.plannedExpenseId,
            )
        },
        "recurringRules" to data.recurringRules.map { r ->
            mapOf(
                "id" to r.id,
                "amountCents" to r.amountCents,
                "type" to r.type,
                "categoryId" to r.categoryId,
                "note" to r.note,
                "frequency" to r.frequency,
                "nextDate" to r.nextDate,
                "endDate" to r.endDate,
                "active" to r.active,
                "activeMonthsMask" to r.activeMonthsMask,
                "paymentMethod" to r.paymentMethod,
                "cardId" to r.cardId,
                "isEstimated" to r.isEstimated,
            )
        },
        "budgets" to data.budgets.map { b ->
            mapOf(
                "categoryId" to b.categoryId,
                "yearMonth" to b.yearMonth,
                "limitCents" to b.limitCents,
                "rollover" to b.rollover,
                "sortOrder" to b.sortOrder,
            )
        },
        "savingsGoals" to data.savingsGoals.map { g ->
            mapOf(
                "id" to g.id,
                "name" to g.name,
                "targetCents" to g.targetCents,
                "savedCents" to g.savedCents,
                "colorHex" to g.colorHex,
            )
        },
        "cards" to data.cards.map { c ->
            mapOf(
                "id" to c.id,
                "name" to c.name,
                "initialBalanceCents" to c.initialBalanceCents,
                "monthlyBudgetCents" to c.monthlyBudgetCents,
                "colorHex" to c.colorHex,
            )
        },
        "cardBudgets" to data.cardBudgets.map { cb ->
            mapOf(
                "cardId" to cb.cardId,
                "yearMonth" to cb.yearMonth,
                "limitCents" to cb.limitCents,
            )
        },
        "monthlyCardTotalBudgets" to data.monthlyCardTotalBudgets.map { mcb ->
            mapOf(
                "yearMonth" to mcb.yearMonth,
                "limitCents" to mcb.limitCents,
            )
        },
        "plannedExpenses" to data.plannedExpenses.map { p ->
            mapOf(
                "id" to p.id,
                "title" to p.title,
                "estimatedCents" to p.estimatedCents,
                "categoryId" to p.categoryId,
                "targetDate" to p.targetDate,
                "paymentMethod" to p.paymentMethod,
                "cardId" to p.cardId,
                "yearMonth" to p.yearMonth,
            )
        },
    )

    @Suppress("UNCHECKED_CAST")
    private fun mapToBackup(map: Map<String, Any?>): BackupData {
        val categories = (map["categories"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            CategoryBackup(
                id = (m["id"] as Number).toLong(),
                type = m["type"] as String,
                colorHex = (m["colorHex"] as Number).toLong(),
                builtInKey = m["builtInKey"] as? String,
                customName = m["customName"] as? String,
            )
        }
        val transactions = (map["transactions"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            TransactionBackup(
                id = (m["id"] as Number).toLong(),
                amountCents = (m["amountCents"] as Number).toLong(),
                type = m["type"] as String,
                category = (m["category"] as? String) ?: "",
                categoryId = (m["categoryId"] as? Number)?.toLong(),
                date = (m["date"] as Number).toLong(),
                note = (m["note"] as? String) ?: "",
                recurringId = (m["recurringId"] as? Number)?.toLong(),
                paymentMethod = (m["paymentMethod"] as? String) ?: "CASH",
                cardId = (m["cardId"] as? Number)?.toLong(),
                plannedExpenseId = (m["plannedExpenseId"] as? Number)?.toLong(),
            )
        }
        val rules = (map["recurringRules"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            RecurringBackup(
                id = (m["id"] as Number).toLong(),
                amountCents = (m["amountCents"] as Number).toLong(),
                type = m["type"] as String,
                category = (m["category"] as? String) ?: "",
                categoryId = (m["categoryId"] as? Number)?.toLong(),
                note = (m["note"] as? String) ?: "",
                frequency = m["frequency"] as String,
                nextDate = (m["nextDate"] as? Number)?.toLong(),
                endDate = (m["endDate"] as? Number)?.toLong(),
                active = (m["active"] as? Boolean) ?: true,
                activeMonthsMask = (m["activeMonthsMask"] as? Number)?.toInt() ?: 0xFFF,
                paymentMethod = (m["paymentMethod"] as? String) ?: "CASH",
                cardId = (m["cardId"] as? Number)?.toLong(),
                isEstimated = (m["isEstimated"] as? Boolean) ?: false,
            )
        }
        val budgets = (map["budgets"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            BudgetBackup(
                category = (m["category"] as? String) ?: "",
                categoryId = (m["categoryId"] as? Number)?.toLong(),
                yearMonth = m["yearMonth"] as? String,
                limitCents = (m["limitCents"] as Number).toLong(),
                rollover = (m["rollover"] as? Boolean) ?: false,
                rolloverStartMonth = m["rolloverStartMonth"] as? String,
                sortOrder = (m["sortOrder"] as? Number)?.toInt() ?: 0,
            )
        }
        val goals = (map["savingsGoals"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            SavingsGoalBackup(
                id = (m["id"] as Number).toLong(),
                name = m["name"] as String,
                targetCents = (m["targetCents"] as Number).toLong(),
                savedCents = (m["savedCents"] as? Number)?.toLong() ?: 0L,
                colorHex = (m["colorHex"] as Number).toLong(),
            )
        }
        val cards = (map["cards"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            CardBackup(
                id = (m["id"] as Number).toLong(),
                name = m["name"] as String,
                initialBalanceCents = (m["initialBalanceCents"] as? Number)?.toLong() ?: 0L,
                monthlyBudgetCents = (m["monthlyBudgetCents"] as? Number)?.toLong() ?: 0L,
                colorHex = (m["colorHex"] as? Number)?.toLong() ?: 0xFF8CC5E8L,
            )
        }
        val cardBudgets = (map["cardBudgets"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            CardBudgetBackup(
                cardId = (m["cardId"] as Number).toLong(),
                yearMonth = m["yearMonth"] as String,
                limitCents = (m["limitCents"] as Number).toLong(),
            )
        }
        val monthlyCardTotalBudgets = (map["monthlyCardTotalBudgets"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            MonthlyCardTotalBudgetBackup(
                yearMonth = m["yearMonth"] as String,
                limitCents = (m["limitCents"] as Number).toLong(),
            )
        }
        val planned = (map["plannedExpenses"] as? List<Map<String, Any?>>).orEmpty().map { m ->
            PlannedExpenseBackup(
                id = (m["id"] as Number).toLong(),
                title = m["title"] as String,
                estimatedCents = (m["estimatedCents"] as Number).toLong(),
                categoryId = (m["categoryId"] as Number).toLong(),
                targetDate = (m["targetDate"] as? Number)?.toLong(),
                paymentMethod = (m["paymentMethod"] as? String) ?: "CASH",
                cardId = (m["cardId"] as? Number)?.toLong(),
                yearMonth = (m["yearMonth"] as? String)?.takeIf { it.isNotBlank() } ?: java.time.YearMonth.now().toString(),
            )
        }
        return BackupData(
            formatVersion = (map["formatVersion"] as? Number)?.toInt() ?: BackupCodec.CURRENT_VERSION,
            exportedAt = (map["exportedAt"] as? String) ?: Instant.now().toString(),
            categories = categories,
            transactions = transactions,
            recurringRules = rules,
            budgets = budgets,
            savingsGoals = goals,
            cards = cards,
            cardBudgets = cardBudgets,
            monthlyCardTotalBudgets = monthlyCardTotalBudgets,
            plannedExpenses = planned,
        )
    }
}
