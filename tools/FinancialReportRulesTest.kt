import ir.setarkhan.accounting.data.FinancialReportRules
import java.time.LocalDate
import java.time.ZoneId

fun main() {
    val p = FinancialReportRules.period("2026-12-01", "2026-12-31", ZoneId.of("UTC"))
    check(p.from == LocalDate.of(2026, 12, 1))
    check(p.to == LocalDate.of(2026, 12, 31))
    check(p.startMillis <= p.endMillis)
    check(runCatching { FinancialReportRules.period("2026-12-31", "2026-12-01", ZoneId.of("UTC")) }.isFailure)
    check(runCatching { FinancialReportRules.period("not-a-date", "2026-12-31", ZoneId.of("UTC")) }.isFailure)
    check(FinancialReportRules.checkedTotal(listOf(10L, 20L, 30L)) == 60L)
    check(runCatching { FinancialReportRules.checkedTotal(listOf(Long.MAX_VALUE, 1L)) }.isFailure)
    check(FinancialReportRules.csvCell("normal") == "\"normal\"")
    check(FinancialReportRules.csvCell("=1+1") == "\"'=1+1\"")
    check(FinancialReportRules.csvCell("a\"b") == "\"a\"\"b\"")
    println("FinancialReportRulesTest: PASS")
}
