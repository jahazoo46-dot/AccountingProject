package ir.setarkhan.accounting

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import ir.setarkhan.accounting.data.*
import kotlinx.coroutines.launch
import java.io.OutputStreamWriter
import java.time.LocalDate
import java.time.ZoneId

private data class ReportSnapshot(
    val charges: Long, val extra: Long, val received: Long, val expenses: Long,
    val cashIn: Long, val cashOut: Long, val openingCash: Long, val closingCash: Long,
    val chargeReceipts: Long, val extraReceipts: Long, val outstanding: Long, val unitsInDebt: Int,
    val debtorLines: List<String>
)

@Composable
internal fun ReportsScreen(reader: AccountingReadRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var from by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var to by remember { mutableStateOf(LocalDate.now().toString()) }
    var snapshot by remember { mutableStateOf<ReportSnapshot?>(null) }
    var message by remember { mutableStateOf("تاریخ‌ها را با قالب میلادی YYYY-MM-DD وارد کنید؛ نمونه: 2026-12-01") }

    fun csv(s: ReportSnapshot): String {
        val lines = mutableListOf(
            "گزارش حسابداری مجتمع ستارخان", "از تاریخ,$from,تا تاریخ,$to", "شرح,مبلغ (ریال)",
            "شارژ عادی صادرشده,${s.charges}", "فوق‌العاده تخصیص‌یافته,${s.extra}",
            "دریافت از واحدها,${s.received}", "هزینه‌های پرداخت‌شده,${s.expenses}",
            "ورودی صندوق و بانک,${s.cashIn}", "خروجی صندوق و بانک,${s.cashOut}",
            "مانده اول دوره صندوق و بانک,${s.openingCash}", "مانده پایان دوره صندوق و بانک,${s.closingCash}",
            "دریافت تخصیص‌یافته به شارژ عادی,${s.chargeReceipts}", "دریافت تخصیص‌یافته به فوق‌العاده,${s.extraReceipts}",
            "مطالبات باقی‌مانده کل,${s.outstanding}", "تعداد واحدهای بدهکار,${s.unitsInDebt}",
            "", "کد واحد,مانده بدهی (ریال)"
        )
        lines.addAll(s.debtorLines)
        return "\uFEFF" + lines.joinToString("\r\n")
    }

    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) try {
            snapshot?.let { s -> context.contentResolver.openOutputStream(uri)?.use { out ->
                OutputStreamWriter(out, Charsets.UTF_8).use { it.write(csv(s)) }
            } }
            message = "فایل CSV سازگار با Excel ذخیره شد."
        } catch (e: Exception) { message = "ذخیره فایل ناموفق بود: ${e.message}" }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) try {
            snapshot?.let { writeReportPdf(context, uri, from, to, it) }
            message = "فایل PDF گزارش ذخیره شد."
        } catch (e: Exception) { message = "ساخت PDF ناموفق بود: ${e.message}" }
    }

    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("گزارش‌های تاریخ‌محور", style = MaterialTheme.typography.titleLarge)
        Text("تاریخ‌ها فعلاً میلادی هستند. مبالغ ورودی تومان و ذخیره داخلی ریال است.")
        OutlinedTextField(from, { from = it }, label = { Text("از تاریخ (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        OutlinedTextField(to, { to = it }, label = { Text("تا تاریخ (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
        Button(onClick = {
            try {
                val period = FinancialReportRules.period(from, to)
                val start = period.startMillis
                val end = period.endMillis
                scope.launch {
                    try {
                        val chargeRows = reader.allCharges()
                        val extraRows = reader.allExtraAssessments()
                        val paymentRows = reader.allPayments()
                        val expenseRows = reader.allExpenses()
                        val txRows = reader.allCashTransactions().filter { it.voidedAt == null && it.occurredAt in start..end }
                        val charges = chargeRows.filter { it.createdAt in start..end }.sumOf { it.amountRial }
                        val extras = extraRows.filter { it.createdAt in start..end }.sumOf { it.totalRial }
                        val payments = paymentRows.filter { it.voidedAt == null && it.paidAt in start..end }.sumOf { it.amountRial }
                        val expenses = expenseRows.filter { it.voidedAt == null && it.paidAt in start..end }.sumOf { it.amountRial }
                        val cashIn = txRows.filter { it.type == "INCOME" || it.type == "TRANSFER_IN" }.sumOf { it.amountRial }
                        val cashOut = txRows.filter { it.type != "INCOME" && it.type != "TRANSFER_IN" }.sumOf { it.amountRial }
                        val allAllocations = reader.allPaymentAllocations()
                        val periodPaymentIds = paymentRows.filter { it.voidedAt == null && it.paidAt in start..end }.map { it.id }.toSet()
                        val chargeReceipts = allAllocations.filter { it.paymentId in periodPaymentIds && it.debtType == "CHARGE" }.sumOf { it.amountRial }
                        val extraReceipts = allAllocations.filter { it.paymentId in periodPaymentIds && it.debtType == "EXTRA" }.sumOf { it.amountRial }
                        val accounts = reader.allCashAccounts()
                        val beforeTx = reader.allCashTransactions().filter { it.voidedAt == null && it.occurredAt < start }
                        val throughTx = reader.allCashTransactions().filter { it.voidedAt == null && it.occurredAt <= end }
                        fun signed(tx: CashTransaction) = if (tx.type == "INCOME" || tx.type == "TRANSFER_IN") tx.amountRial else -tx.amountRial
                        val openingCash = accounts.sumOf { a -> a.openingBalanceRial + beforeTx.filter { it.accountId == a.id }.sumOf { signed(it) } }
                        val closingCash = accounts.sumOf { a -> a.openingBalanceRial + throughTx.filter { it.accountId == a.id }.sumOf { signed(it) } }
                        val activePaymentIds = paymentRows.filter { it.voidedAt == null }.map { it.id }.toSet()
                        var totalDebt = 0L
                        var debtorCount = 0
                        val debtorLines = mutableListOf<String>()
                        for (unit in reader.allUnits()) {
                            val baseCharges = chargeRows.filter { it.unitId == unit.id }.sumOf { it.amountRial }
                            val extraAllocations = reader.extraAllocationsForUnit(unit.id).sumOf { it.amountRial }
                            val unitPaymentIds = paymentRows.filter { it.unitId == unit.id && it.id in activePaymentIds }.map { it.id }.toSet()
                            val paid = allAllocations.filter { it.paymentId in unitPaymentIds }.sumOf { it.amountRial }
                            val balance = (baseCharges + extraAllocations - paid).coerceAtLeast(0)
                            if (balance > 0) { totalDebt += balance; debtorCount++; debtorLines.add("${FinancialReportRules.csvCell(unit.code)},$balance") }
                        }
                        snapshot = ReportSnapshot(charges, extras, payments, expenses, cashIn, cashOut, openingCash, closingCash, chargeReceipts, extraReceipts, totalDebt, debtorCount, debtorLines)
                        message = "گزارش آماده شد. ارقام شارژ، دریافت و هزینه مربوط به بازه انتخابی‌اند؛ مطالبات و تعداد بدهکاران مانده کل تا امروز را نشان می‌دهند."
                    } catch (e: Exception) { message = "تهیه گزارش ناموفق بود: ${e.message}" }
                }
            } catch (e: Exception) { message = "تاریخ معتبر با قالب YYYY-MM-DD وارد کنید و از تاریخ نباید بعد از تا تاریخ باشد." }
        }, modifier = Modifier.fillMaxWidth()) { Text("تهیه گزارش") }
        Text(message)
        snapshot?.let { s ->
            ElevatedCard { Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("خلاصه گزارش", style = MaterialTheme.typography.titleMedium)
                Text("شارژ عادی صادرشده: ${s.charges / 10} تومان")
                Text("فوق‌العاده تخصیص‌یافته: ${s.extra / 10} تومان")
                Text("دریافت از واحدها: ${s.received / 10} تومان")
                Text("هزینه‌های پرداخت‌شده: ${s.expenses / 10} تومان")
                Text("ورودی صندوق و بانک: ${s.cashIn / 10} تومان")
                Text("خروجی صندوق و بانک: ${s.cashOut / 10} تومان")
                Text("مانده اول دوره صندوق و بانک: ${s.openingCash / 10} تومان")
                Text("مانده پایان دوره صندوق و بانک: ${s.closingCash / 10} تومان")
                Text("دریافت تخصیص‌یافته به شارژ عادی: ${s.chargeReceipts / 10} تومان")
                Text("دریافت تخصیص‌یافته به فوق‌العاده: ${s.extraReceipts / 10} تومان")
                Text("مطالبات باقی‌مانده کل: ${s.outstanding / 10} تومان")
                Text("تعداد واحدهای بدهکار: ${s.unitsInDebt}")
            } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { csvLauncher.launch("گزارش_حسابداری_ستارخان.csv") }, modifier = Modifier.weight(1f)) { Text("خروجی Excel/CSV") }
                Button(onClick = { pdfLauncher.launch("گزارش_حسابداری_ستارخان.pdf") }, modifier = Modifier.weight(1f)) { Text("خروجی PDF") }
            }
            Text("فهرست واحدهای بدهکار", style = MaterialTheme.typography.titleMedium)
            LazyColumn(Modifier.heightIn(max = 260.dp)) { items(s.debtorLines) { row -> Text(row.replace(",", " — ")); HorizontalDivider() } }
        }
    }
}

private fun writeReportPdf(context: Context, uri: android.net.Uri, from: String, to: String, s: ReportSnapshot) {
    val doc = PdfDocument()
    val paint = Paint().apply { textSize = 12f; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
    val lines = listOf(
        "گزارش حسابداری مجتمع مسکونی ستارخان", "بازه: $from تا $to",
        "شارژ عادی صادرشده: ${s.charges / 10} تومان", "هزینه فوق‌العاده تخصیص‌یافته: ${s.extra / 10} تومان",
        "دریافت از واحدها: ${s.received / 10} تومان", "هزینه‌های پرداخت‌شده: ${s.expenses / 10} تومان",
        "ورودی صندوق و بانک: ${s.cashIn / 10} تومان", "خروجی صندوق و بانک: ${s.cashOut / 10} تومان",
        "مانده اول دوره صندوق و بانک: ${s.openingCash / 10} تومان", "مانده پایان دوره صندوق و بانک: ${s.closingCash / 10} تومان",
        "دریافت تخصیص‌یافته به شارژ عادی: ${s.chargeReceipts / 10} تومان", "دریافت تخصیص‌یافته به فوق‌العاده: ${s.extraReceipts / 10} تومان",
        "مطالبات باقی‌مانده کل: ${s.outstanding / 10} تومان", "تعداد واحدهای بدهکار: ${s.unitsInDebt}",
        "فهرست واحدهای بدهکار:"
    ) + s.debtorLines.take(40).map { it.replace(",", " | ") }
    var pageNo = 1
    var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create())
    var canvas = page.canvas
    var y = 48f
    for (line in lines) {
        if (y > 800f) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create()); canvas = page.canvas; y = 48f }
        canvas.drawText(line, 560f - paint.measureText(line), y, paint)
        y += 22f
    }
    doc.finishPage(page)
    context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) }
    doc.close()
}
