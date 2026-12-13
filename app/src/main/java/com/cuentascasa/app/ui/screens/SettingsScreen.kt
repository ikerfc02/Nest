package com.cuentascasa.app.ui.screens

import android.Manifest
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.cuentascasa.app.R
import com.cuentascasa.app.data.AppUpdater
import com.cuentascasa.app.data.CardAccount
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.NotificationPrefs
import com.cuentascasa.app.data.TransactionType
import com.cuentascasa.app.data.UpdateCheckResult
import com.cuentascasa.app.domain.Money
import kotlinx.coroutines.launch
import com.cuentascasa.app.notifications.FinanceNotifications
import com.cuentascasa.app.ui.MainViewModel
import com.cuentascasa.app.ui.theme.AppColors
import com.cuentascasa.app.ui.theme.Button
import com.cuentascasa.app.ui.theme.CategoryDot
import com.cuentascasa.app.ui.theme.OutlinedButton
import com.cuentascasa.app.ui.theme.categoryLabel
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import java.time.LocalDate

/**
 * Settings: notification toggles, backup export/import, and custom category management.
 *
 * Files are chosen with the system document picker (no storage permission needed),
 * so a backup can be saved to Drive, sent to another phone, etc.
 */
@Composable
fun SettingsScreen(viewModel: MainViewModel, onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val cards by viewModel.cards.collectAsStateWithLifecycle()
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val householdId by viewModel.householdId.collectAsStateWithLifecycle()
    val authError by viewModel.authError.collectAsStateWithLifecycle()
    val importFeedback by viewModel.importFeedback.collectAsStateWithLifecycle()
    val preferDescriptionTitle by viewModel.preferDescriptionTitle.collectAsStateWithLifecycle()
    val prefs = remember { NotificationPrefs(context) }
    val scope = rememberCoroutineScope()
    val (_, currentVersionName) = remember { AppUpdater.currentVersion(context) }
    var checkingUpdate by remember { mutableStateOf(false) }
    var downloadingUpdate by remember { mutableStateOf(false) }
    var updateResult by remember { mutableStateOf<UpdateCheckResult?>(null) }

    var emailInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var joinCodeInput by remember { mutableStateOf("") }

    var weeklyEnabled by remember { mutableStateOf(prefs.weeklyReminderEnabled) }
    var monthlyEnabled by remember { mutableStateOf(prefs.monthlySummaryEnabled) }
    var budgetReminderEnabled by remember { mutableStateOf(prefs.budgetReminderEnabled) }
    var biometricEnabled by remember { mutableStateOf(prefs.biometricLockEnabled) }
    var pendingPermissionAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var pendingImport by remember { mutableStateOf<Uri?>(null) }
    var editingCategory by remember { mutableStateOf<CategoryEntity?>(null) }
    var showNewCategory by remember { mutableStateOf(false) }
    var editingCard by remember { mutableStateOf<CardAccount?>(null) }
    var showNewCard by remember { mutableStateOf(false) }
    var showTemplateImport by remember { mutableStateOf(false) }
    var templateText by remember { mutableStateOf("") }

    val catNames = categories.associate { it.id to categoryLabel(it) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            pendingPermissionAction?.invoke()
        }
        pendingPermissionAction = null
    }

    fun requestOrRun(action: () -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !FinanceNotifications.canPost(context)) {
            pendingPermissionAction = action
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) viewModel.exportBackup(uri, resolver)
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportCsv(uri, resolver, catNames)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        pendingImport = uri // confirmed in the dialog below before touching any data
    }
    val templateFileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()?.let { text ->
                templateText = text
            }
        }
    }
    val googleSignInLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        try {
            val token = task.getResult(ApiException::class.java).idToken
            if (token != null) {
                viewModel.signInWithGoogleToken(token)
            } else {
                viewModel.setAuthError(context.getString(R.string.cloud_google_sha_error))
            }
        } catch (e: ApiException) {
            val msg = if (e.statusCode == 10) {
                context.getString(R.string.cloud_google_sha_error)
            } else {
                e.localizedMessage ?: "Google Sign-In error (${e.statusCode})"
            }
            viewModel.setAuthError(msg)
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Text(
                stringResource(R.string.nav_settings),
                fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
            )
        }

        // Cloud account & sync
        Text(stringResource(R.string.settings_cloud), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        if (!viewModel.isCloudConfigured) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Text(
                    stringResource(R.string.cloud_not_configured),
                    Modifier.padding(14.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.Muted,
                )
            }
        } else if (currentUser != null) {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.cloud_signed_in_as, currentUser?.email ?: currentUser?.uid ?: ""),
                        fontWeight = FontWeight.SemiBold,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.syncNow() }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.cloud_sync_now))
                        }
                        OutlinedButton(onClick = { viewModel.signOutCloud() }, modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.cloud_sign_out))
                        }
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.household_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (householdId != null) {
                        Text(
                            stringResource(R.string.household_code_label, householdId ?: ""),
                            fontWeight = FontWeight.ExtraBold,
                            color = AppColors.Purple,
                        )
                        Text(stringResource(R.string.household_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        OutlinedButton(onClick = { viewModel.leaveHousehold() }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.household_leave))
                        }
                    } else {
                        Text(stringResource(R.string.household_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                        Button(onClick = { viewModel.createHousehold() }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.household_create))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = joinCodeInput,
                                onValueChange = { joinCodeInput = it.uppercase() },
                                label = { Text(stringResource(R.string.household_join_hint)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(
                                onClick = {
                                    if (joinCodeInput.isNotBlank()) {
                                        viewModel.joinHousehold(joinCodeInput)
                                        joinCodeInput = ""
                                    }
                                },
                            ) { Text(stringResource(R.string.household_join)) }
                        }
                        authError?.let { err ->
                            Text(err, style = MaterialTheme.typography.bodySmall, color = AppColors.Salmon)
                        }
                    }
                }
            }
        } else {
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.cloud_sign_in_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                    Button(
                        onClick = {
                            val clientIdRes = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                            if (clientIdRes == 0) {
                                viewModel.setAuthError(context.getString(R.string.cloud_google_sha_error))
                            } else {
                                val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                    .requestIdToken(context.getString(clientIdRes))
                                    .requestEmail()
                                    .build()
                                googleSignInLauncher.launch(GoogleSignIn.getClient(context, gso).signInIntent)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.cloud_sign_in_google)) }
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it },
                        label = { Text(stringResource(R.string.cloud_email)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = { passwordInput = it },
                        label = { Text(stringResource(R.string.cloud_password)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    authError?.let { err ->
                        Text(err, style = MaterialTheme.typography.bodySmall, color = AppColors.Salmon)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { if (emailInput.isNotBlank() && passwordInput.isNotBlank()) viewModel.signInCloud(emailInput, passwordInput) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.cloud_sign_in)) }
                        OutlinedButton(
                            onClick = { if (emailInput.isNotBlank() && passwordInput.isNotBlank()) viewModel.registerCloud(emailInput, passwordInput) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(R.string.cloud_register)) }
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        // Notifications
        Text(stringResource(R.string.settings_notifications), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        NotificationToggleCard(
            title = stringResource(R.string.notif_monthly_setting_title),
            subtitle = stringResource(R.string.notif_monthly_setting_desc),
            checked = monthlyEnabled,
            onCheckedChange = { enable ->
                if (enable) {
                    requestOrRun {
                        monthlyEnabled = true
                        prefs.monthlySummaryEnabled = true
                        FinanceNotifications.syncSchedule(context)
                    }
                } else {
                    monthlyEnabled = false
                    prefs.monthlySummaryEnabled = false
                    FinanceNotifications.syncSchedule(context)
                }
            },
        )
        NotificationToggleCard(
            title = stringResource(R.string.notif_weekly_setting_title),
            subtitle = stringResource(R.string.notif_weekly_setting_desc),
            checked = weeklyEnabled,
            onCheckedChange = { enable ->
                if (enable) {
                    requestOrRun {
                        weeklyEnabled = true
                        prefs.weeklyReminderEnabled = true
                        FinanceNotifications.syncSchedule(context)
                    }
                } else {
                    weeklyEnabled = false
                    prefs.weeklyReminderEnabled = false
                    FinanceNotifications.syncSchedule(context)
                }
            },
        )
        NotificationToggleCard(
            title = stringResource(R.string.notif_budget_setting_title),
            subtitle = stringResource(R.string.notif_budget_setting_desc),
            checked = budgetReminderEnabled,
            onCheckedChange = { enable ->
                if (enable) {
                    requestOrRun {
                        budgetReminderEnabled = true
                        prefs.budgetReminderEnabled = true
                        FinanceNotifications.syncSchedule(context)
                    }
                } else {
                    budgetReminderEnabled = false
                    prefs.budgetReminderEnabled = false
                    FinanceNotifications.syncSchedule(context)
                }
            },
        )

        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_cards), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = { showNewCard = true }) { Text("+ ${stringResource(R.string.action_add_card)}") }
        }
        if (cards.isEmpty()) {
            Text(stringResource(R.string.settings_cards_empty), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        } else {
            cards.forEach { card ->
                Card(
                    Modifier.fillMaxWidth().clickable { editingCard = card },
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("💳 ${card.name}", fontWeight = FontWeight.SemiBold)
                        Text(
                            if (card.monthlyBudgetCents > 0) Money.format(card.monthlyBudgetCents) else Money.format(card.initialBalanceCents),
                            style = MaterialTheme.typography.labelSmall,
                            color = AppColors.Muted,
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_security), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        NotificationToggleCard(
            title = stringResource(R.string.settings_biometric_title),
            subtitle = stringResource(R.string.settings_biometric_desc),
            checked = biometricEnabled,
            onCheckedChange = { enable ->
                biometricEnabled = enable
                prefs.biometricLockEnabled = enable
            },
        )

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_list_title_header), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(R.string.settings_list_title_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !preferDescriptionTitle,
                onClick = { viewModel.setPreferDescriptionTitle(false) },
                label = { Text(stringResource(R.string.settings_title_category)) },
            )
            FilterChip(
                selected = preferDescriptionTitle,
                onClick = { viewModel.setPreferDescriptionTitle(true) },
                label = { Text(stringResource(R.string.settings_title_description)) },
            )
        }

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_backup), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(R.string.settings_backup_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        Button(
            onClick = { exportLauncher.launch("nest-${LocalDate.now()}.json") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_export)) }
        OutlinedButton(
            onClick = { csvLauncher.launch("nest-${LocalDate.now()}.csv") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_export_csv)) }
        OutlinedButton(
            onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_import)) }
        OutlinedButton(
            onClick = { showTemplateImport = true },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_import_template)) }

        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.settings_updates), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
        Text(stringResource(R.string.settings_current_version, currentVersionName), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
        OutlinedButton(
            onClick = {
                if (!checkingUpdate) {
                    checkingUpdate = true
                    scope.launch {
                        updateResult = AppUpdater.checkForUpdate(context)
                        checkingUpdate = false
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(if (checkingUpdate) R.string.settings_checking_update else R.string.settings_check_update))
        }

        Text(stringResource(R.string.settings_currency_note), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)

        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings_categories), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold)
            TextButton(onClick = { showNewCategory = true }) { Text(stringResource(R.string.cat_add_button)) }
        }
        categories.forEach { category ->
            Card(
                Modifier.fillMaxWidth().clickable { editingCategory = category },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        CategoryDot(category, size = 12.dp)
                        Text(categoryLabel(category), Modifier.padding(start = 10.dp), fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        stringResource(if (category.type == TransactionType.EXPENSE) R.string.type_expense else R.string.type_income),
                        style = MaterialTheme.typography.labelSmall,
                        color = AppColors.Muted,
                    )
                }
            }
        }
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text(stringResource(R.string.import_confirm_title)) },
            text = { Text(stringResource(R.string.import_confirm_text)) },
            confirmButton = {
                TextButton(onClick = { viewModel.importBackup(uri, resolver); pendingImport = null }) {
                    Text(stringResource(R.string.settings_import))
                }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    if (showTemplateImport) {
        AlertDialog(
            onDismissRequest = { showTemplateImport = false },
            title = { Text(stringResource(R.string.settings_import_template)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.template_import_hint), style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
                    OutlinedButton(
                        onClick = { templateFileLauncher.launch(arrayOf("text/*", "text/csv", "text/tab-separated-values")) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(R.string.template_pick_file)) }
                    OutlinedTextField(
                        value = templateText,
                        onValueChange = { templateText = it },
                        label = { Text(stringResource(R.string.template_paste_label)) },
                        minLines = 4,
                        maxLines = 8,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val lookup = buildMap {
                        categories.forEach { cat ->
                            catNames[cat.id]?.lowercase()?.let { put(it, cat.id) }
                            cat.builtInKey?.lowercase()?.let { put(it, cat.id) }
                        }
                    }
                    viewModel.importTemplateText(templateText, lookup)
                    templateText = ""
                    showTemplateImport = false
                }) { Text(stringResource(R.string.settings_import)) }
            },
            dismissButton = {
                TextButton(onClick = { showTemplateImport = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    importFeedback?.let { fb ->
        AlertDialog(
            onDismissRequest = { viewModel.clearImportFeedback() },
            title = {
                Text(stringResource(if (fb.success) R.string.import_result_ok_title else R.string.import_result_err_title))
            },
            text = {
                val msg = when {
                    !fb.success -> stringResource(R.string.import_result_err_body)
                    fb.isJsonBackup -> stringResource(R.string.msg_import_ok)
                    else -> stringResource(
                        R.string.import_result_ok_body,
                        fb.transactions,
                        fb.budgets,
                        fb.planned,
                        fb.goals,
                    )
                }
                Text(msg)
            },
            confirmButton = {
                TextButton(onClick = { viewModel.clearImportFeedback() }) {
                    Text(stringResource(R.string.action_ok))
                }
            },
        )
    }

    if (showNewCard || editingCard != null) {
        CardEditorDialog(
            existing = editingCard,
            onSave = { card ->
                viewModel.saveCard(card)
                showNewCard = false
                editingCard = null
            },
            onDelete = editingCard?.let { current ->
                { viewModel.deleteCard(current); editingCard = null }
            },
            onDismiss = {
                showNewCard = false
                editingCard = null
            },
        )
    }

    if (showNewCategory) {
        CategoryEditorDialog(
            existing = null,
            onSave = { viewModel.saveCategory(it); showNewCategory = false },
            onDismiss = { showNewCategory = false },
        )
    }

    editingCategory?.let { cat ->
        CategoryEditorDialog(
            existing = cat,
            onSave = { viewModel.saveCategory(it); editingCategory = null },
            onDelete = { viewModel.deleteCategory(it); editingCategory = null },
            onDismiss = { editingCategory = null },
        )
    }

    updateResult?.let { res ->
        AlertDialog(
            onDismissRequest = { if (!downloadingUpdate) updateResult = null },
            title = {
                Text(
                    stringResource(
                        when (res) {
                            is UpdateCheckResult.UpToDate -> R.string.update_up_to_date_title
                            is UpdateCheckResult.Available -> R.string.update_available_title
                            is UpdateCheckResult.Error -> R.string.update_error_title
                        },
                    ),
                )
            },
            text = {
                val msg = when (res) {
                    is UpdateCheckResult.UpToDate -> stringResource(R.string.update_up_to_date_body, res.currentName)
                    is UpdateCheckResult.Available -> buildString {
                        append(stringResource(R.string.update_available_body, res.remote.versionName))
                        if (res.remote.notes.isNotBlank()) {
                            append("\n\n")
                            append(res.remote.notes)
                        }
                        if (downloadingUpdate) {
                            append("\n\n")
                            append(stringResource(R.string.update_downloading))
                        }
                    }
                    is UpdateCheckResult.Error -> res.message
                }
                Text(msg)
            },
            confirmButton = {
                when (res) {
                    is UpdateCheckResult.Available -> {
                        TextButton(
                            enabled = !downloadingUpdate,
                            onClick = {
                                downloadingUpdate = true
                                scope.launch {
                                    val dl = AppUpdater.downloadAndInstall(context, res.remote.apkUrl)
                                    downloadingUpdate = false
                                    if (dl.isFailure) {
                                        updateResult = UpdateCheckResult.Error(dl.exceptionOrNull()?.localizedMessage ?: "Download error")
                                    } else {
                                        updateResult = null
                                    }
                                }
                            },
                        ) { Text(stringResource(R.string.update_install_now)) }
                    }
                    else -> {
                        TextButton(onClick = { updateResult = null }) { Text(stringResource(R.string.action_ok)) }
                    }
                }
            },
            dismissButton = {
                if (res is UpdateCheckResult.Available && !downloadingUpdate) {
                    TextButton(onClick = { updateResult = null }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }
}

@Composable
private fun NotificationToggleCard(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = AppColors.Surface),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AppColors.Muted)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}
