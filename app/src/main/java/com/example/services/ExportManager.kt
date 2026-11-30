package com.example.services

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import com.example.data.local.PaymentMethod
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementReason
import com.example.data.local.StoreSettings
import com.example.data.local.TransactionWithItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportedFileResult(
    val file: File,
    val mimeType: String,
    val displayName: String,
    val sizeBytes: Long
)

object ExportManager {
    private fun exportsDir(context: Context): File {
        val dir = File(context.cacheDir, "exports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun shareExportedFile(context: Context, result: ExportedFileResult) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            result.file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = result.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Laporan KasirKu - ${result.displayName}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "Bagikan / Simpan ${result.displayName}")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    suspend fun exportFinancialPdf(
        context: Context,
        settings: StoreSettings,
        products: List<ProductEntity>,
        transactions: List<TransactionWithItems>
    ): Result<ExportedFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "KasirKu_Laporan_${Formatters.fileTimestamp()}.pdf"
            val file = File(exportsDir(context), fileName)
            val pdf = PdfDocument()

            val pageWidth = 595 // A4 points
            val pageHeight = 842
            val margin = 40f

            val titlePaint = Paint().apply {
                color = Color.parseColor("#065F46")
                textSize = 18f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subtitlePaint = Paint().apply {
                color = Color.DKGRAY
                textSize = 10f
            }
            val sectionPaint = Paint().apply {
                color = Color.BLACK
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint().apply {
                color = Color.parseColor("#1F2937")
                textSize = 9.5f
            }
            val monoPaint = Paint().apply {
                color = Color.parseColor("#111827")
                textSize = 9f
                typeface = Typeface.MONOSPACE
            }
            val linePaint = Paint().apply {
                color = Color.parseColor("#D1D5DB")
                strokeWidth = 1f
            }

            var pageNum = 1
            var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = 48f

            fun newPageIfNeeded(needed: Float) {
                if (y + needed > pageHeight - 48f) {
                    pdf.finishPage(page)
                    pageNum += 1
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = 48f
                }
            }

            // Header
            canvas.drawText("LAPORAN KEUANGAN & STOK — ${settings.storeName}", margin, y, titlePaint)
            y += 16f
            canvas.drawText(
                "${settings.storeAddress} | Telp: ${settings.storePhone} | Dicetak: ${Formatters.dateTime(System.currentTimeMillis())}",
                margin,
                y,
                subtitlePaint
            )
            y += 10f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 22f

            // Financial Summary from PAID transactions
            val paidTx = transactions.filter { it.transaction.status == "PAID" }
            val revenue = paidTx.sumOf { it.transaction.totalAmount }
            val cost = paidTx.sumOf { it.transaction.totalCost }
            val discount = paidTx.sumOf { it.transaction.discountAmount }
            val tax = paidTx.sumOf { it.transaction.taxAmount }
            val netProfit = revenue - tax - cost
            val marginPct = if (revenue > 0) (netProfit * 100.0) / revenue else 0.0
            val inventoryAsset = products.sumOf { it.costPrice * it.stock }

            canvas.drawText("RINGKASAN KEUANGAN REAL-TIME", margin, y, sectionPaint)
            y += 16f
            val summaryLines = listOf(
                "Total Transaksi Lunas : ${paidTx.size} transaksi (Batal: ${transactions.size - paidTx.size})",
                "Omzet Penjualan       : ${Formatters.rupiah(revenue)}",
                "Modal / HPP Terjual   : ${Formatters.rupiah(cost)}",
                "Total Diskon & PPN    : Diskon ${Formatters.rupiah(discount)} | PPN ${Formatters.rupiah(tax)}",
                "Laba Bersih Estimasi  : ${Formatters.rupiah(netProfit)} (Margin ${String.format("%.1f", marginPct)}%)",
                "Nilai Aset Stok (HPP) : ${Formatters.rupiah(inventoryAsset)} (${products.size} SKU)"
            )
            summaryLines.forEach { line ->
                canvas.drawText(line, margin, y, monoPaint)
                y += 14f
            }
            y += 10f
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 20f

            // Transactions Table
            canvas.drawText("DAFTAR TRANSAKSI (${transactions.size})", margin, y, sectionPaint)
            y += 16f
            canvas.drawText("Invoice | Tanggal | Metode | Total | Laba | Status", margin, y, subtitlePaint)
            y += 12f
            if (transactions.isEmpty()) {
                canvas.drawText("Belum ada transaksi tercatat.", margin, y, bodyPaint)
                y += 16f
            } else {
                transactions.forEach { tw ->
                    newPageIfNeeded(22f)
                    val t = tw.transaction
                    val profit = if (t.status == "PAID") (t.totalAmount - t.taxAmount - t.totalCost) else 0L
                    val row = "${t.invoiceNumber} | ${Formatters.dateTime(t.timestamp)} | " +
                        "${PaymentMethod.fromName(t.paymentMethod).shortCode} | ${Formatters.rupiah(t.totalAmount)} | " +
                        "${Formatters.rupiah(profit)} | ${t.status}"
                    canvas.drawText(row.take(92), margin, y, monoPaint)
                    y += 13f
                }
            }

            y += 12f
            newPageIfNeeded(40f)
            canvas.drawLine(margin, y, pageWidth - margin, y, linePaint)
            y += 20f

            // Product Stock Table
            canvas.drawText("POSISI STOK PRODUK (${products.size} SKU)", margin, y, sectionPaint)
            y += 16f
            if (products.isEmpty()) {
                canvas.drawText("Belum ada produk di inventaris.", margin, y, bodyPaint)
            } else {
                products.forEach { p ->
                    newPageIfNeeded(18f)
                    val flag = when {
                        p.stock <= 0 -> "[HABIS]"
                        p.stock <= p.minStockAlert -> "[MENIPIS]"
                        else -> "[AMAN]"
                    }
                    val row = "${p.sku} | ${p.name.take(26)} | Stok: ${p.stock} ${p.unit} $flag | Jual: ${Formatters.rupiah(p.sellPrice)}"
                    canvas.drawText(row.take(95), margin, y, monoPaint)
                    y += 13f
                }
            }

            pdf.finishPage(page)
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            pdf.close()

            ExportedFileResult(
                file = file,
                mimeType = "application/pdf",
                displayName = fileName,
                sizeBytes = file.length()
            )
        }
    }

    suspend fun exportReceiptPdf(
        context: Context,
        settings: StoreSettings,
        txWithItems: TransactionWithItems
    ): Result<ExportedFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            val tx = txWithItems.transaction
            val fileName = "Struk_${tx.invoiceNumber}.pdf"
            val file = File(exportsDir(context), fileName)
            val receiptText = BluetoothPrinterManager.buildReceiptPreviewText(txWithItems, settings)
            val lines = receiptText.lines()

            val pdf = PdfDocument()
            val pageWidth = 300
            val pageHeight = (120 + lines.size * 15).coerceAtLeast(360)
            val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            val canvas = page.canvas
            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 9.5f
                typeface = Typeface.MONOSPACE
            }
            var y = 32f
            lines.forEach { line ->
                canvas.drawText(line, 18f, y, paint)
                y += 14f
            }
            pdf.finishPage(page)
            FileOutputStream(file).use { out -> pdf.writeTo(out) }
            pdf.close()

            ExportedFileResult(
                file = file,
                mimeType = "application/pdf",
                displayName = fileName,
                sizeBytes = file.length()
            )
        }
    }

    suspend fun exportExcelXlsx(
        context: Context,
        settings: StoreSettings,
        products: List<ProductEntity>,
        transactions: List<TransactionWithItems>,
        movements: List<StockMovementEntity>
    ): Result<ExportedFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            val fileName = "KasirKu_Data_${Formatters.fileTimestamp()}.xlsx"
            val file = File(exportsDir(context), fileName)

            val paidTx = transactions.filter { it.transaction.status == "PAID" }
            val revenue = paidTx.sumOf { it.transaction.totalAmount }
            val cost = paidTx.sumOf { it.transaction.totalCost }
            val discount = paidTx.sumOf { it.transaction.discountAmount }
            val tax = paidTx.sumOf { it.transaction.taxAmount }
            val netProfit = revenue - tax - cost
            val stockValue = products.sumOf { it.costPrice * it.stock }

            val summaryRows = listOf(
                listOf(XlsxCell.str("Laporan Keuangan KasirKu"), XlsxCell.str(settings.storeName)),
                listOf(XlsxCell.str("Waktu Ekspor"), XlsxCell.str(Formatters.dateTime(System.currentTimeMillis()))),
                listOf(XlsxCell.str("Metrik"), XlsxCell.str("Nilai")),
                listOf(XlsxCell.str("Jumlah Transaksi Lunas"), XlsxCell.num(paidTx.size)),
                listOf(XlsxCell.str("Omzet Kotor (Rp)"), XlsxCell.num(revenue)),
                listOf(XlsxCell.str("Modal / HPP Terjual (Rp)"), XlsxCell.num(cost)),
                listOf(XlsxCell.str("Total Diskon (Rp)"), XlsxCell.num(discount)),
                listOf(XlsxCell.str("Total PPN (Rp)"), XlsxCell.num(tax)),
                listOf(XlsxCell.str("Laba Bersih (Rp)"), XlsxCell.num(netProfit)),
                listOf(XlsxCell.str("Nilai Aset Stok HPP (Rp)"), XlsxCell.num(stockValue)),
                listOf(XlsxCell.str("Total SKU Produk"), XlsxCell.num(products.size))
            )

            val txRows = buildList {
                add(
                    listOf(
                        XlsxCell.str("Invoice"),
                        XlsxCell.str("Tanggal"),
                        XlsxCell.str("Pelanggan"),
                        XlsxCell.str("Metode"),
                        XlsxCell.str("Referensi"),
                        XlsxCell.str("Subtotal"),
                        XlsxCell.str("Diskon"),
                        XlsxCell.str("PPN"),
                        XlsxCell.str("Total"),
                        XlsxCell.str("HPP"),
                        XlsxCell.str("Laba"),
                        XlsxCell.str("Status"),
                        XlsxCell.str("Detail Item")
                    )
                )
                transactions.forEach { tw ->
                    val t = tw.transaction
                    val profit = if (t.status == "PAID") (t.totalAmount - t.taxAmount - t.totalCost) else 0L
                    val itemsDesc = tw.items.joinToString("; ") { "${it.productName} x${it.quantity}" }
                    add(
                        listOf(
                            XlsxCell.str(t.invoiceNumber),
                            XlsxCell.str(Formatters.dateTime(t.timestamp)),
                            XlsxCell.str(t.customerName.ifBlank { "-" }),
                            XlsxCell.str(PaymentMethod.fromName(t.paymentMethod).label),
                            XlsxCell.str(t.paymentReference.ifBlank { "-" }),
                            XlsxCell.num(t.subtotal),
                            XlsxCell.num(t.discountAmount),
                            XlsxCell.num(t.taxAmount),
                            XlsxCell.num(t.totalAmount),
                            XlsxCell.num(t.totalCost),
                            XlsxCell.num(profit),
                            XlsxCell.str(t.status),
                            XlsxCell.str(itemsDesc)
                        )
                    )
                }
            }

            val productRows = buildList {
                add(
                    listOf(
                        XlsxCell.str("SKU"),
                        XlsxCell.str("Barcode"),
                        XlsxCell.str("Nama Produk"),
                        XlsxCell.str("Kategori"),
                        XlsxCell.str("Harga Jual"),
                        XlsxCell.str("Harga Modal (HPP)"),
                        XlsxCell.str("Stok"),
                        XlsxCell.str("Min Alert"),
                        XlsxCell.str("Satuan"),
                        XlsxCell.str("Status Stok")
                    )
                )
                products.forEach { p ->
                    val status = when {
                        p.stock <= 0 -> "HABIS"
                        p.stock <= p.minStockAlert -> "MENIPIS"
                        else -> "AMAN"
                    }
                    add(
                        listOf(
                            XlsxCell.str(p.sku),
                            XlsxCell.str(p.barcode.ifBlank { "-" }),
                            XlsxCell.str(p.name),
                            XlsxCell.str(p.category),
                            XlsxCell.num(p.sellPrice),
                            XlsxCell.num(p.costPrice),
                            XlsxCell.num(p.stock),
                            XlsxCell.num(p.minStockAlert),
                            XlsxCell.str(p.unit),
                            XlsxCell.str(status)
                        )
                    )
                }
            }

            val movementRows = buildList {
                add(
                    listOf(
                        XlsxCell.str("Waktu"),
                        XlsxCell.str("Produk"),
                        XlsxCell.str("Perubahan"),
                        XlsxCell.str("Stok Akhir"),
                        XlsxCell.str("Keterangan"),
                        XlsxCell.str("Referensi Invoice")
                    )
                )
                movements.forEach { m ->
                    add(
                        listOf(
                            XlsxCell.str(Formatters.dateTime(m.timestamp)),
                            XlsxCell.str(m.productName),
                            XlsxCell.num(m.delta),
                            XlsxCell.num(m.stockAfter),
                            XlsxCell.str(StockMovementReason.fromName(m.reason).label),
                            XlsxCell.str(m.referenceInvoice.ifBlank { "-" })
                        )
                    )
                }
            }

            writeWorkbookXlsx(
                file = file,
                sheets = listOf(
                    "Ringkasan" to summaryRows,
                    "Transaksi" to txRows,
                    "Stok_Produk" to productRows,
                    "Mutasi_Stok" to movementRows
                )
            )

            ExportedFileResult(
                file = file,
                mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                displayName = fileName,
                sizeBytes = file.length()
            )
        }
    }

    suspend fun exportCompleteZipBundle(
        context: Context,
        settings: StoreSettings,
        products: List<ProductEntity>,
        transactions: List<TransactionWithItems>,
        movements: List<StockMovementEntity>,
        backupJson: String
    ): Result<ExportedFileResult> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfResult = exportFinancialPdf(context, settings, products, transactions).getOrThrow()
            val xlsxResult = exportExcelXlsx(context, settings, products, transactions, movements).getOrThrow()

            val zipName = "KasirKu_Arsip_${Formatters.fileTimestamp()}.zip"
            val zipFile = File(exportsDir(context), zipName)

            ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
                fun addFileEntry(entryName: String, source: File) {
                    zos.putNextEntry(ZipEntry(entryName))
                    FileInputStream(source).use { fis -> fis.copyTo(zos) }
                    zos.closeEntry()
                }
                addFileEntry(pdfResult.displayName, pdfResult.file)
                addFileEntry(xlsxResult.displayName, xlsxResult.file)

                zos.putNextEntry(ZipEntry("kasirku_backup.json"))
                zos.write(backupJson.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            ExportedFileResult(
                file = zipFile,
                mimeType = "application/zip",
                displayName = zipName,
                sizeBytes = zipFile.length()
            )
        }
    }

    private data class XlsxCell(val isNumber: Boolean, val value: String) {
        companion object {
            fun str(v: String) = XlsxCell(false, v)
            fun num(v: Number) = XlsxCell(true, v.toString())
        }
    }

    private fun xmlEscape(text: String): String {
        val sb = StringBuilder(text.length)
        text.forEach { ch ->
            when (ch) {
                '&' -> sb.append("&amp;")
                '<' -> sb.append("&lt;")
                '>' -> sb.append("&gt;")
                '"' -> sb.append("&quot;")
                '\'' -> sb.append("&apos;")
                else -> if (ch.code >= 0x20 || ch == '\t' || ch == '\n' || ch == '\r') sb.append(ch)
            }
        }
        return sb.toString()
    }

    private fun colName(indexZeroBased: Int): String {
        var n = indexZeroBased + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun buildSheetXml(rows: List<List<XlsxCell>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
        rows.forEachIndexed { rIdx, row ->
            val rNum = rIdx + 1
            sb.append("""<row r="$rNum">""")
            val styleAttr = if (rIdx == 0) """ s="1"""" else ""
            row.forEachIndexed { cIdx, cell ->
                val ref = "${colName(cIdx)}$rNum"
                if (cell.isNumber) {
                    sb.append("""<c r="$ref"$styleAttr><v>${cell.value}</v></c>""")
                } else {
                    sb.append("""<c r="$ref" t="inlineStr"$styleAttr><is><t>${xmlEscape(cell.value)}</t></is></c>""")
                }
            }
            sb.append("</row>")
        }
        sb.append("</sheetData></worksheet>")
        return sb.toString()
    }

    private fun writeWorkbookXlsx(
        file: File,
        sheets: List<Pair<String, List<List<XlsxCell>>>>
    ) {
        ZipOutputStream(FileOutputStream(file)).use { zos ->
            fun putText(path: String, content: String) {
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }

            val sheetOverrides = sheets.indices.joinToString("") { idx ->
                """<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            putText(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  $sheetOverrides
</Types>"""
            )

            putText(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            val sheetTags = sheets.mapIndexed { idx, (name, _) ->
                """<sheet name="${xmlEscape(name.take(31))}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
            }.joinToString("")
            putText(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>$sheetTags</sheets>
</workbook>"""
            )

            val sheetRels = sheets.indices.joinToString("") { idx ->
                """<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>"""
            }
            val stylesRelId = "rId${sheets.size + 1}"
            putText(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $sheetRels
  <Relationship Id="$stylesRelId" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )

            putText(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FF065F46"/><name val="Calibri"/></font>
  </fonts>
  <fills count="2">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD1FAE5"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="1" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
            )

            sheets.forEachIndexed { idx, (_, rows) ->
                putText("xl/worksheets/sheet${idx + 1}.xml", buildSheetXml(rows))
            }
        }
    }
}
