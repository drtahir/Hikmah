package com.drtahir.studentkit.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.drtahir.studentkit.data.QrDecodeResult
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.min

enum class WatermarkStyle(val label: String) {
    DIAGONAL("Diagonal"),
    TILED("Tiled Grid"),
    FOOTER_ONLY("Footer Only")
}

enum class PdfQualityMode(val label: String, val jpegQuality: Int, val maxDimPx: Int) {
    HD("HD (300 DPI)", 92, 2400),
    BALANCED("Balanced", 76, 1650),
    SMALL_KB("Small KB", 48, 1150)
}

enum class IdTemplateType(val label: String) {
    CNIC("CNIC"),
    PASSPORT("Passport"),
    LICENSE("License")
}

data class ScannerWatermarkConfig(
    val enabled: Boolean = false,
    val text: String = "CONFIDENTIAL",
    val style: WatermarkStyle = WatermarkStyle.DIAGONAL,
    val opacity: Float = 0.24f,
    val colorArgb: Int = 0xFFDC2626.toInt(),
    val showPageNumbers: Boolean = false
)

data class ReceiptItemModel(
    val name: String,
    val qty: String = "1",
    val price: String = "0.00"
)

data class ReceiptParseModel(
    val merchant: String,
    val date: String,
    val currency: String,
    val category: String,
    val subtotal: String,
    val tax: String,
    val total: String,
    val items: List<ReceiptItemModel>
)

private fun savePdfToHikmahFolder(
    context: Context,
    fileNameWithPdf: String,
    writer: (java.io.OutputStream) -> Unit
): Uri? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileNameWithPdf)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/Hikmahscanner")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Files.getContentUri("external"), values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use(writer)
                return uri
            }
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "Hikmahscanner").apply { mkdirs() }
        val file = File(dir, fileNameWithPdf)
        FileOutputStream(file).use(writer)
        FileProvider.getUriForFile(context, "com.drtahir.studentkit.fileprovider", file)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun saveJpgToHikmahPictures(
    context: Context,
    fileNameWithJpg: String,
    bitmap: Bitmap
): Uri? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileNameWithJpg)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Hikmahscanner")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { os ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 92, os)
                }
                return uri
            }
        }
        val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Hikmahscanner").apply { mkdirs() }
        val file = File(dir, fileNameWithJpg)
        FileOutputStream(file).use { os ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 92, os)
        }
        FileProvider.getUriForFile(context, "com.drtahir.studentkit.fileprovider", file)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

/**
 * Composites security watermarks (Diagonal / Tiled / Footer) and Page X of Y onto a copy of [source].
 */
fun applyWatermarkAndPageNumber(
    source: Bitmap,
    config: ScannerWatermarkConfig,
    pageIndex: Int = 0,
    totalPages: Int = 1
): Bitmap {
    if (!config.enabled && !config.showPageNumbers) return source

    val out = source.copy(Bitmap.Config.ARGB_8888, true)
    val canvas = Canvas(out)
    val w = out.width.toFloat()
    val h = out.height.toFloat()

    if (config.enabled && config.text.isNotBlank()) {
        val label = config.text.trim()
        val alphaInt = (config.opacity.coerceIn(0.05f, 0.85f) * 255).toInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = config.colorArgb
            alpha = alphaInt
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        when (config.style) {
            WatermarkStyle.DIAGONAL -> {
                paint.textSize = (w * 0.085f).coerceIn(28f, 110f)
                canvas.save()
                canvas.translate(w / 2f, h / 2f)
                canvas.rotate(-34f)
                canvas.drawText(label, 0f, 0f, paint)
                canvas.restore()
            }
            WatermarkStyle.TILED -> {
                paint.textSize = (w * 0.045f).coerceIn(20f, 64f)
                val stepX = (w * 0.42f).coerceAtLeast(180f)
                val stepY = (h * 0.25f).coerceAtLeast(150f)
                var y = stepY * 0.4f
                while (y < h * 1.1f) {
                    var x = stepX * 0.3f
                    while (x < w * 1.1f) {
                        canvas.save()
                        canvas.translate(x, y)
                        canvas.rotate(-28f)
                        canvas.drawText(label, 0f, 0f, paint)
                        canvas.restore()
                        x += stepX
                    }
                    y += stepY
                }
            }
            WatermarkStyle.FOOTER_ONLY -> {
                paint.textSize = (w * 0.025f).coerceIn(14f, 36f)
                paint.textAlign = Paint.Align.LEFT
                canvas.drawText(label, w * 0.04f, h - (h * 0.028f).coerceAtLeast(24f), paint)
            }
        }
    }

    if (config.showPageNumbers) {
        val pagePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(51, 65, 85)
            textSize = (w * 0.024f).coerceIn(14f, 32f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(195, 255, 255, 255)
        }
        val text = "Page ${pageIndex + 1} of $totalPages"
        val tw = pagePaint.measureText(text)
        val marginX = w * 0.04f
        val baselineY = h - (h * 0.025f).coerceAtLeast(22f)
        val pad = 10f
        canvas.drawRoundRect(
            w - marginX - tw - pad * 2f,
            baselineY - pagePaint.textSize - pad * 0.4f,
            w - marginX + pad * 0.5f,
            baselineY + pad * 0.5f,
            10f,
            10f,
            bgPaint
        )
        canvas.drawText(text, w - marginX - pad * 0.6f, baselineY, pagePaint)
    }

    return out
}

/**
 * Stitches CNIC, Passport, Driver's License, or 2-up / 4-up A4 Print Collage sheets cleanly onto an A4 canvas.
 */
fun compositeIdOrCollageA4(
    bitmaps: List<Bitmap>,
    templateType: IdTemplateType? = null,
    isCollageGrid: Boolean = false
): Bitmap {
    val a4W = 1240
    val a4H = 1754
    val out = Bitmap.createBitmap(a4W, a4H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(android.graphics.Color.WHITE)

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 32f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(100, 116, 139)
        textSize = 20f
        textAlign = Paint.Align.CENTER
    }
    val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(13, 148, 136)
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        style = Paint.Style.STROKE
        strokeWidth = 3f
    }

    val safeList = bitmaps.take(4)
    if (safeList.isEmpty()) return out

    if (isCollageGrid) {
        canvas.drawText("A4 MULTI-ITEM COLLAGE SHEET", a4W / 2f, 82f, titlePaint)
        canvas.drawText("Print-Ready A4 Layout (${safeList.size} item${if (safeList.size > 1) "s" else ""})", a4W / 2f, 116f, subPaint)

        val topMargin = 160f
        val bottomMargin = 95f
        val sideMargin = 70f
        val gap = 36f

        if (safeList.size <= 2) {
            val slotW = a4W - sideMargin * 2f
            val slotH = (a4H - topMargin - bottomMargin - gap) / 2f
            safeList.forEachIndexed { idx, bmp ->
                val top = topMargin + idx * (slotH + gap)
                drawBitmapFitted(canvas, bmp, RectF(sideMargin, top, sideMargin + slotW, top + slotH), borderPaint)
            }
        } else {
            val cols = 2
            val rows = ceil(safeList.size / 2.0).toInt().coerceAtLeast(2)
            val cellW = (a4W - sideMargin * 2f - gap) / cols
            val cellH = (a4H - topMargin - bottomMargin - gap * (rows - 1)) / rows
            safeList.forEachIndexed { idx, bmp ->
                val r = idx / 2
                val c = idx % 2
                val left = sideMargin + c * (cellW + gap)
                val top = topMargin + r * (cellH + gap)
                drawBitmapFitted(canvas, bmp, RectF(left, top, left + cellW, top + cellH), borderPaint)
            }
        }
    } else {
        val tmpl = templateType ?: IdTemplateType.CNIC
        val header = when (tmpl) {
            IdTemplateType.CNIC -> "NATIONAL ID / CNIC — VERIFIED COPY"
            IdTemplateType.PASSPORT -> "PASSPORT BIO-DATA SPREAD — VERIFIED COPY"
            IdTemplateType.LICENSE -> "DRIVER'S LICENSE — VERIFIED COPY"
        }
        canvas.drawText(header, a4W / 2f, 84f, titlePaint)
        canvas.drawText("${tmpl.label} Template • Hikmahscanner A4 Print Layout", a4W / 2f, 118f, subPaint)

        when (tmpl) {
            IdTemplateType.PASSPORT -> {
                val passW = 940f
                val passH = if (safeList.size == 1) 1280f else 620f
                val left = (a4W - passW) / 2f
                canvas.drawText("PASSPORT DATA & PHOTO PAGE", left, 185f, labelPaint)
                drawBitmapFitted(canvas, safeList[0], RectF(left, 200f, left + passW, 200f + passH), borderPaint)
                if (safeList.size > 1) {
                    val top2 = 200f + passH + 80f
                    canvas.drawText("VISA / ENDORSEMENT PAGE", left, top2 - 16f, labelPaint)
                    drawBitmapFitted(canvas, safeList[1], RectF(left, top2, left + passW, top2 + passH), borderPaint)
                }
            }
            IdTemplateType.LICENSE -> {
                val cardW = 760f
                val cardH = 480f
                val left = (a4W - cardW) / 2f
                canvas.drawText("LICENSE FRONT", left, 210f, labelPaint)
                drawBitmapFitted(canvas, safeList[0], RectF(left, 225f, left + cardW, 225f + cardH), borderPaint)
                if (safeList.size > 1) {
                    val backTop = 850f
                    canvas.drawText("LICENSE BACK", left, backTop - 16f, labelPaint)
                    drawBitmapFitted(canvas, safeList[1], RectF(left, backTop, left + cardW, backTop + cardH), borderPaint)
                }
            }
            IdTemplateType.CNIC -> {
                val cardW = 860f
                val cardH = 542f
                val left = (a4W - cardW) / 2f
                canvas.drawText("FRONT SIDE", left, 182f, labelPaint)
                drawBitmapFitted(canvas, safeList[0], RectF(left, 200f, left + cardW, 200f + cardH), borderPaint)
                if (safeList.size > 1) {
                    val backTop = 860f
                    canvas.drawText("BACK SIDE", left, backTop - 16f, labelPaint)
                    drawBitmapFitted(canvas, safeList[1], RectF(left, backTop, left + cardW, backTop + cardH), borderPaint)
                }
            }
        }
    }

    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
    canvas.drawText("Verified Scan • Hikmahscanner HD • $dateStr", a4W / 2f, a4H - 44f, subPaint)
    return out
}

private fun drawBitmapFitted(canvas: Canvas, bmp: Bitmap, rect: RectF, borderPaint: Paint) {
    val scale = min(rect.width() / bmp.width.coerceAtLeast(1), rect.height() / bmp.height.coerceAtLeast(1))
    val dw = bmp.width * scale
    val dh = bmp.height * scale
    val dx = rect.left + (rect.width() - dw) / 2f
    val dy = rect.top + (rect.height() - dh) / 2f
    val dst = RectF(dx, dy, dx + dw, dy + dh)
    canvas.drawBitmap(bmp, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
    canvas.drawRoundRect(dst, 12f, 12f, borderPaint)
}

/**
 * Concatenates multiple scan pages vertically into a single continuous Long Image JPEG saved in Pictures/Hikmahscanner.
 */
suspend fun stitchBitmapsToLongImage(
    context: Context,
    bitmaps: List<Bitmap>,
    title: String
): Uri? = withContext(Dispatchers.IO) {
    if (bitmaps.isEmpty()) return@withContext null
    try {
        val targetWidth = 1240
        val gapPx = 18
        var totalHeight = 0
        val scaledPages = bitmaps.map { bmp ->
            val ratio = targetWidth.toFloat() / bmp.width.coerceAtLeast(1)
            val sh = (bmp.height * ratio).toInt().coerceAtLeast(1)
            totalHeight += sh + gapPx
            Bitmap.createScaledBitmap(bmp, targetWidth, sh, true)
        }
        totalHeight = (totalHeight - gapPx).coerceIn(100, 14000)

        val out = Bitmap.createBitmap(targetWidth, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        canvas.drawColor(android.graphics.Color.WHITE)

        var y = 0f
        for (page in scaledPages) {
            if (y >= totalHeight) break
            canvas.drawBitmap(page, 0f, y, null)
            y += page.height + gapPx
        }
        val cleanName = "${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_LongScroll.jpg"
        saveJpgToHikmahPictures(context, cleanName, out)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private suspend fun extractMlKitTextSuspend(bitmap: Bitmap): String = withContext(Dispatchers.Default) {
    try {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val res = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        res.text.trim()
    } catch (_: Exception) {
        ""
    }
}

private fun sanitizePdfAsciiLine(input: String): String {
    val sb = StringBuilder()
    for (ch in input) {
        if (ch.code in 32..126) sb.append(ch)
        else if (ch == '\t' || ch == '\n') sb.append(' ')
    }
    return sb.toString().trim()
}

/**
 * Exports compressed, optional Searchable Dual-Layer OCR + Watermarked + 128-bit Password-Locked PDF to Documents/Hikmahscanner.
 */
suspend fun exportSearchableProtectedPdf(
    context: Context,
    bitmaps: List<Bitmap>,
    title: String,
    qualityMode: PdfQualityMode = PdfQualityMode.HD,
    watermarkConfig: ScannerWatermarkConfig = ScannerWatermarkConfig(),
    searchableOcr: Boolean = true,
    password: String = "",
    providedOcrTexts: List<String> = emptyList()
): Uri? = withContext(Dispatchers.IO) {
    if (bitmaps.isEmpty()) return@withContext null
    try {
        PDFBoxResourceLoader.init(context.applicationContext)
        val doc = PDDocument()

        bitmaps.forEachIndexed { idx, rawBmp ->
            // 1. Apply watermark + page numbering if configured
            val marked = applyWatermarkAndPageNumber(rawBmp, watermarkConfig, idx, bitmaps.size)

            // 2. Resize per compression preset
            val maxDim = maxOf(marked.width, marked.height)
            val scaled = if (maxDim > qualityMode.maxDimPx) {
                val scale = qualityMode.maxDimPx.toFloat() / maxDim
                Bitmap.createScaledBitmap(
                    marked,
                    (marked.width * scale).toInt().coerceAtLeast(1),
                    (marked.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                marked
            }

            // 3. Extract searchable OCR text layer if enabled
            val rawOcr = if (searchableOcr) {
                providedOcrTexts.getOrNull(idx)?.takeIf { it.isNotBlank() }
                    ?: extractMlKitTextSuspend(rawBmp)
            } else ""

            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val pageW = page.mediaBox.width
            val pageH = page.mediaBox.height

            val pdImage = JPEGFactory.createFromImage(doc, scaled, qualityMode.jpegQuality / 100f)

            PDPageContentStream(doc, page).use { cs ->
                // First draw sanitized ASCII OCR lines in white beneath image so Find / Select works reliably
                if (rawOcr.isNotBlank()) {
                    val lines = rawOcr.split("\n").map { sanitizePdfAsciiLine(it) }.filter { it.isNotEmpty() }.take(60)
                    if (lines.isNotEmpty()) {
                        cs.saveGraphicsState()
                        cs.setNonStrokingColor(255, 255, 255)
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, 9f)
                        val lineStep = ((pageH - 60f) / lines.size.coerceAtLeast(1)).coerceIn(10f, 16f)
                        var textY = pageH - 36f
                        for (line in lines) {
                            val clipped = if (line.length > 95) line.substring(0, 95) else line
                            cs.newLineAtOffset(28f, textY)
                            cs.showText(clipped)
                            cs.newLineAtOffset(-28f, -textY)
                            textY -= lineStep
                            if (textY < 24f) break
                        }
                        cs.endText()
                        cs.restoreGraphicsState()
                    }
                }

                // Then render compressed JPEG page cleanly fitted inside A4 bounds
                val margin = 16f
                val availW = pageW - margin * 2f
                val availH = pageH - margin * 2f
                val scaleFit = min(availW / scaled.width.coerceAtLeast(1), availH / scaled.height.coerceAtLeast(1))
                val drawW = scaled.width * scaleFit
                val drawH = scaled.height * scaleFit
                val drawX = (pageW - drawW) / 2f
                val drawY = (pageH - drawH) / 2f
                cs.drawImage(pdImage, drawX, drawY, drawW, drawH)
            }
        }

        if (password.isNotBlank()) {
            val ap = AccessPermission()
            val spp = StandardProtectionPolicy(password, password, ap).apply {
                encryptionKeyLength = 128
            }
            doc.protect(spp)
        }

        val cleanName = "${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}.pdf"
        val outUri = savePdfToHikmahFolder(context, cleanName) { os ->
            doc.save(os)
        }
        doc.close()
        outUri
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

/**
 * Merges multiple PDF documents cleanly using PDFBox-Android (preserving vector text & annotations).
 */
suspend fun mergePdfUrisToDownloads(
    context: Context,
    uris: List<Uri>,
    outputTitle: String
): Pair<Uri?, Int> = withContext(Dispatchers.IO) {
    if (uris.size < 2) return@withContext Pair(null, 0)
    try {
        PDFBoxResourceLoader.init(context.applicationContext)
        val mergedDoc = PDDocument()
        val openedSources = mutableListOf<PDDocument>()
        var totalPages = 0

        try {
            for (uri in uris) {
                val stream = context.contentResolver.openInputStream(uri) ?: continue
                val srcDoc = PDDocument.load(stream)
                openedSources.add(srcDoc)
                for (i in 0 until srcDoc.numberOfPages) {
                    mergedDoc.importPage(srcDoc.getPage(i))
                    totalPages++
                }
            }
            val cleanName = "${outputTitle.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Merged.pdf"
            val savedUri = savePdfToHikmahFolder(context, cleanName) { os ->
                mergedDoc.save(os)
            }
            Pair(savedUri, totalPages)
        } finally {
            openedSources.forEach { runCatching { it.close() } }
            runCatching { mergedDoc.close() }
        }
    } catch (e: Exception) {
        e.printStackTrace()
        Pair(null, 0)
    }
}

/**
 * Splits / Extracts a page range (e.g. "1-3, 5") from a PDF URI into a standalone PDF.
 */
suspend fun splitPdfUriToDownloads(
    context: Context,
    pdfUri: Uri,
    rangeSpec: String,
    outputTitle: String
): Pair<Uri?, String?> = withContext(Dispatchers.IO) {
    try {
        PDFBoxResourceLoader.init(context.applicationContext)
        val stream = context.contentResolver.openInputStream(pdfUri)
            ?: return@withContext Pair(null, "Unable to read selected PDF.")
        val srcDoc = PDDocument.load(stream)
        val total = srcDoc.numberOfPages
        val outDoc = PDDocument()

        try {
            val indices = mutableListOf<Int>()
            val tokens = rangeSpec.split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (tokens.isEmpty()) {
                for (i in 0 until total) indices.add(i)
            } else {
                for (tok in tokens) {
                    if (tok.contains("-")) {
                        val parts = tok.split("-")
                        val start = (parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 1).coerceIn(1, total)
                        val end = (parts.getOrNull(1)?.trim()?.toIntOrNull() ?: total).coerceIn(1, total)
                        val lo = min(start, end)
                        val hi = maxOf(start, end)
                        for (p in lo..hi) {
                            if (!indices.contains(p - 1)) indices.add(p - 1)
                        }
                    } else {
                        val p = tok.toIntOrNull()
                        if (p != null && p in 1..total && !indices.contains(p - 1)) {
                            indices.add(p - 1)
                        }
                    }
                }
            }

            if (indices.isEmpty()) {
                return@withContext Pair(null, "No valid page numbers found (PDF has $total pages).")
            }

            for (idx in indices) {
                outDoc.importPage(srcDoc.getPage(idx))
            }

            val cleanName = "${outputTitle.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Split.pdf"
            val savedUri = savePdfToHikmahFolder(context, cleanName) { os ->
                outDoc.save(os)
            }
            Pair(savedUri, if (savedUri != null) null else "Failed saving split PDF.")
        } finally {
            runCatching { outDoc.close() }
            runCatching { srcDoc.close() }
        }
    } catch (e: Exception) {
        Pair(null, e.localizedMessage ?: "PDF split failed.")
    }
}

/**
 * Parses Gemini Vision receipt JSON (or falls back cleanly to regex line extraction from raw OCR text).
 */
fun parseReceiptJsonOrText(raw: String, fallbackTitle: String): ReceiptParseModel {
    try {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val items = mutableListOf<ReceiptItemModel>()
        for (i in 0 until itemsArr.length()) {
            val itObj = itemsArr.optJSONObject(i) ?: continue
            val name = itObj.optString("name", "").trim()
            if (name.isNotEmpty()) {
                items.add(
                    ReceiptItemModel(
                        name = name,
                        qty = itObj.optString("qty", "1"),
                        price = itObj.optString("price", "0.00")
                    )
                )
            }
        }
        return ReceiptParseModel(
            merchant = obj.optString("merchant", fallbackTitle).ifBlank { fallbackTitle },
            date = obj.optString("date", SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())),
            currency = obj.optString("currency", "PKR").ifBlank { "PKR" },
            category = obj.optString("category", "General").ifBlank { "General" },
            subtotal = obj.optString("subtotal", "0.00"),
            tax = obj.optString("tax", "0.00"),
            total = obj.optString("total", "0.00"),
            items = items
        )
    } catch (_: Exception) {
    }

    val lines = raw.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    val merchant = lines.firstOrNull() ?: fallbackTitle
    val dateMatch = "\\b(\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4})\\b".toRegex().find(raw)?.value
        ?: SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
    val totalMatch = "(?i)(total|amount|net|grand\\s*total)[:\\s]*([A-Za-z$€£RsPKR\\s]*)([\\d,]+(?:\\.\\d{1,2})?)".toRegex().find(raw)
    val totalVal = totalMatch?.groupValues?.getOrNull(3) ?: "0.00"

    val items = lines.mapNotNull { line ->
        val m = "^(.+?)\\s+([\\d,]+\\.\\d{2})$".toRegex().find(line)
        if (m != null) {
            ReceiptItemModel(m.groupValues[1].trim(), "1", m.groupValues[2].trim())
        } else null
    }.take(15)

    return ReceiptParseModel(
        merchant = merchant,
        date = dateMatch,
        currency = if (raw.contains("Rs", true) || raw.contains("PKR", true)) "PKR" else "USD",
        category = "Receipts",
        subtotal = totalVal,
        tax = "0.00",
        total = totalVal,
        items = items
    )
}

@Composable
fun WatermarkSettingsDialog(
    config: ScannerWatermarkConfig,
    onApply: (ScannerWatermarkConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var enabled by remember { mutableStateOf(config.enabled) }
    var text by remember { mutableStateOf(config.text) }
    var style by remember { mutableStateOf(config.style) }
    var opacity by remember { mutableStateOf(config.opacity) }
    var colorArgb by remember { mutableStateOf(config.colorArgb) }
    var showPageNumbers by remember { mutableStateOf(config.showPageNumbers) }

    val presets = listOf("CONFIDENTIAL", "VERIFIED COPY", "FOR BANK USE ONLY", "OFFICIAL", "DRAFT")
    val colors = listOf(
        0xFFDC2626.toInt() to "Red",
        0xFF0F172A.toInt() to "Slate",
        0xFF0284C7.toInt() to "Blue",
        0xFF059669.toInt() to "Teal"
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.VerifiedUser, null, tint = Color(0xFF00838F))
                Text("Security Watermark & Pages", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Enable Stamp Watermark", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Switch(checked = enabled, onCheckedChange = { enabled = it })
                }

                if (enabled) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { preset ->
                            FilterChip(
                                selected = text.equals(preset, ignoreCase = true),
                                onClick = { text = preset },
                                label = { Text(preset, fontSize = 10.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        label = { Text("Watermark Text") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Placement Style", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        WatermarkStyle.values().forEach { s ->
                            FilterChip(
                                selected = style == s,
                                onClick = { style = s },
                                label = { Text(s.label, fontSize = 10.5.sp) }
                            )
                        }
                    }

                    Text("Ink Color & Opacity (${(opacity * 100).toInt()}%)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        colors.forEach { (argb, _) ->
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(CircleShape)
                                    .background(Color(argb))
                                    .border(if (colorArgb == argb) 2.5.dp else 1.dp, if (colorArgb == argb) Color(0xFF00CFA3) else Color.Gray, CircleShape)
                                    .clickable { colorArgb = argb }
                            )
                        }
                    }
                    Slider(
                        value = opacity,
                        onValueChange = { opacity = it },
                        valueRange = 0.08f..0.7f
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Footer Page Numbers", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Adds \"Page X of Y\" to scans & PDFs", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = showPageNumbers, onCheckedChange = { showPageNumbers = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onApply(
                        ScannerWatermarkConfig(
                            enabled = enabled,
                            text = text,
                            style = style,
                            opacity = opacity,
                            colorArgb = colorArgb,
                            showPageNumbers = showPageNumbers
                        )
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00838F))
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun PdfExportOptionsDialog(
    qualityMode: PdfQualityMode,
    searchableOcr: Boolean,
    pdfPassword: String,
    watermarkEnabled: Boolean,
    onSaveSettings: (PdfQualityMode, Boolean, String) -> Unit,
    onOpenWatermark: () -> Unit,
    onDismiss: () -> Unit
) {
    var selectedQuality by remember { mutableStateOf(qualityMode) }
    var enableSearchOcr by remember { mutableStateOf(searchableOcr) }
    var pwd by remember { mutableStateOf(pdfPassword) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Lock, null, tint = Color(0xFF0284C7))
                Text("PDF Security, Size & OCR", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Compression & File Size", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    PdfQualityMode.values().forEach { mode ->
                        FilterChip(
                            selected = selectedQuality == mode,
                            onClick = { selectedQuality = mode },
                            label = { Text(mode.label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Searchable Dual-Layer OCR PDF", fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
                        Text("Embeds invisible selectable OCR text inside PDF", fontSize = 10.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = enableSearchOcr, onCheckedChange = { enableSearchOcr = it })
                }

                OutlinedTextField(
                    value = pwd,
                    onValueChange = { pwd = it },
                    label = { Text("128-bit PDF Password (Optional)") },
                    placeholder = { Text("Leave blank for unlocked PDF") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenWatermark()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.VerifiedUser, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (watermarkEnabled) "Watermark Active — Edit Stamp" else "Configure Watermark & Page Numbers")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSaveSettings(selectedQuality, enableSearchOcr, pwd.trim())
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
            ) {
                Text("Save Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun QrDecodedResultDialog(
    context: Context,
    result: QrDecodeResult?,
    isLoading: Boolean,
    onSaveToLibrary: (QrDecodeResult) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.QrCodeScanner, null, tint = Color(0xFF00CFA3))
                Text("QR & Barcode Decoder", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Running multi-pass ML Kit & ZXing decoder...", fontSize = 12.5.sp)
                    }
                } else if (result == null) {
                    Text(
                        "No QR code or barcode detected in this frame. Ensure the code fills a clear area and try again.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF00CFA3).copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "${result.format} • Engine: ${result.engine}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF00838F),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = result.text,
                            modifier = Modifier.padding(10.dp),
                            fontSize = 12.5.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!isLoading && result != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val trimmed = result.text.trim()
                    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                        OutlinedButton(onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(trimmed)))
                            }
                        }) {
                            Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open Link")
                        }
                    }
                    Button(onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("QR Code", result.text))
                        Toast.makeText(context, "Copied to clipboard!", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy")
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isLoading && result != null) {
                    TextButton(onClick = {
                        onSaveToLibrary(result)
                        onDismiss()
                    }) {
                        Text("Save to Library")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
fun ReceiptExpenseDialog(
    context: Context,
    initialReceipt: ReceiptParseModel?,
    isLoading: Boolean,
    errorMessage: String?,
    onSaveReceiptDoc: (ReceiptParseModel) -> Unit,
    onDismiss: () -> Unit
) {
    var merchant by remember(initialReceipt) { mutableStateOf(initialReceipt?.merchant ?: "") }
    var date by remember(initialReceipt) { mutableStateOf(initialReceipt?.date ?: "") }
    var currency by remember(initialReceipt) { mutableStateOf(initialReceipt?.currency ?: "PKR") }
    var category by remember(initialReceipt) { mutableStateOf(initialReceipt?.category ?: "Receipts") }
    var total by remember(initialReceipt) { mutableStateOf(initialReceipt?.total ?: "0.00") }
    var tax by remember(initialReceipt) { mutableStateOf(initialReceipt?.tax ?: "0.00") }
    val items = remember(initialReceipt) {
        mutableStateListOf<ReceiptItemModel>().apply {
            addAll(initialReceipt?.items ?: emptyList())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.ReceiptLong, null, tint = Color(0xFF00C853))
                Text("Receipt & Bill Ledger", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Parsing merchant, line items & totals...", fontSize = 12.5.sp)
                    }
                } else {
                    if (errorMessage != null) {
                        Text(errorMessage, color = Color(0xFFE65100), fontSize = 10.5.sp)
                    }
                    OutlinedTextField(
                        value = merchant,
                        onValueChange = { merchant = it },
                        label = { Text("Merchant / Vendor") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = date,
                            onValueChange = { date = it },
                            label = { Text("Date") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = category,
                            onValueChange = { category = it },
                            label = { Text("Category") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = "$currency $total",
                            onValueChange = { raw -> total = raw.replace(currency, "").trim() },
                            label = { Text("Grand Total ($currency)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = tax,
                            onValueChange = { tax = it },
                            label = { Text("Tax") },
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }

                    Text("Line Items (${items.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    items.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${item.qty}x ${item.name}", fontSize = 11.5.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("$currency ${item.price}", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                            IconButton(onClick = { items.removeAt(idx) }, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Default.Delete, null, tint = Color(0xFFEF4444), modifier = Modifier.size(14.dp))
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { items.add(ReceiptItemModel("New Item", "1", "0.00")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Line Item", fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            if (!isLoading) {
                Button(
                    onClick = {
                        val rows = listOf(listOf("Merchant", "Date", "Category", "Item", "Qty", "Price", "Tax", "Total")) +
                            (if (items.isEmpty()) listOf(listOf(merchant, date, category, "Receipt Total", "1", total, tax, total))
                            else items.map { listOf(merchant, date, category, it.name, it.qty, it.price, tax, total) })
                        val xUri = exportScanToXlsx(context, "${merchant.ifBlank { "Receipt" }}_$date", rows)
                        exportScanToCsv(context, "${merchant.ifBlank { "Receipt" }}_$date", rows)
                        val updated = ReceiptParseModel(
                            merchant = merchant,
                            date = date,
                            currency = currency,
                            category = category,
                            subtotal = total,
                            tax = tax,
                            total = total,
                            items = items.toList()
                        )
                        onSaveReceiptDoc(updated)
                        Toast.makeText(
                            context,
                            if (xUri != null) "Saved Receipt Excel (.xlsx) & CSV to Downloads!" else "Receipt saved to Library!",
                            Toast.LENGTH_LONG
                        ).show()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                ) {
                    Icon(Icons.Default.TableChart, null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Export .XLSX & Save")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun PdfMergeSplitToolboxDialog(
    context: Context,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(0) } // 0 = Merge, 1 = Split
    val selectedMergeUris = remember { mutableStateListOf<Uri>() }
    var mergeTitle by remember { mutableStateOf("Combined_Document") }

    var splitUri by remember { mutableStateOf<Uri?>(null) }
    var splitRange by remember { mutableStateOf("1-2") }
    var splitTitle by remember { mutableStateOf("Extracted_Pages") }

    var isWorking by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var outputUri by remember { mutableStateOf<Uri?>(null) }

    val mergePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            selectedMergeUris.clear()
            selectedMergeUris.addAll(uris)
            outputUri = null
            statusMsg = "Selected ${uris.size} PDF files."
        }
    }

    val splitPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            splitUri = uri
            outputUri = null
            statusMsg = "PDF loaded for page range extraction."
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFF0284C7))
                Text("PDF Merge & Split Toolbox", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                TabRow(selectedTabIndex = activeTab) {
                    Tab(
                        selected = activeTab == 0,
                        onClick = { activeTab = 0; outputUri = null; statusMsg = null },
                        text = { Text("Merge PDFs", fontSize = 12.sp) },
                        icon = { Icon(Icons.Default.MergeType, null, modifier = Modifier.size(16.dp)) }
                    )
                    Tab(
                        selected = activeTab == 1,
                        onClick = { activeTab = 1; outputUri = null; statusMsg = null },
                        text = { Text("Split Range", fontSize = 12.sp) },
                        icon = { Icon(Icons.Default.CallSplit, null, modifier = Modifier.size(16.dp)) }
                    )
                }

                if (activeTab == 0) {
                    OutlinedButton(
                        onClick = { mergePicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (selectedMergeUris.isEmpty()) "Select 2+ PDF Files" else "${selectedMergeUris.size} PDF(s) Selected — Change")
                    }
                    OutlinedTextField(
                        value = mergeTitle,
                        onValueChange = { mergeTitle = it },
                        label = { Text("Merged Filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedButton(
                        onClick = { splitPicker.launch(arrayOf("application/pdf")) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (splitUri == null) "Pick Source PDF" else "PDF Selected — Change")
                    }
                    OutlinedTextField(
                        value = splitRange,
                        onValueChange = { splitRange = it },
                        label = { Text("Pages to Extract (e.g. 1-3, 5)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = splitTitle,
                        onValueChange = { splitTitle = it },
                        label = { Text("Output Filename") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (isWorking) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp))
                        Text("Processing vector PDF...", fontSize = 12.sp)
                    }
                }
                if (statusMsg != null) {
                    Text(statusMsg!!, fontSize = 11.5.sp, color = Color(0xFF00838F), fontWeight = FontWeight.SemiBold)
                }
            }
        },
        confirmButton = {
            if (outputUri != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_STREAM, outputUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share PDF"))
                    }) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                    Button(onClick = {
                        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(outputUri, "application/pdf")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(viewIntent) }
                    }) {
                        Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Open")
                    }
                }
            } else {
                Button(
                    enabled = !isWorking && ((activeTab == 0 && selectedMergeUris.size >= 2) || (activeTab == 1 && splitUri != null)),
                    onClick = {
                        isWorking = true
                        statusMsg = null
                        scope.launch {
                            if (activeTab == 0) {
                                val (resUri, count) = mergePdfUrisToDownloads(context, selectedMergeUris, mergeTitle)
                                outputUri = resUri
                                statusMsg = if (resUri != null) "Merged $count pages into Documents/Hikmahscanner!" else "Failed to merge PDFs."
                            } else {
                                val (resUri, err) = splitPdfUriToDownloads(context, splitUri!!, splitRange, splitTitle)
                                outputUri = resUri
                                statusMsg = err ?: "Extracted pages ($splitRange) into Documents/Hikmahscanner!"
                            }
                            isWorking = false
                        }
                    }
                ) {
                    Text(if (activeTab == 0) "Merge PDFs" else "Extract Range")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
