import ir.setarkhan.accounting.data.UnitStatementRules

fun main() {
    val result = UnitStatementRules.build(listOf(
        UnitStatementRules.Entry(20, "پرداخت", creditRial = 300),
        UnitStatementRules.Entry(10, "شارژ", debitRial = 1000),
        UnitStatementRules.Entry(30, "فوق العاده", debitRial = 200)
    ))
    check(result.debitTotalRial == 1200L)
    check(result.creditTotalRial == 300L)
    check(result.balanceRial == 900L)
    check(result.entries.first().description == "شارژ")
    check(UnitStatementRules.status(-1) == "بستانکار")
    check(UnitStatementRules.status(0) == "تسویه")
    check(runCatching { UnitStatementRules.build(listOf(UnitStatementRules.Entry(1, "ردیف", -1, 0))) }.isFailure)
    check(runCatching { UnitStatementRules.build(listOf(UnitStatementRules.Entry(1, "ردیف", 1, 1))) }.isFailure)
    check(runCatching { UnitStatementRules.build(listOf(UnitStatementRules.Entry(1, "", 1, 0))) }.isFailure)
    check(runCatching { UnitStatementRules.build(listOf(UnitStatementRules.Entry(1, "بزرگ", Long.MAX_VALUE, 0), UnitStatementRules.Entry(2, "بزرگ۲", 1, 0))) }.isFailure)
    println("UnitStatementRulesTest: PASS")
}
