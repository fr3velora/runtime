package id.fr3velora

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.webkit.WebView
import android.webkit.WebViewClient
import id.fr3velora.service.PaymentRequestItem
import id.fr3velora.service.PaymentRequestStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal object PaymentReceiptHelper {

    fun buildPlainText(
        item: PaymentRequestItem,
        brandTitle: String,
        brandTagline: String,
    ): String {
        val brand = brandTitle.ifBlank { "FR3VELORA" }
        val created = PaymentRequestStore.formatTimestamp(item.createdAt)
        val updated = PaymentRequestStore.formatTimestamp(item.updatedAt)
        val amount = PaymentRequestStore.formatRupiah(item.amount)
        return buildString {
            appendLine("================================")
            appendLine("        $brand")
            if (brandTagline.isNotBlank()) appendLine("  $brandTagline")
            appendLine("      STRUK PEMBAYARAN")
            appendLine("================================")
            appendLine("ID Request  : ${item.id}")
            appendLine("Status      : ${item.status.label}")
            appendLine("Dompet      : ${item.walletLabel}")
            appendLine("Konfirmasi  : ${item.confirmMode.label}")
            appendLine("Dibuat      : $created")
            appendLine("Diperbarui  : $updated")
            if (item.note.isNotBlank()) {
                appendLine("Catatan     : ${item.note}")
            }
            appendLine("--------------------------------")
            appendLine("TOTAL       : $amount")
            appendLine("================================")
            appendLine("Dicetak: ${nowFormatted()}")
            appendLine("Terima kasih telah bertransaksi.")
        }
    }

    fun buildHtml(
        item: PaymentRequestItem,
        brandTitle: String,
        brandTagline: String,
    ): String {
        val brand = escapeHtml(brandTitle.ifBlank { "FR3VELORA" })
        val tagline = escapeHtml(brandTagline)
        val id = escapeHtml(item.id)
        val status = escapeHtml(item.status.label)
        val wallet = escapeHtml(item.walletLabel)
        val confirm = escapeHtml(item.confirmMode.label)
        val created = escapeHtml(PaymentRequestStore.formatTimestamp(item.createdAt))
        val updated = escapeHtml(PaymentRequestStore.formatTimestamp(item.updatedAt))
        val note = escapeHtml(item.note.ifBlank { "-" })
        val amount = escapeHtml(PaymentRequestStore.formatRupiah(item.amount))
        val printedAt = escapeHtml(nowFormatted())

        return """
            <!DOCTYPE html>
            <html lang="id">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width, initial-scale=1.0" />
              <title>Struk $id</title>
              <style>
                body { font-family: 'Courier New', monospace; background: #ffffff; color: #111111; margin: 0; padding: 20px; }
                .receipt { max-width: 360px; margin: 0 auto; border: 2px dashed #222222; padding: 18px; }
                .center { text-align: center; }
                .brand { font-size: 18px; font-weight: bold; letter-spacing: 1.5px; margin: 0; }
                .tag { font-size: 11px; color: #555555; margin: 3px 0 8px 0; }
                .title { font-size: 13px; font-weight: bold; border-top: 1px dashed #333; border-bottom: 1px dashed #333; padding: 6px 0; margin: 8px 0 12px 0; }
                .row { display: flex; justify-content: space-between; gap: 10px; font-size: 12px; margin: 6px 0; }
                .label { color: #555555; }
                .val { font-weight: bold; text-align: right; word-break: break-word; }
                .divider { border-top: 1px dashed #333333; margin: 12px 0; }
                .total { display: flex; justify-content: space-between; font-size: 16px; font-weight: bold; }
                .footer { text-align: center; font-size: 11px; color: #555555; margin-top: 14px; }
              </style>
            </head>
            <body>
              <div class="receipt">
                <div class="center">
                  <p class="brand">$brand</p>
                  ${if (tagline.isNotBlank()) "<p class=\"tag\">$tagline</p>" else ""}
                  <div class="title">STRUK PEMBAYARAN</div>
                </div>
                <div class="row"><span class="label">ID Request</span><span class="val">$id</span></div>
                <div class="row"><span class="label">Status</span><span class="val">$status</span></div>
                <div class="row"><span class="label">Dompet</span><span class="val">$wallet</span></div>
                <div class="row"><span class="label">Konfirmasi</span><span class="val">$confirm</span></div>
                <div class="row"><span class="label">Dibuat</span><span class="val">$created</span></div>
                <div class="row"><span class="label">Diperbarui</span><span class="val">$updated</span></div>
                <div class="row"><span class="label">Catatan</span><span class="val">$note</span></div>
                <div class="divider"></div>
                <div class="total"><span>TOTAL</span><span>$amount</span></div>
                <div class="divider"></div>
                <div class="footer">
                  <div>Dicetak: $printedAt</div>
                  <div>Terima kasih telah bertransaksi</div>
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    fun printReceipt(
        context: Context,
        item: PaymentRequestItem,
        brandTitle: String,
        brandTagline: String,
    ) {
        val html = buildHtml(item, brandTitle, brandTagline)
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val jobName = "Struk_${item.id}"
                val adapter = webView.createPrintDocumentAdapter(jobName)
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun saveReceiptToDownloads(
        context: Context,
        item: PaymentRequestItem,
        brandTitle: String,
        brandTagline: String,
    ): Result<String> = runCatching {
        val safeId = item.id.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val fileName = "Struk_${safeId}_${System.currentTimeMillis() % 10000}.html"
        val bytes = buildHtml(item, brandTitle, brandTagline).toByteArray(Charsets.UTF_8)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "text/html")
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/Fr3velora")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Gagal membuat file di Downloads")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
                ?: error("Gagal menulis file struk")
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            "Downloads/Fr3velora/$fileName"
        } else {
            val dir = File(
                context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
                "Fr3velora",
            )
            dir.mkdirs()
            val out = File(dir, fileName)
            out.writeBytes(bytes)
            out.absolutePath
        }
    }

    fun shareReceiptText(
        context: Context,
        item: PaymentRequestItem,
        brandTitle: String,
        brandTagline: String,
    ) {
        val text = buildPlainText(item, brandTitle, brandTagline)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Struk Pembayaran ${item.id}")
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Bagikan struk").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private fun nowFormatted(): String =
        SimpleDateFormat("dd MMM yyyy, HH:mm:ss", Locale("id", "ID")).format(Date())

    private fun escapeHtml(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
}
