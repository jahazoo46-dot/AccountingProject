package ir.setarkhan.accounting

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import ir.setarkhan.accounting.data.*
import kotlinx.coroutines.launch

private data class CorrectionRow(val key:String,val title:String,val detail:String,val actionLabel:String,val run:suspend (String,String)->Result<Unit>)

@Composable
internal fun CorrectionsScreen(writer:AuthorizedRepository, reader:AccountingReadRepository, actor:String, role:AppRole, onInfo:(String)->Unit) {
    val scope= rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var rows by remember { mutableStateOf<List<CorrectionRow>>(emptyList()) }
    var selected by remember { mutableStateOf<CorrectionRow?>(null) }
    var reason by remember { mutableStateOf("") }
    var logs by remember { mutableStateOf<List<AuditLog>>(emptyList()) }
    var archiveQuery by remember { mutableStateOf("") }
    var archiveCategory by remember { mutableStateOf("ALL") }
    LaunchedEffect(refresh) {
        val payments=reader.allPayments().filter { it.voidedAt==null }.map { p ->
            CorrectionRow("P${p.id}","دریافت شماره ${p.id}","واحد: ${p.unitId} | مبلغ: ${p.amountRial/10} تومان | ${p.method}","ابطال دریافت") { why, who -> runCatching { writer.voidPayment(p.id, why, who) } }
        }
        val expenses=reader.allExpenses().filter { it.voidedAt==null }.map { e ->
            CorrectionRow("E${e.id}","هزینه شماره ${e.id}","${e.category} | ${e.amountRial/10} تومان | ${e.note}","ابطال هزینه") { why, who -> runCatching { writer.voidExpense(e.id, why, who) } }
        }
        val transfers=reader.allCashTransactions().filter { it.type=="TRANSFER_OUT" && it.voidedAt==null && !it.transferGroupId.isNullOrBlank() }.distinctBy { it.transferGroupId }.map { t ->
            val group=t.transferGroupId!!
            CorrectionRow("T$group","انتقال وجه شماره ${t.id}","مبلغ: ${t.amountRial/10} تومان | ${t.note}","ابطال انتقال") { why, who -> runCatching { writer.voidTransfer(group, why, who) } }
        }
        rows=payments+expenses+transfers
        logs=reader.allAuditLogs()
    }
    Column(Modifier.fillMaxSize(), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("اصلاح و ابطال اسناد مالی", style=MaterialTheme.typography.titleLarge)
        Text("ابطال فقط با ثبت دلیل انجام می‌شود. سند اصلی حذف نمی‌شود و سابقه آن در گزارش حسابرسی باقی می‌ماند.", style=MaterialTheme.typography.bodySmall)
        if(rows.isEmpty()) Text("سند فعال قابل ابطال وجود ندارد.")
        LazyColumn(Modifier.weight(1f, fill=false).heightIn(max=340.dp)) {
            items(rows, key={it.key}) { row ->
                ListItem(headlineContent={Text(row.title)}, supportingContent={Text(row.detail)}, trailingContent={TextButton(onClick={selected=row;reason=""}) { Text(row.actionLabel) }})
                HorizontalDivider()
            }
        }
        Text("بایگانی گزارش‌ها و سوابق حسابرسی", style=MaterialTheme.typography.titleMedium)
        val archiveSummary = ReportArchiveRules.summary(logs.map { ReportArchiveRules.Record(it.id,it.entityType,it.entityId,it.action,it.reason,it.actor,it.occurredAt,it.details) })
        Text("کل سوابق: ${archiveSummary.total} | خروجی صورت‌حساب: ${archiveSummary.statementExports} (PDF: ${archiveSummary.pdfExports}، CSV: ${archiveSummary.csvExports})", style=MaterialTheme.typography.bodySmall)
        OutlinedTextField(value=archiveQuery, onValueChange={archiveQuery=it}, label={Text("جست‌وجو در واحد، شرح، کاربر یا نوع گزارش")}, singleLine=true, modifier=Modifier.fillMaxWidth())
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            FilterChip(selected=archiveCategory=="ALL", onClick={archiveCategory="ALL"}, label={Text("همه")})
            FilterChip(selected=archiveCategory=="STATEMENTS", onClick={archiveCategory="STATEMENTS"}, label={Text("صورت‌حساب‌ها")})
            FilterChip(selected=archiveCategory=="OTHER", onClick={archiveCategory="OTHER"}, label={Text("سایر سوابق")})
        }
        val visibleLogs = ReportArchiveRules.filter(logs.map { ReportArchiveRules.Record(it.id,it.entityType,it.entityId,it.action,it.reason,it.actor,it.occurredAt,it.details) }, archiveQuery, archiveCategory)
        if(visibleLogs.isEmpty()) Text("موردی با این مشخصات پیدا نشد.")
        LazyColumn(Modifier.heightIn(max=300.dp)) {
            items(visibleLogs.take(100), key={it.id}) { log ->
                ListItem(headlineContent={Text("${log.entityType} | ${log.action} | شناسه ${log.entityId}")}, supportingContent={Text("${log.actor} | ${log.reason}\n${log.details}")})
                HorizontalDivider()
            }
        }
        OutlinedButton(onClick={refresh++}, modifier=Modifier.fillMaxWidth()) { Text("به‌روزرسانی فهرست") }
    }
    selected?.let { row ->
        AlertDialog(
            onDismissRequest={selected=null},
            title={Text(row.actionLabel)},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("این عملیات برگشت‌پذیر نیست و سند اصلی را حذف نمی‌کند. لطفاً دلیل را دقیق وارد کنید.")
                OutlinedTextField(value=reason,onValueChange={reason=it},label={Text("دلیل ابطال")},modifier=Modifier.fillMaxWidth())
            }},
            confirmButton={TextButton(enabled=reason.isNotBlank(),onClick={
                val target=row
                scope.launch {
                    val result=target.run(reason,actor)
                    onInfo(result.fold({"سند باطل شد و سابقه حسابرسی ثبت گردید."},{"ابطال انجام نشد: ${it.message ?: "خطای نامشخص"}"}))
                    if(result.isSuccess) refresh++
                    selected=null
                }
            }) { Text("تأیید ابطال") }},
            dismissButton={TextButton(onClick={selected=null}) { Text("انصراف") }}
        )
    }
}
