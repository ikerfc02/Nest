package com.cuentascasa.app.domain

import com.cuentascasa.app.data.Category
import com.cuentascasa.app.data.CategoryEntity
import com.cuentascasa.app.data.PaymentMethod
import com.cuentascasa.app.data.TransactionEntity
import com.cuentascasa.app.data.TransactionType
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

data class TemplateTransaction(
    val amountCents: Long,
    val type: TransactionType,
    val categoryName: String,
    val dateEpochDay: Long,
    val note: String,
    val paymentMethod: PaymentMethod,
)

data class TemplateBudget(
    val categoryName: String,
    val yearMonth: String,
    val limitCents: Long,
)

data class TemplatePlanned(
    val title: String,
    val estimatedCents: Long,
    val categoryName: String,
    val targetDateEpochDay: Long?,
)

data class TemplateGoal(
    val name: String,
    val savedCents: Long,
    val targetCents: Long,
)

data class TemplateImportResult(
    val transactions: List<TemplateTransaction>,
    val budgets: List<TemplateBudget>,
    val plannedExpenses: List<TemplatePlanned>,
    val savingsGoals: List<TemplateGoal>,
) {
    val isEmpty: Boolean
        get() = transactions.isEmpty() && budgets.isEmpty() && plannedExpenses.isEmpty() && savingsGoals.isEmpty()
}

/**
 * Parses rows copied from the user's Google Sheets / Excel template
 * (both simple 4/5-column daily rows and the full multi-table monthly sheet CSV)
 * as well as standard Nest CSV exports.
 */
object ExcelTemplateImporter {

    private val dateFormats = listOf(
        DateTimeFormatter.ISO_LOCAL_DATE,
        DateTimeFormatter.ofPattern("d/M/yyyy"),
        DateTimeFormatter.ofPattern("d/M/yy"),
        DateTimeFormatter.ofPattern("dd/MM/yyyy"),
    )

    private enum class LeftBudgetSection { NONE, FIXED, PLANNED, ENVELOPES }

    /**
     * Parses [rawText] into transactions, monthly budgets/envelopes, planned expenses, and savings goals.
     */
    fun parseFull(rawText: String, defaultDate: LocalDate = LocalDate.now().withDayOfMonth(1)): TemplateImportResult {
        val rows = rawText.lines().filter { it.isNotBlank() }.map { splitLine(it) }
        val transactions = ArrayList<TemplateTransaction>()
        val budgetsMap = LinkedHashMap<String, TemplateBudget>()
        val planned = ArrayList<TemplatePlanned>()
        val goals = ArrayList<TemplateGoal>()

        var monthDate = defaultDate
        for (cols in rows.take(3)) {
            if (cols.size >= 2 && cols[0].equals("Mes", ignoreCase = true)) {
                parseDate(cols[1])?.let { monthDate = it }
            }
        }
        val yearMonth = YearMonth.from(monthDate).toString()

        var leftSection = LeftBudgetSection.NONE
        var inIncomeSection = false
        var inDistSection = false
        var inGoalsSection = false

        for (cols in rows) {
            val col0 = cols.getOrElse(0) { "" }.trim()
            val col6 = cols.getOrElse(6) { "" }.trim()
            val col7 = cols.getOrElse(7) { "" }.trim()
            val col11 = cols.getOrElse(11) { "" }.trim()
            val col12 = cols.getOrElse(12) { "" }.trim()
            val col14 = cols.getOrElse(14) { "" }.trim()
            val col19 = cols.getOrElse(19) { "" }.trim()

            // 1. Daily expenses (cols 0..4) or standard Nest CSV
            val firstDate = parseDate(col0)
            val joinedLower = cols.joinToString(" ").lowercase()
            val isDailyHeader = col0.equals("día", ignoreCase = true) ||
                col0.equals("dia", ignoreCase = true) ||
                col0.equals("date", ignoreCase = true) ||
                joinedLower.startsWith("día fecha descripción")
            if (!isDailyHeader) {
                if (firstDate != null && cols.size >= 4 && (cols[1] == "EXPENSE" || cols[1] == "INCOME")) {
                    val type = TransactionType.valueOf(cols[1])
                    val cents = parseSignedCents(cols[3])
                    if (cents != null && cents != 0L) {
                        transactions.add(
                            TemplateTransaction(
                                amountCents = abs(cents),
                                type = if (cents < 0) TransactionType.EXPENSE else type,
                                categoryName = cols[2].trim(),
                                dateEpochDay = firstDate.toEpochDay(),
                                note = cols.getOrElse(4) { "" }.trim(),
                                paymentMethod = PaymentMethod.CARD,
                            ),
                        )
                    }
                } else {
                    val offset = if (firstDate != null) 0 else if (cols.size >= 4 && parseDate(cols[1]) != null) 1 else -1
                    if (offset >= 0) {
                        val d = parseDate(cols[offset])
                        val desc = cols.getOrElse(offset + 1) { "" }.trim()
                        val cents = parseSignedCents(cols.getOrElse(offset + 2) { "" })
                        val catRaw = cols.getOrElse(offset + 3) { "" }.trim()
                        if (d != null && cents != null && cents != 0L) {
                            transactions.add(
                                TemplateTransaction(
                                    amountCents = abs(cents),
                                    type = TransactionType.EXPENSE,
                                    categoryName = catRaw,
                                    dateEpochDay = d.toEpochDay(),
                                    note = desc,
                                    paymentMethod = PaymentMethod.CASH,
                                ),
                            )
                        }
                    }
                }
            }

            // 2. Left budget / planned / cash-envelopes table (cols 6..7)
            when {
                col6.equals("Categoría", ignoreCase = true) && col7.contains("Presupuesto", ignoreCase = true) -> {
                    leftSection = LeftBudgetSection.FIXED
                }
                col6.contains("Gastos previstos", ignoreCase = true) -> {
                    leftSection = LeftBudgetSection.PLANNED
                }
                col6.equals("Sobres efectivo", ignoreCase = true) -> {
                    leftSection = LeftBudgetSection.ENVELOPES
                }
                col6.contains("Sobres Aforro", ignoreCase = true) -> {
                    leftSection = LeftBudgetSection.NONE
                }
                leftSection == LeftBudgetSection.FIXED || leftSection == LeftBudgetSection.ENVELOPES -> {
                    val cents = parseSignedCents(col7)
                    if (col6.isNotBlank() && cents != null && cents > 0L) {
                        val key = col6.lowercase()
                        val prev = budgetsMap[key]
                        budgetsMap[key] = TemplateBudget(
                            categoryName = col6,
                            yearMonth = yearMonth,
                            limitCents = max(prev?.limitCents ?: 0L, cents),
                        )
                    }
                }
                leftSection == LeftBudgetSection.PLANNED -> {
                    val cents = parseSignedCents(col7)
                    if (col6.isNotBlank() && cents != null && cents > 0L) {
                        planned.add(
                            TemplatePlanned(
                                title = col6,
                                estimatedCents = cents,
                                categoryName = col6,
                                targetDateEpochDay = monthDate.toEpochDay(),
                            ),
                        )
                    }
                }
            }

            // 3. Income section (cols 11..12)
            if (col11.equals("Ingresos", ignoreCase = true)) {
                inIncomeSection = true
            } else if (inIncomeSection) {
                if (col11.startsWith("Total", ignoreCase = true) || col11.startsWith("Diñeiro", ignoreCase = true) || col11.startsWith("Dinero", ignoreCase = true)) {
                    inIncomeSection = false
                } else {
                    val cents = parseSignedCents(col12)
                    if (col11.isNotBlank() && cents != null && cents > 0L) {
                        transactions.add(
                            TemplateTransaction(
                                amountCents = cents,
                                type = TransactionType.INCOME,
                                categoryName = "SALARY",
                                dateEpochDay = monthDate.toEpochDay(),
                                note = col11,
                                paymentMethod = PaymentMethod.CARD,
                            ),
                        )
                    }
                }
            }

            // 4. Cash envelopes distribution (cols 14..17: Name | Hai | Engádese | Total)
            if (cols.getOrElse(15) { "" }.equals("Hai", ignoreCase = true) && cols.getOrElse(17) { "" }.equals("Total", ignoreCase = true)) {
                inDistSection = true
            } else if (inDistSection) {
                if (col14.startsWith("Total", ignoreCase = true) || col14.startsWith("Deixar", ignoreCase = true)) {
                    inDistSection = false
                } else if (col14.isNotBlank()) {
                    val total = parseSignedCents(cols.getOrElse(17) { "" })
                        ?: ((parseSignedCents(cols.getOrElse(15) { "" }) ?: 0L) + (parseSignedCents(cols.getOrElse(16) { "" }) ?: 0L))
                    if (total > 0L) {
                        val key = col14.lowercase()
                        val prev = budgetsMap[key]
                        budgetsMap[key] = TemplateBudget(
                            categoryName = col14,
                            yearMonth = yearMonth,
                            limitCents = max(prev?.limitCents ?: 0L, total),
                        )
                    }
                }
            }

            // 5. Savings goals (cols 19..24: Name | Hai | Engádese | Quítase | Final mes | Obxetivo)
            if (cols.getOrElse(20) { "" }.equals("Hai", ignoreCase = true) && cols.getOrElse(24) { "" }.contains("Obxetivo", ignoreCase = true)) {
                inGoalsSection = true
            } else if (inGoalsSection) {
                if (col19.contains("Total sobres aforro", ignoreCase = true) || col14.contains("Total sobres aforro", ignoreCase = true)) {
                    inGoalsSection = false
                } else if (col19.isNotBlank() && !col19.equals("Sobra", ignoreCase = true)) {
                    val hai = parseSignedCents(cols.getOrElse(20) { "" }) ?: 0L
                    val add = parseSignedCents(cols.getOrElse(21) { "" }) ?: 0L
                    val sub = parseSignedCents(cols.getOrElse(22) { "" }) ?: 0L
                    val finalMes = parseSignedCents(cols.getOrElse(23) { "" }) ?: max(0L, hai + add - sub)
                    val target = parseSignedCents(cols.getOrElse(24) { "" }) ?: 0L
                    if (target > 0L || finalMes > 0L) {
                        goals.add(
                            TemplateGoal(
                                name = col19,
                                savedCents = max(0L, finalMes),
                                targetCents = max(target, finalMes),
                            ),
                        )
                    }
                }
            }
        }

        return TemplateImportResult(
            transactions = transactions,
            budgets = budgetsMap.values.toList(),
            plannedExpenses = planned,
            savingsGoals = goals,
        )
    }

    /** Convenience transaction-only parser kept for backwards compatibility & unit tests. */
    fun parse(rawText: String, categoryLookup: Map<String, Long>): List<TransactionEntity> =
        parseFull(rawText).transactions.map { t ->
            TransactionEntity(
                amountCents = t.amountCents,
                type = t.type,
                categoryId = findCategoryId(t.categoryName, t.type, categoryLookup),
                date = t.dateEpochDay,
                note = t.note,
                paymentMethod = t.paymentMethod,
            )
        }

    fun findCategoryId(raw: String, type: TransactionType, lookup: Map<String, Long>): Long {
        val key = raw.trim().lowercase()
        if (key.isNotEmpty()) {
            lookup[key]?.let { return it }
            lookup.entries.firstOrNull { it.key.contains(key) || key.contains(it.key) }?.let { return it.value }
        }
        return Category.otherFor(type).stableId
    }

    private fun parseSignedCents(raw: String): Long? {
        var s = raw.replace("€", "").replace("$", "").replace(" ", "").trim()
        if (s.isEmpty()) return null
        val neg = s.startsWith("-")
        s = s.removePrefix("-").removePrefix("+")
        if (s.contains(",") && s.contains(".")) {
            s = s.replace(".", "").replace(",", ".")
        } else if (s.contains(",")) {
            s = s.replace(",", ".")
        }
        val value = s.toDoubleOrNull() ?: return null
        val cents = (value * 100.0).roundToLong()
        return if (neg) -cents else cents
    }

    private fun parseDate(raw: String): LocalDate? {
        val clean = raw.trim()
        for (fmt in dateFormats) {
            val parsed = runCatching { LocalDate.parse(clean, fmt) }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun splitLine(line: String): List<String> {
        if (line.contains('\t')) return line.split('\t').map { it.trim() }
        val sep = if (line.count { it == ';' } > line.count { it == ',' }) ';' else ','
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == sep && !inQuotes -> {
                    out.add(sb.toString().trim())
                    sb.clear()
                }
                else -> sb.append(ch)
            }
        }
        out.add(sb.toString().trim())
        return out
    }
}
