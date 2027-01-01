package ir.setarkhan.accounting.data

import java.time.LocalDate
import java.time.ZoneId

/** Pure, deterministic rules shared by report UI and unit tests. */
object FinancialReportRules {
    data class Period(val from: LocalDate, val to: LocalDate, val startMillis: Long, val endMillis: Long)

    fun period(from: String, to: String, zone: ZoneId = ZoneId.systemDefault()): Period {
        val startDate = LocalDate.parse(from)
        val endDate = LocalDate.parse(to)
        require(!startDate.isAfter(endDate)) { "تاریخ شروع نباید بعد از تاریخ پایان باشد." }
        val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = endDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        require(start <= end) { "بازه زمانی گزارش نامعتبر است." }
        return Period(startDate, endDate, start, end)
    }

    fun checkedTotal(values: Iterable<Long>): Long = FinancialRules.checkedSum(values)

    /** CSV quoting plus spreadsheet-formula neutralization for untrusted text fields. */
    fun csvCell(raw: String): String {
        val safe = if (raw.startsWith("=") || raw.startsWith("+") || raw.startsWith("-") || raw.startsWith("@") || raw.startsWith("\t") || raw.startsWith("\r")) "'" + raw else raw
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
