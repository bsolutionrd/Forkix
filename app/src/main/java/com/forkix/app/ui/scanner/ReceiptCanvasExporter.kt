package com.forkix.app.ui.scanner

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.forkix.app.data.repo.ReceiptEngine
import com.forkix.app.data.repo.ReceiptLineType
import com.forkix.app.data.repo.ReceiptResult
import com.forkix.app.ui.theme.CanvasTypefaces
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream

object QrGenerator {
    fun createThermalQrBitmap(payload: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 2)
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val paper = Color.parseColor("#F4F1EA")
        val ink = Color.parseColor("#171614")
        for (y in 0 until sizePx) {
            for (x in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix.get(x, y)) ink else paper)
            }
        }
        return bmp
    }
}

object ReceiptCanvasExporter {

    fun deterministicBarcodeBars(receipt: ReceiptResult): IntArray {
        val seed = receipt.activeLines.joinToString("|") { it.appId }
            .ifBlank { "${receipt.currency}:${receipt.lines.size}" }
        var h = 2166136261u
        seed.forEach { ch ->
            h = (h xor ch.code.toUInt()) * 16777619u
        }
        return IntArray(28) { idx ->
            h = (h xor (idx.toUInt() + 17u)) * 16777619u
            2 + ((h shr (idx % 16)) and 5u).toInt()
        }
    }

    data class ExportOutcome(
        val shareUri: Uri,
        val savedToGallery: Boolean,
    )

    fun exportAndSave(context: Context, receipt: ReceiptResult): ExportOutcome {
        val bitmap = render9x16Bitmap(context, receipt)

        // 1. Write to cache for FileProvider Share Sheet
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(exportDir, "forkix_receipt_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        val shareUri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

        // 2. Save straight to Gallery via MediaStore
        val savedToGallery = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "forkix_receipt_${System.currentTimeMillis()}.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FORKIX")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@runCatching false
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            true
        }.getOrElse {
            runCatching {
                val picDir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "FORKIX",
                ).apply { mkdirs() }
                val outFile = File(picDir, "forkix_receipt_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
                true
            }.getOrDefault(false)
        }

        return ExportOutcome(shareUri = shareUri, savedToGallery = savedToGallery)
    }

    fun launchShareSheet(context: Context, uri: Uri) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "Mi recibo de privacidad y ahorro de FORKIX")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir recibo de ahorro"))
    }

    fun render9x16Bitmap(context: Context, receipt: ReceiptResult): Bitmap {
        val w = 1080
        val h = 1920
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val monoRegular = CanvasTypefaces.mono(context, bold = false)
        val monoBold = CanvasTypefaces.mono(context, bold = true)
        val displayBold = CanvasTypefaces.displayBold(context)

        // Studio mat background (#0E1012) + subtle spotlight vignette
        c.drawColor(Color.parseColor("#0E1012"))
        val vignettePaint = Paint().apply {
            shader = RadialGradient(
                w / 2f,
                h * 0.45f,
                920f,
                intArrayOf(Color.argb(14, 255, 255, 255), Color.argb(95, 0, 0, 0)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), vignettePaint)

        // Corner '+' registration marks
        val markPaint = Paint().apply {
            color = Color.parseColor("#3B4250")
            strokeWidth = 3f
        }
        listOf(64f to 64f, w - 64f to 64f, 64f to h - 64f, w - 64f to h - 64f).forEach { (mx, my) ->
            c.drawLine(mx - 14f, my, mx + 14f, my, markPaint)
            c.drawLine(mx, my - 14f, mx, my + 14f, markPaint)
        }

        val paperW = 820f
        val paperX = (w - paperW) / 2f
        val padX = 54f
        val contentW = paperW - padX * 2f

        val diagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#171614")
            typeface = monoRegular
            textSize = 26f
        }
        val diagWrapped = wrapWords(receipt.diagnosis, diagPaint, contentW)

        val visibleLines = receipt.activeLines.take(8)
        val linesHeight = visibleLines.sumOf { if (it.basisText != null) 114 else 84 }
        val paperH = (230 + linesHeight.coerceAtLeast(80) + 180 + diagWrapped.size * 36 + 135).toFloat().coerceIn(900f, 1560f)
        val paperY = ((h - paperH - 90f) / 2f)

        // Multi-layer paper shadow
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F4F1EA")
            setShadowLayer(60f, 0f, 26f, Color.argb(190, 0, 0, 0))
        }
        c.drawRect(paperX, paperY, paperX + paperW, paperY + paperH, shadowPaint)

        // Subtle horizontal paper fold creases (#E6E0D3 at ~35% opacity + subtle crease highlight)
        val creaseShadowPaint = Paint().apply {
            color = Color.argb(90, 230, 224, 211)
            strokeWidth = 2.5f
        }
        val creaseLightPaint = Paint().apply {
            color = Color.argb(95, 255, 255, 255)
            strokeWidth = 1.5f
        }
        listOf(paperY + paperH * 0.34f, paperY + paperH * 0.68f).forEach { foldY ->
            c.drawLine(paperX + 12f, foldY, paperX + paperW - 12f, foldY, creaseShadowPaint)
            c.drawLine(paperX + 12f, foldY + 2.5f, paperX + paperW - 12f, foldY + 2.5f, creaseLightPaint)
        }

        // Serrated top & bottom zig-zag teeth
        val toothPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F4F1EA") }
        val toothW = 20f
        val toothH = 12f
        val topTeeth = Path().apply {
            moveTo(paperX, paperY)
            var x = paperX
            while (x < paperX + paperW) {
                lineTo(x + toothW / 2f, paperY - toothH)
                lineTo(x + toothW, paperY)
                x += toothW
            }
            close()
        }
        c.drawPath(topTeeth, toothPaint)

        val botTeeth = Path().apply {
            moveTo(paperX, paperY + paperH)
            var x = paperX
            while (x < paperX + paperW) {
                lineTo(x + toothW / 2f, paperY + paperH + toothH)
                lineTo(x + toothW, paperY + paperH)
                x += toothW
            }
            close()
        }
        c.drawPath(botTeeth, toothPaint)

        // Header
        var y = paperY + 76f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#171614")
            typeface = displayBold
            textSize = 48f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("FORKIX", w / 2f, y, headerPaint)

        y += 40f
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#625D54")
            typeface = monoBold
            textSize = 21f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("RECIBO FORKIX · PRIVACIDAD Y AHORRO", w / 2f, y, subPaint)

        val dashPaint = Paint().apply {
            color = Color.parseColor("#A7A092")
            strokeWidth = 2f
            pathEffect = DashPathEffect(floatArrayOf(10f, 8f), 0f)
        }
        val solidPaint = Paint().apply {
            color = Color.parseColor("#171614")
            strokeWidth = 4f
        }

        y += 30f
        c.drawLine(paperX + padX, y, paperX + paperW - padX, y, dashPaint)
        y += 46f

        val rowTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#171614")
            typeface = monoBold
            textSize = 27f
        }
        val payoffPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = monoBold
            textSize = 25f
        }
        val basisPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#625D54")
            typeface = monoRegular
            textSize = 20f
        }

        if (visibleLines.isEmpty()) {
            c.drawText("BASE LIMPIA DETECTADA", paperX + padX, y, rowTitlePaint)
            y += 56f
        } else {
            visibleLines.forEach { ln ->
                c.drawText("${ln.fromLabel} → ${ln.displayToLabel}", paperX + padX, y, rowTitlePaint)
                y += 33f
                payoffPaint.color = if (ln.type == ReceiptLineType.MONEY) Color.parseColor("#C23300") else Color.parseColor("#171614")
                c.drawText(ln.payoffText, paperX + padX, y, payoffPaint)
                if (ln.basisText != null) {
                    y += 28f
                    c.drawText("(${ln.basisText})", paperX + padX, y, basisPaint)
                }
                y += 46f
            }
        }

        c.drawLine(paperX + padX, y, paperX + paperW - padX, y, solidPaint)
        y += 42f

        val totalLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#171614")
            typeface = monoBold
            textSize = 31f
        }
        val trackerAmtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#15803D")
            typeface = monoBold
            textSize = 27f
            textAlign = Paint.Align.RIGHT
        }
        if (receipt.totalTrackersAvoided > 0) {
            c.drawText("RASTREADORES BLOQUEADOS", paperX + padX, y, basisPaint.apply { textSize = 24f })
            c.drawText("${receipt.totalTrackersAvoided}+ SDKs", paperX + paperW - padX, y, trackerAmtPaint)
            basisPaint.textSize = 20f
            y += 42f
        }
        val totalAmtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D9381E")
            typeface = monoBold
            textSize = 36f
            textAlign = Paint.Align.RIGHT
        }
        c.drawText(if (receipt.hasOneTimeSavings) "AHORRO ESTIMADO DEL PRIMER AÑO" else "AHORRO ESTIMADO", paperX + padX, y, totalLabelPaint)
        val totalSuffix = if (receipt.hasOneTimeSavings) "" else "/AÑO"
        c.drawText("${ReceiptEngine.formatMoney(receipt.totalSavedYearly, receipt.currency)}$totalSuffix", paperX + paperW - padX, y, totalAmtPaint)

        if (receipt.hasUnofficial) {
            y += 28f
            val note = if (receipt.includeUnofficialInTotal) {
                "* App no oficial (no la distribuye el desarrollador original)"
            } else {
                "* App no oficial (excluida del total)"
            }
            c.drawText(note, paperX + padX, y, basisPaint)
        }

        y += 28f
        c.drawLine(paperX + padX, y, paperX + paperW - padX, y, dashPaint)
        y += 38f

        val diagLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#625D54")
            typeface = monoBold
            textSize = 21f
        }
        c.drawText("DIAGNÓSTICO:", paperX + padX, y, diagLabelPaint)
        y += 34f
        diagWrapped.forEach { dl ->
            c.drawText(dl, paperX + padX, y, diagPaint)
            y += 34f
        }

        // Deterministic Barcode + Crimson Rubber Stamp near paper bottom
        val botY = paperY + paperH - 52f
        val barPaint = Paint().apply { color = Color.parseColor("#171614") }
        val bars = deterministicBarcodeBars(receipt)
        var bx = paperX + padX
        bars.forEachIndexed { idx, bw ->
            if (idx % 2 == 0) c.drawRect(bx, botY - 44f, bx + bw * 2.1f, botY, barPaint)
            bx += (bw + 2) * 2.1f
        }

        c.save()
        c.translate(paperX + paperW - padX - 94f, botY - 22f)
        c.rotate(-6f)
        val stampStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D9381E")
            style = Paint.Style.STROKE
            strokeWidth = 5f
        }
        c.drawRect(-84f, -26f, 84f, 26f, stampStroke)
        val stampText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#D9381E")
            typeface = displayBold
            textSize = 31f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("FORKIX", 0f, 10f, stampText)
        c.restore()

        // Studio Mat Footer Attribution
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#9CA3AF")
            typeface = monoBold
            textSize = 23f
            textAlign = Paint.Align.CENTER
        }
        c.drawText("FORKIX · apps Android de código abierto", w / 2f, h - 76f, footerPaint)

        return bmp
    }

    private fun wrapWords(text: String, paint: Paint, maxWidth: Float): List<String> {
        val out = mutableListOf<String>()
        var line = ""
        text.split(Regex("\\s+")).forEach { word ->
            val test = if (line.isEmpty()) word else "$line $word"
            if (paint.measureText(test) > maxWidth && line.isNotEmpty()) {
                out.add(line)
                line = word
            } else {
                line = test
            }
        }
        if (line.isNotEmpty()) out.add(line)
        return out
    }
}
