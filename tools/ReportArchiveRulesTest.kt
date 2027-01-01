import ir.setarkhan.accounting.data.ReportArchiveRules.Record
import ir.setarkhan.accounting.data.ReportArchiveRules

fun main() {
    val logs = listOf(
        Record(1, "UNIT_STATEMENT", 12, "EXPORT", "تهیه صورت‌حساب", "مدیر مالی", 100, "واحد=B01؛ قالب=PDF؛ مانده ریالی=500"),
        Record(2, "UNIT_STATEMENT", 13, "EXPORT", "تهیه صورت‌حساب", "مدیر اصلی", 200, "واحد=B02؛ قالب=CSV؛ مانده ریالی=-100"),
        Record(3, "PAYMENT", 9, "VOID", "اصلاح دریافت", "مدیر اصلی", 150, "مبلغ=1000")
    )
    check(ReportArchiveRules.filter(logs).map { it.id } == listOf(2L, 3L, 1L))
    check(ReportArchiveRules.filter(logs, "B01", "STATEMENTS").single().id == 1L)
    check(ReportArchiveRules.filter(logs, "", "OTHER").single().id == 3L)
    val summary = ReportArchiveRules.summary(logs)
    check(summary.total == 3 && summary.statementExports == 2 && summary.pdfExports == 1 && summary.csvExports == 1)
    println("ReportArchiveRulesTest: PASS")
}
