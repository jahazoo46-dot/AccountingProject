package ir.setarkhan.accounting

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.net.Uri
import ir.setarkhan.accounting.data.UnitListRow
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Export helpers for a single unit statement. All stored amounts are rial. */
internal object UnitStatementExport {
    private fun date(value: Long) = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(value))
    private fun safeCsv(value: String): String {
        val trimmed = value.trimStart()
        val negativeNumber = trimmed.matches(Regex("-[0-9]+(?:\\.[0-9]+)?"))
        val guarded = if (!negativeNumber && (trimmed.startsWith("=") || trimmed.startsWith("+") || trimmed.startsWith("-") || trimmed.startsWith("@"))) "'" + value else value
        return "\"${guarded.replace("\"", "\"\"")}\""
    }

    fun writeCsv(context: Context, uri: Uri, unit: UnitListRow, lines: List<LedgerLine>, debit: Long, credit: Long, balance: Long) {
        val rows = mutableListOf(
            listOf("صورت‌حساب واحد مجتمع مسکونی ستارخان"),
            listOf("کد واحد", unit.code), listOf("مالک", unit.owner), listOf("ساکن", unit.resident),
            listOf("تاریخ تهیه", date(System.currentTimeMillis())),
            listOf("شرح", "تاریخ", "بدهکار (ریال)", "بستانکار (ریال)")
        )
        rows += lines.map { listOf(it.title, date(it.date), it.debit.toString(), it.credit.toString()) }
        rows += listOf(listOf("جمع بدهکار", debit.toString()), listOf("جمع بستانکار", credit.toString()), listOf("مانده (بدهکار مثبت / بستانکار منفی)", balance.toString()))
        context.contentResolver.openOutputStream(uri)?.use { out ->
            OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                writer.write("\uFEFF")
                rows.forEach { row -> writer.write(row.joinToString(",") { safeCsv(it) }); writer.write("\r\n") }
            }
        } ?: error("امکان ایجاد فایل وجود ندارد.")
    }

    fun writePdf(context: Context, uri: Uri, unit: UnitListRow, lines: List<LedgerLine>, debit: Long, credit: Long, balance: Long) {
        val doc = PdfDocument()
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 11f; typeface = Typeface.create("sans-serif", Typeface.NORMAL) }
        val content = buildList {
            add("صورت‌حساب واحد - مجتمع مسکونی ستارخان")
            add("کد واحد: ${unit.code}")
            add("مالک: ${unit.owner.ifBlank { "ثبت نشده" }}")
            add("ساکن: ${unit.resident.ifBlank { "ثبت نشده" }}")
            add("تاریخ تهیه: ${date(System.currentTimeMillis())}")
            add("------------------------------------------------------------")
            lines.forEach { add("${date(it.date)} | ${it.title} | بدهکار: ${it.debit / 10} تومان | بستانکار: ${it.credit / 10} تومان") }
            add("------------------------------------------------------------")
            add("جمع بدهکار: ${debit / 10} تومان")
            add("جمع بستانکار: ${credit / 10} تومان")
            add("مانده: ${kotlin.math.abs(balance) / 10} تومان ${if (balance > 0) "بدهکار" else if (balance < 0) "بستانکار" else "تسویه"}")
        }
        try {
            var pageNo = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create())
            var canvas = page.canvas
            var y = 42f
            content.forEach { line ->
                if (y > 805f) { doc.finishPage(page); pageNo++; page = doc.startPage(PdfDocument.PageInfo.Builder(595, 842, pageNo).create()); canvas = page.canvas; y = 42f }
                val layout = StaticLayout.Builder.obtain(line, 0, line.length, paint, 547)
                    .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setIncludePad(false)
                    .build()
                canvas.save()
                canvas.translate(24f, y - 11f)
                layout.draw(canvas)
                canvas.restore()
                y += maxOf(19f, layout.height.toFloat() + 4f)
            }
            doc.finishPage(page)
            context.contentResolver.openOutputStream(uri)?.use { doc.writeTo(it) } ?: error("امکان ایجاد فایل وجود ندارد.")
        } finally { doc.close() }
    }
}
