package ir.setarkhan.accounting.data

/** Pure filtering and summary rules for the local audit/report archive. */
object ReportArchiveRules {
    data class Summary(val total: Int, val statementExports: Int, val pdfExports: Int, val csvExports: Int)

    data class Record(val id: Long, val entityType: String, val entityId: Long, val action: String, val reason: String, val actor: String, val occurredAt: Long, val details: String)

    fun filter(logs: List<Record>, query: String = "", category: String = "ALL"): List<Record> {
        val needle = query.trim().lowercase()
        return logs.asSequence()
            .filter { category == "ALL" || (category == "STATEMENTS" && it.entityType == "UNIT_STATEMENT") || (category == "OTHER" && it.entityType != "UNIT_STATEMENT") }
            .filter { needle.isEmpty() || listOf(it.entityType, it.action, it.reason, it.actor, it.details, it.entityId.toString()).any { value -> value.lowercase().contains(needle) } }
            .sortedWith(compareByDescending<Record> { it.occurredAt }.thenByDescending { it.id })
            .toList()
    }

    fun summary(logs: List<Record>): Summary {
        val exports = logs.filter { it.entityType == "UNIT_STATEMENT" && it.action == "EXPORT" }
        return Summary(logs.size, exports.size,
            exports.count { it.details.contains("قالب=PDF", ignoreCase = true) },
            exports.count { it.details.contains("قالب=CSV", ignoreCase = true) })
    }
}
