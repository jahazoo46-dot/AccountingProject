import ir.setarkhan.accounting.data.FinancialRules

fun main() {
    // Equal split: exact sum, deterministic one-rial remainder distribution.
    val ids = (1L..192L).toList()
    val equal = FinancialRules.equalShares(1_925L, ids)
    check(equal.size == 192)
    check(equal.values.sum() == 1_925L)
    check(equal.values.count { it == 11L } == 5)
    check(equal.values.count { it == 10L } == 187)

    // Custom split must cover every unit and reject negative/overflow values.
    val custom = FinancialRules.validateCustomShares(listOf(10L, 20L), mapOf(10L to 500L, 20L to 0L))
    check(custom.values.sum() == 500L)
    check(runCatching { FinancialRules.validateCustomShares(listOf(10L, 20L), mapOf(10L to 500L)) }.isFailure)
    check(runCatching { FinancialRules.validateCustomShares(listOf(10L), mapOf(10L to -1L)) }.isFailure)

    // Oldest debt is paid first; surplus remains as credit.
    val allocated = FinancialRules.allocateOldestFirst(1_500L, listOf(
        FinancialRules.DebtBalance("EXTRA", 2L, 200L, 800L, 300L),
        FinancialRules.DebtBalance("CHARGE", 1L, 100L, 1_000L, 0L)
    ))
    check(allocated.allocations.size == 2)
    check(allocated.allocations[0].debtType == "CHARGE" && allocated.allocations[0].amountRial == 1_000L)
    check(allocated.allocations[1].debtType == "EXTRA" && allocated.allocations[1].amountRial == 500L)
    check(allocated.creditRial == 0L)

    val credit = FinancialRules.allocateOldestFirst(2_000L, listOf(
        FinancialRules.DebtBalance("CHARGE", 7L, 1L, 500L, 0L)
    ))
    check(credit.creditRial == 1_500L)

    check(FinancialRules.tomanToRial(125L) == 1_250L)
    check(FinancialRules.tryTomanToRial(125L) == 1_250L)
    check(FinancialRules.tryTomanToRial(0L) == null)
    check(FinancialRules.tryTomanToRial(0L, allowZero = true) == 0L)
    check(FinancialRules.tryTomanToRial(-1L, allowZero = true) == null)
    check(FinancialRules.tryTomanToRial(Long.MAX_VALUE) == null)
    check(runCatching { Math.multiplyExact(Long.MAX_VALUE, 192L) }.isFailure)
    check(Math.multiplyExact(250L, 192L) == 48_000L)
    check(runCatching { FinancialRules.tomanToRial(Long.MAX_VALUE) }.isFailure)
    check(FinancialRules.checkedSum(listOf(10L, 20L, 30L)) == 60L)
    check(runCatching { FinancialRules.checkedSum(listOf(Long.MAX_VALUE, 1L)) }.isFailure)
    check(runCatching { FinancialRules.checkedSum(listOf(10L, -1L)) }.isFailure)
    check(runCatching { FinancialRules.allocateOldestFirst(100L, listOf(
        FinancialRules.DebtBalance("CHARGE", 1L, 1L, 50L, 51L)
    )) }.isFailure)
    check(FinancialRules.cashBalance(1_000L, listOf("INCOME" to 500L, "EXPENSE" to 200L, "TRANSFER_OUT" to 100L)) == 1_200L)
    check(FinancialRules.cashBalance(0L, listOf("TRANSFER_IN" to 300L)) == 300L)
    check(FinancialRules.cashBalance(0L, listOf("EXPENSE" to 1L)) == -1L)
    check(runCatching { FinancialRules.cashBalance(Long.MAX_VALUE, listOf("INCOME" to 1L)) }.isFailure)
    check(runCatching { FinancialRules.cashBalance(0L, listOf("UNKNOWN" to 10L)) }.isFailure)
    println("PASS: FinancialRules smoke tests (equal split, custom split, oldest-first allocation, credit, overflow and invalid debt balances)")
}
