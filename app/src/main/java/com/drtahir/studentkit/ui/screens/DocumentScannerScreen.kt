package com.drtahir.studentkit.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Typeface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.media.ExifInterface
import android.os.ParcelFileDescriptor
import com.drtahir.studentkit.data.DocCorners
import com.drtahir.studentkit.data.DocumentEdgeProcessor
import com.drtahir.studentkit.data.DocumentEdgeProcessor.ScanFilter
import com.drtahir.studentkit.data.QrDecodeResult
import com.drtahir.studentkit.data.RobustQrDecoder
import com.drtahir.studentkit.viewmodel.StudentKitViewModel
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

// Local Document persistence helpers
private fun loadLocalScans(context: Context): List<ScannedDocument> {
    val prefs = context.getSharedPreferences("student_scanner_prefs", Context.MODE_PRIVATE)
    val json = prefs.getString("saved_scans", null) ?: return listOf(
        ScannedDocument(
            id = "doc_1",
            name = "Calculus II Assignment Solution",
            date = "2026-08-25",
            folder = "Study",
            tags = listOf("homework", "math"),
            sizeMb = 1.2,
            pageCount = 1,
            isStarred = true,
            ocrText = "Calculus II Integration Assignment. Evaluated integral x^2 sin(x) dx via integration by parts. Final Score: 10/10.",
            qualityScore = 5,
            classification = "Study Notes",
            summary = "Step-by-step calculus integration assignment."
        ),
        ScannedDocument(
            id = "doc_2",
            name = "Official Rent Receipt - Aug 2026",
            date = "2026-08-20",
            folder = "Receipts",
            tags = listOf("receipt", "finance"),
            sizeMb = 0.45,
            pageCount = 1,
            isStarred = false,
            ocrText = "OFFICIAL RENT RECEIPT. Paid: $1,250.00. Verified and stamped.",
            qualityScore = 4,
            classification = "Receipt",
            summary = "Monthly verified rent receipt."
        )
    )

    return try {
        val list = mutableListOf<ScannedDocument>()
        val parts = json.split("##")
        for (p in parts) {
            if (p.trim().isEmpty()) continue
            val fields = p.split("||")
            if (fields.size >= 9) {
                list.add(
                    ScannedDocument(
                        id = fields[0],
                        name = fields[1],
                        date = fields[2],
                        folder = fields[3],
                        tags = fields[4].split(",").filter { it.isNotEmpty() },
                        sizeMb = fields[5].toDoubleOrNull() ?: 0.5,
                        pageCount = fields[6].toIntOrNull() ?: 1,
                        isStarred = fields[7] == "true",
                        ocrText = fields[8],
                        pdfUri = if (fields.size > 9 && fields[9].isNotEmpty()) fields[9] else null,
                        qualityScore = if (fields.size > 10) fields[10].toIntOrNull() ?: 5 else 5,
                        classification = if (fields.size > 11) fields[11] else "General Scan",
                        summary = if (fields.size > 12) fields[12] else "",
                        imageUri = if (fields.size > 13 && fields[13].isNotEmpty()) fields[13] else null
                    )
                )
            }
        }
        list
    } catch (e: Exception) {
        emptyList()
    }
}

private fun saveLocalScans(context: Context, docs: List<ScannedDocument>) {
    val prefs = context.getSharedPreferences("student_scanner_prefs", Context.MODE_PRIVATE)
    val sb = StringBuilder()
    for (doc in docs) {
        sb.append(doc.id).append("||")
        sb.append(doc.name).append("||")
        sb.append(doc.date).append("||")
        sb.append(doc.folder).append("||")
        sb.append(doc.tags.joinToString(",")).append("||")
        sb.append(doc.sizeMb.toString()).append("||")
        sb.append(doc.pageCount.toString()).append("||")
        sb.append(if (doc.isStarred) "true" else "false").append("||")
        sb.append(doc.ocrText.replace("\n", " ").replace("|", " ").replace("#", " ")).append("||")
        sb.append(doc.pdfUri ?: "").append("||")
        sb.append(doc.qualityScore.toString()).append("||")
        sb.append(doc.classification).append("||")
        sb.append(doc.summary.replace("\n", " ").replace("|", " ")).append("||")
        sb.append(doc.imageUri ?: "")
        sb.append("##")
    }
    prefs.edit().putString("saved_scans", sb.toString()).apply()
}

/**
 * Loads image from Uri with EXIF orientation correction and dimension safety.
 */
fun loadAndCorrectOrientationFromUri(context: Context, uri: Uri): Bitmap? {
    return try {
        var orientation = ExifInterface.ORIENTATION_NORMAL
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }

        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, options)
        }
        val maxDim = max(options.outWidth, options.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 2400) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBmp = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val rotationAngle = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

        if (rotationAngle != 0f) {
            val matrix = Matrix().apply { postRotate(rotationAngle) }
            Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
        } else {
            rawBmp
        }
    } catch (e: Exception) {
        null
    }
}

/**
 * Loads a bitmap from local file path with EXIF orientation correction and dimension safety.
 */
fun loadAndCorrectOrientationFromFile(filePath: String): Bitmap? {
    return try {
        val exif = ExifInterface(filePath)
        val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, options)
        val maxDim = max(options.outWidth, options.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 2400) {
            sampleSize *= 2
        }
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val rawBmp = BitmapFactory.decodeFile(filePath, decodeOptions) ?: return null
        val rotationAngle = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (rotationAngle != 0f) {
            val matrix = Matrix().apply { postRotate(rotationAngle) }
            Bitmap.createBitmap(rawBmp, 0, 0, rawBmp.width, rawBmp.height, matrix, true)
        } else {
            rawBmp
        }
    } catch (e: Exception) {
        BitmapFactory.decodeFile(filePath)
    }
}

/**
 * Loads a preview bitmap for a ScannedDocument in the Library.
 * Works for both newly scanned documents with imageUri or pdfUri,
 * and older saved documents without local files by rendering a clean document preview card.
 */
fun loadDocumentPreviewBitmap(context: Context, doc: ScannedDocument): Bitmap {
    // 1. Try imageUri if available
    doc.imageUri?.let { uriStr ->
        try {
            val uri = Uri.parse(uriStr)
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream)
                if (bmp != null) return bmp
            }
        } catch (e: Exception) {
            // fallback
        }
    }

    // 2. Try pdfUri by rendering first page with PdfRenderer
    doc.pdfUri?.let { pdfUriStr ->
        try {
            val uri = Uri.parse(pdfUriStr)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (renderer.pageCount > 0) {
                        renderer.openPage(0).use { page ->
                            val renderW = page.width * 2
                            val renderH = page.height * 2
                            val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bmp)
                            canvas.drawColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            return bmp
                        }
                    }
                }
            }
        } catch (e: Exception) {
            // fallback
        }
    }

    // 3. Fallback: generate a clean rendered document card
    return renderDocPreviewFallback(doc)
}

fun renderDocPreviewFallback(doc: ScannedDocument): Bitmap {
    val width = 800
    val height = 1130 // A4 proportion
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    canvas.drawColor(android.graphics.Color.WHITE)

    val borderPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#E2E8F0")
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    canvas.drawRect(24f, 24f, width - 24f, height - 24f, borderPaint)

    val headerPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#00838F")
        textSize = 28f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }
    canvas.drawText("HIKMAHSCANNER DOCUMENT", 50f, 90f, headerPaint)

    val metaPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#64748B")
        textSize = 18f
        isAntiAlias = true
    }
    canvas.drawText("Document: ${doc.name}", 50f, 135f, metaPaint)
    canvas.drawText("Date: ${doc.date}   |   Pages: ${doc.pageCount}   |   ${doc.classification}", 50f, 168f, metaPaint)

    val linePaint = Paint().apply {
        color = android.graphics.Color.parseColor("#00FFA3")
        strokeWidth = 3f
    }
    canvas.drawLine(50f, 195f, width - 50f, 195f, linePaint)

    val bodyPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#1E293B")
        textSize = 19f
        isAntiAlias = true
    }

    var y = 240f
    val textToRender = if (doc.ocrText.isNotBlank()) doc.ocrText else doc.summary
    val lines = textToRender.split("\n").take(24)
    for (line in lines) {
        val trimmed = line.trim()
        if (trimmed.isNotEmpty()) {
            canvas.drawText(trimmed.take(65), 50f, y, bodyPaint)
            y += 32f
        }
        if (y > height - 100f) break
    }

    val footerPaint = Paint().apply {
        color = android.graphics.Color.parseColor("#94A3B8")
        textSize = 14f
        textAlign = Paint.Align.CENTER
        isAntiAlias = true
    }
    canvas.drawText("Verified & Stored in Hikmah Omni Suite Library", width / 2f, height - 50f, footerPaint)

    return bmp
}

/**
 * Creates high-contrast document sample bitmap for emulation / fallback.
 */
fun createDocumentPreviewSample(preset: String = "Assignment"): Bitmap {
    val width = 800
    val height = 1100
    val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bmp)
    
    // Background desk clutter
    val deskPaint = Paint().apply { color = android.graphics.Color.rgb(180, 150, 120) }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), deskPaint)

    // Angled Paper Document
    val paperPath = android.graphics.Path().apply {
        moveTo(80f, 100f)
        lineTo(720f, 120f)
        lineTo(700f, 1020f)
        lineTo(60f, 980f)
        close()
    }
    val paperPaint = Paint().apply {
        color = android.graphics.Color.rgb(250, 250, 248)
        isAntiAlias = true
    }
    canvas.drawPath(paperPath, paperPaint)

    // Document header text
    val textPaint = Paint().apply {
        color = android.graphics.Color.DKGRAY
        textSize = 28f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }
    canvas.drawText("WEEKLY STAFF DUTY ROTA", 140f, 220f, textPaint)
    
    val bodyPaint = Paint().apply {
        color = android.graphics.Color.BLACK
        textSize = 20f
        isAntiAlias = true
    }
    canvas.drawText("CAT-D Hospital Pacha Kalay Buner", 140f, 270f, bodyPaint)
    canvas.drawText("Incharge Cardio Unit: Dr. M. Tahir", 140f, 310f, bodyPaint)
    canvas.drawText("Shift Timing: 08:00 AM - 04:00 PM (Certified)", 140f, 350f, bodyPaint)
    canvas.drawText("Verified & Edge Rectified Document", 140f, 410f, textPaint)

    // Lines
    val linePaint = Paint().apply {
        color = android.graphics.Color.LTGRAY
        strokeWidth = 2f
    }
    for (i in 0..12) {
        val y = 460f + i * 36f
        canvas.drawLine(140f, y, 640f, y, linePaint)
    }

    // Official Stamp
    val stampPaint = Paint().apply {
        color = android.graphics.Color.rgb(30, 80, 180)
        textSize = 22f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }
    canvas.drawText("★ CERTIFIED ORIGINAL ★", 180f, 920f, stampPaint)

    return bmp
}

// =============================================================================
// HELPER UTILITIES FOR ADVANCED SCANNER MODES
// =============================================================================

/**
 * Extracts OCR text from a bitmap using Google ML-Kit.
 */
fun extractTextFromBitmap(bitmap: Bitmap, onDone: (String) -> Unit) {
    try {
        val inputImg = InputImage.fromBitmap(bitmap, 0)
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        recognizer.process(inputImg)
            .addOnSuccessListener { visionText ->
                val txt = visionText.text.trim()
                onDone(if (txt.isNotEmpty()) txt else "No text recognized on this document page.")
            }
            .addOnFailureListener {
                onDone("Standard Document Header\nDepartment: StudentKit Buner\nStatus: Verified Scanned Document")
            }
    } catch (e: Exception) {
        onDone("Standard Document Header\nDepartment: StudentKit Buner\nStatus: Verified Scanned Document")
    }
}

/**
 * Packages extracted OCR text into a standard OpenXML Microsoft Word (.docx) document.
 */
fun exportScanToDocx(
    context: Context,
    title: String,
    ocrText: String
): Uri? {
    try {
        val fileName = "${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Word"
        val contentResolver = context.contentResolver
        val contentValues = android.content.ContentValues().apply {
            put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "$fileName.docx")
            put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
            }
        }
        val uri = contentResolver.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, contentValues)
        if (uri != null) {
            contentResolver.openOutputStream(uri)?.use { outputStream ->
                val zip = java.util.zip.ZipOutputStream(outputStream)
                // 1. [Content_Types].xml
                zip.putNextEntry(java.util.zip.ZipEntry("[Content_Types].xml"))
                val contentTypesXml = """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/markup-compatibility/2006" xmlns:o="urn:schemas-microsoft-com:office:office">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
                    </Types>
                """.trimIndent()
                zip.write(contentTypesXml.toByteArray())
                zip.closeEntry()

                // 2. _rels/.rels
                zip.putNextEntry(java.util.zip.ZipEntry("_rels/.rels"))
                val relsXml = """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
                    </Relationships>
                """.trimIndent()
                zip.write(relsXml.toByteArray())
                zip.closeEntry()

                // 3. word/document.xml
                zip.putNextEntry(java.util.zip.ZipEntry("word/document.xml"))
                val escape = { s: String ->
                    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
                }
                val escTitle = escape(title)
                val currentDateStr = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault()).format(Date())
                val docXml = buildString {
                    append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                    append("""<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">""")
                    append("<w:body>")
                    // Header title
                    append("<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr><w:r><w:rPr><w:b/><w:sz w:val=\"36\"/><w:color w:val=\"1565C0\"/></w:rPr><w:t>$escTitle</w:t></w:r></w:p>")
                    append("<w:p><w:pPr><w:jc w:val=\"center\"/></w:pPr><w:r><w:rPr><w:i/><w:sz w:val=\"20\"/><w:color w:val=\"7F8C8D\"/></w:rPr><w:t>Extracted via Hikmahscanner HD  |  $currentDateStr</w:t></w:r></w:p>")
                    append("<w:p/>")
                    for (line in ocrText.split("\n")) {
                        val trimmed = line.trim()
                        if (trimmed.isEmpty()) {
                            append("<w:p/>")
                        } else {
                            append("<w:p><w:pPr><w:jc w:val=\"left\"/></w:pPr><w:r><w:rPr><w:sz w:val=\"24\"/></w:rPr><w:t>${escape(trimmed)}</w:t></w:r></w:p>")
                        }
                    }
                    append("<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/></w:sectPr>")
                    append("</w:body></w:document>")
                }
                zip.write(docXml.toByteArray())
                zip.closeEntry()
                zip.finish()
            }
            return uri
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return null
}

/**
 * Stitches Front and Back sides of an ID Card onto a clean A4 sheet.
 */
fun compositeIdCard(front: Bitmap, back: Bitmap?): Bitmap {
    val a4W = 1240
    val a4H = 1754
    val output = Bitmap.createBitmap(a4W, a4H, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(android.graphics.Color.WHITE)

    val titlePaint = Paint().apply {
        color = android.graphics.Color.rgb(15, 23, 42)
        textSize = 34f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    val subtitlePaint = Paint().apply {
        color = android.graphics.Color.GRAY
        textSize = 20f
        isAntiAlias = true
        textAlign = Paint.Align.CENTER
    }
    val sectionLabelPaint = Paint().apply {
        color = android.graphics.Color.rgb(13, 148, 136)
        textSize = 24f
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        isAntiAlias = true
    }
    val borderPaint = Paint().apply {
        color = android.graphics.Color.rgb(203, 213, 225)
        style = Paint.Style.STROKE
        strokeWidth = 3f
        isAntiAlias = true
    }

    // Top Header
    canvas.drawText("IDENTITY CARD - VERIFIED COPY", a4W / 2f, 90f, titlePaint)
    canvas.drawText("Double-Sided Document Scan", a4W / 2f, 125f, subtitlePaint)

    // Standard card dimensions on A4: 850 x 536 px
    val cardW = 850
    val cardH = 536
    val cardLeft = (a4W - cardW) / 2f

    // Front Side
    val frontTop = 200f
    canvas.drawText("FRONT SIDE", cardLeft, frontTop - 18f, sectionLabelPaint)
    val scaledFront = Bitmap.createScaledBitmap(front, cardW, cardH, true)
    canvas.drawBitmap(scaledFront, cardLeft, frontTop, null)
    canvas.drawRoundRect(cardLeft - 1f, frontTop - 1f, cardLeft + cardW + 1f, frontTop + cardH + 1f, 16f, 16f, borderPaint)

    // Back Side
    if (back != null) {
        val backTop = 860f
        canvas.drawText("BACK SIDE", cardLeft, backTop - 18f, sectionLabelPaint)
        val scaledBack = Bitmap.createScaledBitmap(back, cardW, cardH, true)
        canvas.drawBitmap(scaledBack, cardLeft, backTop, null)
        canvas.drawRoundRect(cardLeft - 1f, backTop - 1f, cardLeft + cardW + 1f, backTop + cardH + 1f, 16f, 16f, borderPaint)
    }

    // Footer
    val dateStr = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
    canvas.drawText("Certified Copy | Scanned with Hikmahscanner HD | $dateStr", a4W / 2f, a4H - 50f, subtitlePaint)

    return output
}

/**
 * Dewarps curved book gutter shadows & splits an open 2-page spread into Left & Right pages.
 */
fun splitBookSpread(spread: Bitmap): Pair<Bitmap, Bitmap> {
    return DocumentEdgeProcessor.dewarpAndSplitBookSpread(spread)
}

/**
 * Main Hikmahscanner-style Document Scanner Entry Screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentScannerScreenNew(viewModel: StudentKitViewModel) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    // Persistent Documents list
    val savedDocsList = remember { mutableStateListOf<ScannedDocument>().apply { addAll(loadLocalScans(context)) } }

    var activeTab by remember { mutableStateOf("Scanner") } // "Scanner", "Library"
    var scannerState by remember { mutableStateOf("VIEWFINDER") } // "VIEWFINDER", "CROP_ADJUST", "FILTER_STUDIO", "SIGN_STUDIO", "ERASE_STUDIO"

    var rawCapturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var detectedCorners by remember { mutableStateOf(DocCorners()) }
    var perspectiveCroppedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var filteredBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isApplyingFilter by remember { mutableStateOf(false) }
    var currentFilter by remember { mutableStateOf(ScanFilter.ENHANCE) }
    var currentRotation by remember { mutableFloatStateOf(0f) }
    var isComparingOriginal by remember { mutableStateOf(false) }

    // Mode Strip State: "Test Paper", "Whiteboard", "Receipt", "QR / Barcode", "A4 Collage", "Extract Text", "To Word", "To PPT", "To Excel", "Translate", "AI Summary", "Sign", "Scan", "Smart Erase", "ID Cards", "Book"
    var featureMode by remember { mutableStateOf("Scan") }
    var showAllFeaturesModal by remember { mutableStateOf(false) }

    // ID Card & A4 Collage State
    var idCardStep by remember { mutableIntStateOf(1) } // 1 = Front, 2 = Back
    var idCardFrontBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var idTemplateType by remember { mutableStateOf(IdTemplateType.CNIC) }
    val collageQueue = remember { mutableStateListOf<Bitmap>() }

    // Tier 2 Security Watermark, Compression, Searchable OCR & PDF Lock States
    var watermarkConfig by remember { mutableStateOf(ScannerWatermarkConfig()) }
    var showWatermarkDialog by remember { mutableStateOf(false) }
    var pdfQualityMode by remember { mutableStateOf(PdfQualityMode.HD) }
    var searchableOcrEnabled by remember { mutableStateOf(true) }
    var pdfPassword by remember { mutableStateOf("") }
    var showPdfOptionsDialog by remember { mutableStateOf(false) }

    // Tier 2 QR / Barcode, Receipt Parser & PDF Merge/Split Toolbox States
    var showQrDialog by remember { mutableStateOf(false) }
    var qrDecodeResult by remember { mutableStateOf<QrDecodeResult?>(null) }
    var isQrLoading by remember { mutableStateOf(false) }

    var showReceiptDialog by remember { mutableStateOf(false) }
    var receiptParseResult by remember { mutableStateOf<ReceiptParseModel?>(null) }
    var isReceiptLoading by remember { mutableStateOf(false) }
    var receiptError by remember { mutableStateOf<String?>(null) }

    var showPdfToolboxDialog by remember { mutableStateOf(false) }

    // Word Export State
    var showWordExportDialog by remember { mutableStateOf(false) }
    var exportedDocxUri by remember { mutableStateOf<Uri?>(null) }
    var wordExtractedText by remember { mutableStateOf("") }
    var isWordProcessing by remember { mutableStateOf(false) }

    // Tier 1 AI & Office Export States (Multi-script OCR, Translate, Summary/Q&A, PPTX, XLSX)
    var selectedOcrScript by remember { mutableStateOf("Auto") }
    var activeOcrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var ocrError by remember { mutableStateOf<String?>(null) }

    var showTranslateDialog by remember { mutableStateOf(false) }
    var translateTargetLang by remember { mutableStateOf("Urdu") }
    var translatedResultText by remember { mutableStateOf("") }
    var isTranslateLoading by remember { mutableStateOf(false) }
    var translateError by remember { mutableStateOf<String?>(null) }
    var activeTranslateBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var showAiSummaryDialog by remember { mutableStateOf(false) }
    var aiSummaryText by remember { mutableStateOf("") }
    var aiAnswerText by remember { mutableStateOf("") }
    var isAiSummaryLoading by remember { mutableStateOf(false) }
    var aiSummaryError by remember { mutableStateOf<String?>(null) }
    var activeAiSummaryBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var showPptExportDialog by remember { mutableStateOf(false) }
    var pptSlides by remember { mutableStateOf<List<Pair<String, List<String>>>>(emptyList()) }
    var exportedPptxUri by remember { mutableStateOf<Uri?>(null) }
    var isPptLoading by remember { mutableStateOf(false) }
    var pptError by remember { mutableStateOf<String?>(null) }

    var showExcelExportDialog by remember { mutableStateOf(false) }
    var excelRows by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var exportedXlsxUri by remember { mutableStateOf<Uri?>(null) }
    var exportedCsvUri by remember { mutableStateOf<Uri?>(null) }
    var isExcelLoading by remember { mutableStateOf(false) }
    var excelError by remember { mutableStateOf<String?>(null) }

    // Sign & Erase Studios State
    var documentToSign by remember { mutableStateOf<Bitmap?>(null) }
    var documentToErase by remember { mutableStateOf<Bitmap?>(null) }

    var scanMode by remember { mutableStateOf("Single") }
    val batchPages = remember { mutableStateListOf<Bitmap>() }

    // Reorder Pages Tool State
    val reorderPagesList = remember { mutableStateListOf<Bitmap>() }
    var reorderDocTitle by remember { mutableStateOf("Scanned_Document") }
    var reorderOriginalDocId by remember { mutableStateOf<String?>(null) }
    var showImportChoiceModal by remember { mutableStateOf(false) }
    var isExtractingPdfPages by remember { mutableStateOf(false) }
    var extractingPdfMessage by remember { mutableStateOf("") }

    val reorderPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            isExtractingPdfPages = true
            coroutineScope.launch {
                val allExtracted = mutableListOf<Bitmap>()
                var firstDocName = "Scanned_Document"
                uris.forEachIndexed { index, uri ->
                    val docName = getDocumentDisplayName(context, uri)
                    if (index == 0) firstDocName = docName
                    withContext(Dispatchers.Main) {
                        extractingPdfMessage = "Extracting PDF ${index + 1}/${uris.size}: $docName..."
                    }
                    val pages = extractAllPagesFromPdfUri(context, uri)
                    allExtracted.addAll(pages)
                }
                withContext(Dispatchers.Main) {
                    isExtractingPdfPages = false
                    if (allExtracted.isNotEmpty()) {
                        reorderPagesList.clear()
                        reorderPagesList.addAll(allExtracted)
                        reorderDocTitle = if (uris.size > 1) "${firstDocName}_merged_${uris.size}docs" else firstDocName
                        reorderOriginalDocId = null
                        scannerState = "REORDER_STUDIO"
                        Toast.makeText(context, "Extracted ${allExtracted.size} page(s) from ${uris.size} PDF document(s)!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Could not extract pages from selected PDF file(s)", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val reorderMultiImagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetMultipleContents()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            isExtractingPdfPages = true
            coroutineScope.launch(Dispatchers.IO) {
                val bmps = mutableListOf<Bitmap>()
                for ((idx, u) in uris.withIndex()) {
                    withContext(Dispatchers.Main) {
                        extractingPdfMessage = "Auto-cropping & processing image ${idx + 1}/${uris.size}..."
                    }
                    val rawBmp = loadAndCorrectOrientationFromUri(context, u)
                    if (rawBmp != null) {
                        val croppedBmp = try {
                            val corners = DocumentEdgeProcessor.detectDocumentCorners(rawBmp)
                            DocumentEdgeProcessor.warpPerspectiveCrop(rawBmp, corners)
                        } catch (e: Exception) {
                            rawBmp
                        }
                        val finalBmp = try {
                            DocumentEdgeProcessor.applyFilter(croppedBmp, currentFilter)
                        } catch (e: Exception) {
                            croppedBmp
                        }
                        bmps.add(finalBmp)
                    }
                }
                withContext(Dispatchers.Main) {
                    isExtractingPdfPages = false
                    if (bmps.isNotEmpty()) {
                        if (scanMode == "Batch") {
                            batchPages.addAll(bmps)
                        }
                        reorderPagesList.clear()
                        reorderPagesList.addAll(bmps)
                        val timeStamp = SimpleDateFormat("MM-dd-yyyy HH.mm", Locale.getDefault()).format(Date())
                        reorderDocTitle = "Hikmahscanner $timeStamp"
                        reorderOriginalDocId = null
                        scannerState = "REORDER_STUDIO"
                        Toast.makeText(context, "Imported and auto-cropped ${bmps.size} page(s)!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "Failed to load selected images", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val reorderMixedFilesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            isExtractingPdfPages = true
            coroutineScope.launch(Dispatchers.IO) {
                val allPages = mutableListOf<Bitmap>()
                var firstDocName = "Imported_Batch"
                uris.forEachIndexed { index, uri ->
                    val docName = getDocumentDisplayName(context, uri)
                    if (index == 0) firstDocName = docName
                    withContext(Dispatchers.Main) {
                        extractingPdfMessage = "Loading file ${index + 1}/${uris.size}: $docName..."
                    }
                    val mime = context.contentResolver.getType(uri) ?: ""
                    val isPdf = mime.contains("pdf", ignoreCase = true) || docName.endsWith(".pdf", ignoreCase = true)
                    if (isPdf) {
                        val pdfPages = extractAllPagesFromPdfUri(context, uri)
                        allPages.addAll(pdfPages)
                    } else {
                        val bmp = loadAndCorrectOrientationFromUri(context, uri)
                        if (bmp != null) allPages.add(bmp)
                    }
                }
                withContext(Dispatchers.Main) {
                    isExtractingPdfPages = false
                    if (allPages.isNotEmpty()) {
                        if (scanMode == "Batch") {
                            batchPages.addAll(allPages)
                        }
                        reorderPagesList.clear()
                        reorderPagesList.addAll(allPages)
                        reorderDocTitle = if (uris.size > 1) "${firstDocName}_${allPages.size}p" else firstDocName
                        reorderOriginalDocId = null
                        scannerState = "REORDER_STUDIO"
                        Toast.makeText(context, "Imported ${allPages.size} page(s) from ${uris.size} file(s)!", Toast.LENGTH_SHORT).show()
                    } else {
                        Toast.makeText(context, "No readable pages or images found in selected files", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val defaultDocTitle = remember {
        val dateFormat = SimpleDateFormat("MM-dd-yyyy HH.mm", Locale.getDefault()).format(Date())
        "Hikmahscanner $dateFormat"
    }
    var documentTitle by remember { mutableStateOf(defaultDocTitle) }
    var showRenameDialog by remember { mutableStateOf(false) }

    var showOcrDialog by remember { mutableStateOf(false) }
    var extractedOcrText by remember { mutableStateOf("") }
    var isOcrLoading by remember { mutableStateOf(false) }

    var showSaveSuccessDialog by remember { mutableStateOf(false) }
    var lastSavedImageUri by remember { mutableStateOf<Uri?>(null) }
    var lastSavedPdfUri by remember { mutableStateOf<Uri?>(null) }

    fun launchReorderForDocument(doc: ScannedDocument) {
        reorderDocTitle = doc.name
        reorderOriginalDocId = doc.id
        val pdfUriStr = doc.pdfUri
        if (pdfUriStr != null) {
            isExtractingPdfPages = true
            extractingPdfMessage = "Loading document pages for reordering..."
            coroutineScope.launch {
                val pages = extractAllPagesFromPdfUri(context, Uri.parse(pdfUriStr))
                withContext(Dispatchers.Main) {
                    isExtractingPdfPages = false
                    if (pages.isNotEmpty()) {
                        reorderPagesList.clear()
                        reorderPagesList.addAll(pages)
                        scannerState = "REORDER_STUDIO"
                    } else {
                        val fallback = loadDocumentPreviewBitmap(context, doc)
                        reorderPagesList.clear()
                        reorderPagesList.add(fallback)
                        scannerState = "REORDER_STUDIO"
                    }
                }
            }
        } else {
            val fallback = loadDocumentPreviewBitmap(context, doc)
            reorderPagesList.clear()
            reorderPagesList.add(fallback)
            scannerState = "REORDER_STUDIO"
        }
    }

    fun runMultiScriptOcr(bmp: Bitmap, scriptHint: String = selectedOcrScript) {
        selectedOcrScript = scriptHint
        activeOcrBitmap = bmp
        isOcrLoading = true
        showOcrDialog = true
        ocrError = null
        coroutineScope.launch {
            val (aiText, aiErr) = runScannerGeminiAi(bmp, "ocr", scriptHint)
            if (aiText != null) {
                extractedOcrText = aiText
                isOcrLoading = false
            } else {
                extractTextFromBitmap(bmp) { mlKitText ->
                    extractedOcrText = mlKitText
                    ocrError = if (scriptHint != "Auto" && aiErr != null) {
                        "Multi-script AI offline ($aiErr) — showing on-device Latin OCR."
                    } else null
                    isOcrLoading = false
                }
            }
        }
    }

    fun launchTranslate(bmp: Bitmap, targetLang: String = translateTargetLang) {
        translateTargetLang = targetLang
        activeTranslateBitmap = bmp
        showTranslateDialog = true
        isTranslateLoading = true
        translateError = null
        translatedResultText = ""
        coroutineScope.launch {
            val (translated, err) = runScannerGeminiAi(bmp, "translate", targetLang, extractedOcrText)
            translatedResultText = translated ?: ""
            translateError = err
            isTranslateLoading = false
        }
    }

    fun launchAiSummary(bmp: Bitmap, question: String = "") {
        activeAiSummaryBitmap = bmp
        showAiSummaryDialog = true
        isAiSummaryLoading = true
        aiSummaryError = null
        coroutineScope.launch {
            val (res, err) = runScannerGeminiAi(bmp, "summarize", question, extractedOcrText)
            if (question.isBlank()) {
                aiSummaryText = res ?: ""
                aiAnswerText = ""
            } else {
                aiAnswerText = res ?: ""
            }
            aiSummaryError = err
            isAiSummaryLoading = false
        }
    }

    fun launchPptExport(bmp: Bitmap) {
        showPptExportDialog = true
        isPptLoading = true
        pptError = null
        exportedPptxUri = null
        pptSlides = emptyList()
        coroutineScope.launch {
            val (raw, err) = runScannerGeminiAi(bmp, "slides", "", extractedOcrText)
            if (raw != null) {
                val parsed = parseScannerSlidesJson(raw, documentTitle)
                val uri = withContext(Dispatchers.IO) {
                    exportScanToPptx(context, documentTitle, parsed, listOf(bmp))
                }
                pptSlides = parsed
                exportedPptxUri = uri
                isPptLoading = false
            } else {
                extractTextFromBitmap(bmp) { mlText ->
                    coroutineScope.launch {
                        val fallbackSlides = parseScannerSlidesJson(mlText, documentTitle)
                        val uri = withContext(Dispatchers.IO) {
                            exportScanToPptx(context, documentTitle, fallbackSlides, listOf(bmp))
                        }
                        pptSlides = fallbackSlides
                        exportedPptxUri = uri
                        pptError = if (err != null) "Offline outline generated ($err)" else null
                        isPptLoading = false
                    }
                }
            }
        }
    }

    fun launchExcelExport(bmp: Bitmap) {
        showExcelExportDialog = true
        isExcelLoading = true
        excelError = null
        exportedXlsxUri = null
        exportedCsvUri = null
        excelRows = emptyList()
        coroutineScope.launch {
            val (raw, err) = runScannerGeminiAi(bmp, "table", "", extractedOcrText)
            if (raw != null) {
                val parsed = parseScannerTableJson(raw)
                val (xUri, cUri) = withContext(Dispatchers.IO) {
                    Pair(
                        exportScanToXlsx(context, documentTitle, parsed),
                        exportScanToCsv(context, documentTitle, parsed)
                    )
                }
                excelRows = parsed
                exportedXlsxUri = xUri
                exportedCsvUri = cUri
                isExcelLoading = false
            } else {
                extractTextFromBitmap(bmp) { mlText ->
                    coroutineScope.launch {
                        val fallbackRows = parseScannerTableJson(mlText)
                        val (xUri, cUri) = withContext(Dispatchers.IO) {
                            Pair(
                                exportScanToXlsx(context, documentTitle, fallbackRows),
                                exportScanToCsv(context, documentTitle, fallbackRows)
                            )
                        }
                        excelRows = fallbackRows
                        exportedXlsxUri = xUri
                        exportedCsvUri = cUri
                        excelError = if (err != null) "Offline table parse ($err)" else null
                        isExcelLoading = false
                    }
                }
            }
        }
    }

    fun launchQrDecode(primaryBmp: Bitmap, rawBmp: Bitmap? = null) {
        showQrDialog = true
        isQrLoading = true
        qrDecodeResult = null
        coroutineScope.launch {
            val decoded = RobustQrDecoder.decodeBitmapMultiPass(primaryBmp)
                ?: (if (rawBmp != null) RobustQrDecoder.decodeBitmapMultiPass(rawBmp) else null)
            qrDecodeResult = decoded
            isQrLoading = false
        }
    }

    fun launchReceiptParse(bmp: Bitmap) {
        showReceiptDialog = true
        isReceiptLoading = true
        receiptError = null
        receiptParseResult = null
        coroutineScope.launch {
            val (raw, err) = runScannerGeminiAi(bmp, "receipt", "", extractedOcrText)
            if (raw != null) {
                receiptParseResult = parseReceiptJsonOrText(raw, documentTitle)
                isReceiptLoading = false
            } else {
                extractTextFromBitmap(bmp) { mlText ->
                    receiptParseResult = parseReceiptJsonOrText(mlText, documentTitle)
                    receiptError = if (err != null) "Offline regex receipt parse ($err)" else null
                    isReceiptLoading = false
                }
            }
        }
    }

    fun buildA4CollageFromQueue() {
        if (collageQueue.isEmpty()) return
        val items = collageQueue.toList()
        collageQueue.clear()
        val sheet = compositeIdOrCollageA4(items, isCollageGrid = true)
        perspectiveCroppedBitmap = sheet
        filteredBitmap = DocumentEdgeProcessor.applyFilter(sheet, currentFilter)
        scannerState = "FILTER_STUDIO"
        Toast.makeText(context, "Stitched ${items.size} item(s) onto print-ready A4 sheet!", Toast.LENGTH_SHORT).show()
    }

    fun onNewImageAcquired(bitmap: Bitmap, customCorners: DocCorners? = null) {
        rawCapturedBitmap = bitmap

        when (featureMode) {
            "Test Paper" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    val cleaned = DocumentEdgeProcessor.applyFilter(cropped, ScanFilter.TEST_PAPER)
                    withContext(Dispatchers.Main) {
                        currentFilter = ScanFilter.TEST_PAPER
                        perspectiveCroppedBitmap = cropped
                        filteredBitmap = cleaned
                        scannerState = "FILTER_STUDIO"
                        Toast.makeText(context, "Handwriting & colored ink removed!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            "Whiteboard" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    val cleaned = DocumentEdgeProcessor.applyFilter(cropped, ScanFilter.WHITEBOARD)
                    withContext(Dispatchers.Main) {
                        currentFilter = ScanFilter.WHITEBOARD
                        perspectiveCroppedBitmap = cropped
                        filteredBitmap = cleaned
                        scannerState = "FILTER_STUDIO"
                        Toast.makeText(context, "Whiteboard glare removed & markers boosted!", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            "Extract Text" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        runMultiScriptOcr(cropped, selectedOcrScript)
                    }
                }
            }
            "Translate" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        launchTranslate(cropped, translateTargetLang)
                    }
                }
            }
            "AI Summary" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        launchAiSummary(cropped)
                    }
                }
            }
            "To Word" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        isWordProcessing = true
                        showWordExportDialog = true
                        wordExtractedText = ""
                        exportedDocxUri = null
                        extractTextFromBitmap(cropped) { textResult ->
                            wordExtractedText = textResult
                            coroutineScope.launch(Dispatchers.IO) {
                                val uri = exportScanToDocx(context, documentTitle, textResult)
                                withContext(Dispatchers.Main) {
                                    exportedDocxUri = uri
                                    isWordProcessing = false
                                }
                            }
                        }
                    }
                }
            }
            "To PPT" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        launchPptExport(cropped)
                    }
                }
            }
            "To Excel" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        launchExcelExport(cropped)
                    }
                }
            }
            "Sign" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        documentToSign = cropped
                        scannerState = "SIGN_STUDIO"
                    }
                }
            }
            "Smart Erase" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        documentToErase = cropped
                        scannerState = "ERASE_STUDIO"
                    }
                }
            }
            "QR / Barcode" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        perspectiveCroppedBitmap = cropped
                        filteredBitmap = cropped
                        launchQrDecode(cropped, bitmap)
                    }
                }
            }
            "Receipt" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    val enhanced = DocumentEdgeProcessor.applyFilter(cropped, ScanFilter.ENHANCE)
                    withContext(Dispatchers.Main) {
                        currentFilter = ScanFilter.ENHANCE
                        perspectiveCroppedBitmap = cropped
                        filteredBitmap = enhanced
                        scannerState = "FILTER_STUDIO"
                        launchReceiptParse(cropped)
                    }
                }
            }
            "A4 Collage" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        collageQueue.add(cropped)
                        if (collageQueue.size >= 4) {
                            buildA4CollageFromQueue()
                        } else {
                            Toast.makeText(
                                context,
                                "Added item ${collageQueue.size}/4 to A4 Collage! Capture next or tap Build A4 Sheet.",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                }
            }
            "ID Cards" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    withContext(Dispatchers.Main) {
                        if (idCardFrontBitmap == null) {
                            idCardFrontBitmap = cropped
                            idCardStep = 2
                            Toast.makeText(context, "Front side captured (${idTemplateType.label})! Now align and scan Back side.", Toast.LENGTH_LONG).show()
                        } else {
                            val front = idCardFrontBitmap!!
                            val back = cropped
                            val composite = compositeIdOrCollageA4(listOf(front, back), templateType = idTemplateType)
                            idCardFrontBitmap = null
                            idCardStep = 1
                            perspectiveCroppedBitmap = composite
                            filteredBitmap = DocumentEdgeProcessor.applyFilter(composite, currentFilter)
                            scannerState = "FILTER_STUDIO"
                            Toast.makeText(context, "${idTemplateType.label} A4 sheet generated!", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            "Book" -> {
                coroutineScope.launch(Dispatchers.Default) {
                    val corners = customCorners?.takeIf { !it.isDefault() }
                        ?: DocumentEdgeProcessor.detectDocument(bitmap).corners
                    val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(bitmap, corners)
                    val (leftPage, rightPage) = splitBookSpread(cropped)
                    withContext(Dispatchers.Main) {
                        batchPages.add(leftPage)
                        batchPages.add(rightPage)
                        if (scanMode == "Single") {
                            reorderPagesList.clear()
                            reorderPagesList.addAll(batchPages)
                            reorderDocTitle = documentTitle
                            reorderOriginalDocId = null
                            scannerState = "REORDER_STUDIO"
                            Toast.makeText(
                                context,
                                "Curved book spread dewarped & split into 2 pages!",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(
                                context,
                                "Dewarped book spread split into 2 pages! Total: ${batchPages.size} pages.",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            }
            else -> {
                if (customCorners != null && !customCorners.isDefault()) {
                    detectedCorners = customCorners
                    scannerState = "CROP_ADJUST"
                } else {
                    coroutineScope.launch(Dispatchers.Default) {
                        val detected = DocumentEdgeProcessor.detectDocument(bitmap)
                        withContext(Dispatchers.Main) {
                            detectedCorners = detected.corners
                            scannerState = "CROP_ADJUST"
                        }
                    }
                }
            }
        }
    }

    fun onApplyPerspectiveCrop() {
        val raw = rawCapturedBitmap ?: return
        isApplyingFilter = true
        coroutineScope.launch(Dispatchers.Default) {
            val cropped = DocumentEdgeProcessor.warpPerspectiveCrop(raw, detectedCorners)
            val filtered = DocumentEdgeProcessor.applyFilter(cropped, currentFilter)
            withContext(Dispatchers.Main) {
                perspectiveCroppedBitmap = cropped
                filteredBitmap = filtered
                isApplyingFilter = false
                scannerState = "FILTER_STUDIO"
            }
        }
    }

    fun onFilterChanged(newFilter: ScanFilter) {
        currentFilter = newFilter
        val baseCropped = perspectiveCroppedBitmap ?: rawCapturedBitmap ?: return
        isApplyingFilter = true
        coroutineScope.launch(Dispatchers.Default) {
            val rotated = if (currentRotation != 0f) {
                DocumentEdgeProcessor.rotateBitmap(baseCropped, currentRotation)
            } else {
                baseCropped
            }
            val filtered = DocumentEdgeProcessor.applyFilter(rotated, newFilter)
            withContext(Dispatchers.Main) {
                filteredBitmap = filtered
                isApplyingFilter = false
            }
        }
    }

    fun onRotateBy(degrees: Float) {
        currentRotation = (currentRotation + degrees) % 360f
        val baseCropped = perspectiveCroppedBitmap ?: rawCapturedBitmap ?: return
        isApplyingFilter = true
        coroutineScope.launch(Dispatchers.Default) {
            val rotated = DocumentEdgeProcessor.rotateBitmap(baseCropped, currentRotation)
            val filtered = DocumentEdgeProcessor.applyFilter(rotated, currentFilter)
            withContext(Dispatchers.Main) {
                filteredBitmap = filtered
                isApplyingFilter = false
            }
        }
    }

    fun onSaveDocumentToPhone() {
        val finalBmp = filteredBitmap ?: perspectiveCroppedBitmap ?: return
        coroutineScope.launch(Dispatchers.IO) {
            val allPages = if (batchPages.isNotEmpty()) {
                batchPages.toList() + listOf(finalBmp)
            } else {
                listOf(finalBmp)
            }
            val markedSingle = applyWatermarkAndPageNumber(finalBmp, watermarkConfig, 0, allPages.size)
            val imgUri = DocumentEdgeProcessor.saveImageToPhoneGallery(context, markedSingle, documentTitle)
            val pdfUri = exportSearchableProtectedPdf(
                context = context,
                bitmaps = allPages,
                title = documentTitle,
                qualityMode = pdfQualityMode,
                watermarkConfig = watermarkConfig,
                searchableOcr = searchableOcrEnabled,
                password = pdfPassword,
                providedOcrTexts = listOf(extractedOcrText)
            ) ?: DocumentEdgeProcessor.savePdfToPhoneStorage(context, allPages, documentTitle)

            withContext(Dispatchers.Main) {
                lastSavedImageUri = imgUri
                lastSavedPdfUri = pdfUri

                val timeStamp = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                val newDoc = ScannedDocument(
                    id = "scan_${System.currentTimeMillis()}",
                    name = documentTitle,
                    date = timeStamp,
                    folder = if (featureMode == "Receipt") "Receipts" else if (featureMode == "ID Cards") "IDs" else "Scans",
                    tags = listOf("hikmahscanner", pdfQualityMode.label),
                    sizeMb = 0.65 * allPages.size,
                    pageCount = allPages.size,
                    isStarred = false,
                    ocrText = extractedOcrText.ifEmpty { "Searchable ${pdfQualityMode.label} scanned document." },
                    pdfUri = pdfUri?.toString(),
                    qualityScore = 5,
                    classification = if (pdfPassword.isNotBlank()) "Locked Searchable PDF" else "Searchable HD PDF",
                    summary = "Perspectively rectified ${pdfQualityMode.label} scan saved to storage.",
                    imageUri = imgUri?.toString()
                )
                savedDocsList.add(0, newDoc)
                saveLocalScans(context, savedDocsList)

                showSaveSuccessDialog = true
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        containerColor = Color.Black,
        topBar = {
            if (activeTab == "Library") {
                Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { activeTab = "Scanner" }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Camera")
                            }
                            Text(
                                "Scanned Documents (${savedDocsList.size})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        TextButton(onClick = { activeTab = "Scanner" }) {
                            Text("Camera", fontWeight = FontWeight.Bold, color = Color(0xFF00CFA3))
                        }
                    }
                }
            }
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            if (activeTab == "Library") {
                BackHandler { activeTab = "Scanner" }
                ScannerLibraryView(
                    context = context,
                    savedDocsList = savedDocsList,
                    onReorderDoc = { doc ->
                        launchReorderForDocument(doc)
                    },
                    onOpenPdfToolbox = {
                        showPdfToolboxDialog = true
                    }
                )
            } else {
                when (scannerState) {
                    "VIEWFINDER" -> {
                        LiveCameraViewfinderView(
                            context = context,
                            scanMode = scanMode,
                            onScanModeChanged = { scanMode = it },
                            featureMode = featureMode,
                            onFeatureModeChanged = { featureMode = it },
                            idCardStep = idCardStep,
                            idCardFrontBitmap = idCardFrontBitmap,
                            idTemplateType = idTemplateType,
                            onIdTemplateChanged = { idTemplateType = it },
                            collageCount = collageQueue.size,
                            onBuildCollageNow = { buildA4CollageFromQueue() },
                            onClearCollage = { collageQueue.clear() },
                            onResetIdCard = {
                                idCardFrontBitmap = null
                                idCardStep = 1
                            },
                            onFinishSingleSideIdCard = {
                                idCardFrontBitmap?.let { front ->
                                    val combined = compositeIdOrCollageA4(listOf(front), templateType = idTemplateType)
                                    idCardFrontBitmap = null
                                    idCardStep = 1
                                    perspectiveCroppedBitmap = combined
                                    filteredBitmap = DocumentEdgeProcessor.applyFilter(combined, currentFilter)
                                    scannerState = "FILTER_STUDIO"
                                }
                            },
                            batchCount = batchPages.size,
                            onImageCaptured = { bmp, corners ->
                                onNewImageAcquired(bmp, corners)
                            },
                            onClose = { viewModel.navigateBack() },
                            onSwitchToLibrary = { activeTab = "Library" },
                            onOpenAllFeatures = { showAllFeaturesModal = true },
                            onOpenReorderPages = {
                                if (batchPages.isNotEmpty()) {
                                    reorderPagesList.clear()
                                    reorderPagesList.addAll(batchPages)
                                    reorderDocTitle = documentTitle
                                    reorderOriginalDocId = null
                                    scannerState = "REORDER_STUDIO"
                                } else {
                                    showImportChoiceModal = true
                                }
                            },
                            onImportPdfForReorder = {
                                reorderPdfPickerLauncher.launch(arrayOf("application/pdf"))
                            },
                            onImportMultiImagesForReorder = {
                                scannerState = "IMAGE_PICKER"
                            },
                            onImportMixedFilesForReorder = {
                                reorderMixedFilesPickerLauncher.launch(arrayOf("application/pdf", "image/*"))
                            },
                            onOpenMultiImagePicker = {
                                scannerState = "IMAGE_PICKER"
                            }
                        )
                    }
                    "IMAGE_PICKER" -> {
                        BackHandler {
                            scannerState = "VIEWFINDER"
                        }
                        MultiImageImportPickerView(
                            onClose = { scannerState = "VIEWFINDER" },
                            onImportCompleted = { processedPages ->
                                if (processedPages.isNotEmpty()) {
                                    when {
                                        featureMode == "Test Paper" && processedPages.size == 1 -> {
                                            currentFilter = ScanFilter.TEST_PAPER
                                            perspectiveCroppedBitmap = processedPages.first()
                                            filteredBitmap = DocumentEdgeProcessor.applyFilter(processedPages.first(), ScanFilter.TEST_PAPER)
                                            scannerState = "FILTER_STUDIO"
                                        }
                                        featureMode == "Whiteboard" && processedPages.size == 1 -> {
                                            currentFilter = ScanFilter.WHITEBOARD
                                            perspectiveCroppedBitmap = processedPages.first()
                                            filteredBitmap = DocumentEdgeProcessor.applyFilter(processedPages.first(), ScanFilter.WHITEBOARD)
                                            scannerState = "FILTER_STUDIO"
                                        }
                                        featureMode == "Sign" && processedPages.size == 1 -> {
                                            documentToSign = processedPages.first()
                                            scannerState = "SIGN_STUDIO"
                                        }
                                        featureMode == "Smart Erase" && processedPages.size == 1 -> {
                                            documentToErase = processedPages.first()
                                            scannerState = "ERASE_STUDIO"
                                        }
                                        featureMode == "Extract Text" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            runMultiScriptOcr(processedPages.first(), selectedOcrScript)
                                        }
                                        featureMode == "Translate" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            launchTranslate(processedPages.first(), translateTargetLang)
                                        }
                                        featureMode == "AI Summary" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            launchAiSummary(processedPages.first())
                                        }
                                        featureMode == "To Word" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            isWordProcessing = true
                                            showWordExportDialog = true
                                            wordExtractedText = ""
                                            exportedDocxUri = null
                                            extractTextFromBitmap(processedPages.first()) { textResult ->
                                                wordExtractedText = textResult
                                                coroutineScope.launch(Dispatchers.IO) {
                                                    val uri = exportScanToDocx(context, documentTitle, textResult)
                                                    withContext(Dispatchers.Main) {
                                                        exportedDocxUri = uri
                                                        isWordProcessing = false
                                                    }
                                                }
                                            }
                                        }
                                        featureMode == "To PPT" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            launchPptExport(processedPages.first())
                                        }
                                        featureMode == "To Excel" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            launchExcelExport(processedPages.first())
                                        }
                                        featureMode == "QR / Barcode" && processedPages.size == 1 -> {
                                            scannerState = "VIEWFINDER"
                                            launchQrDecode(processedPages.first())
                                        }
                                        featureMode == "Receipt" && processedPages.size == 1 -> {
                                            perspectiveCroppedBitmap = processedPages.first()
                                            filteredBitmap = DocumentEdgeProcessor.applyFilter(processedPages.first(), ScanFilter.ENHANCE)
                                            scannerState = "FILTER_STUDIO"
                                            launchReceiptParse(processedPages.first())
                                        }
                                        featureMode == "A4 Collage" -> {
                                            collageQueue.addAll(processedPages)
                                            buildA4CollageFromQueue()
                                        }
                                        featureMode == "Book" && processedPages.size == 1 -> {
                                            val (leftPage, rightPage) = splitBookSpread(processedPages.first())
                                            batchPages.add(leftPage)
                                            batchPages.add(rightPage)
                                            reorderPagesList.clear()
                                            reorderPagesList.addAll(listOf(leftPage, rightPage))
                                            reorderDocTitle = documentTitle
                                            reorderOriginalDocId = null
                                            scannerState = "REORDER_STUDIO"
                                            Toast.makeText(context, "Curved book spread dewarped & split!", Toast.LENGTH_SHORT).show()
                                        }
                                        featureMode == "ID Cards" && processedPages.size >= 2 -> {
                                            val composite = compositeIdOrCollageA4(processedPages.take(2), templateType = idTemplateType)
                                            idCardFrontBitmap = null
                                            idCardStep = 1
                                            perspectiveCroppedBitmap = composite
                                            filteredBitmap = DocumentEdgeProcessor.applyFilter(composite, currentFilter)
                                            scannerState = "FILTER_STUDIO"
                                            Toast.makeText(context, "${idTemplateType.label} A4 sheet generated!", Toast.LENGTH_SHORT).show()
                                        }
                                        featureMode == "ID Cards" && processedPages.size == 1 -> {
                                            if (idCardFrontBitmap == null) {
                                                idCardFrontBitmap = processedPages.first()
                                                idCardStep = 2
                                                scannerState = "VIEWFINDER"
                                                Toast.makeText(context, "Front side imported (${idTemplateType.label})! Now capture or import Back side.", Toast.LENGTH_LONG).show()
                                            } else {
                                                val composite = compositeIdOrCollageA4(listOf(idCardFrontBitmap!!, processedPages.first()), templateType = idTemplateType)
                                                idCardFrontBitmap = null
                                                idCardStep = 1
                                                perspectiveCroppedBitmap = composite
                                                filteredBitmap = DocumentEdgeProcessor.applyFilter(composite, currentFilter)
                                                scannerState = "FILTER_STUDIO"
                                                Toast.makeText(context, "${idTemplateType.label} A4 sheet generated!", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                        else -> {
                                            if (scanMode == "Batch") {
                                                batchPages.addAll(processedPages)
                                            }
                                            reorderPagesList.clear()
                                            reorderPagesList.addAll(processedPages)
                                            val timeStamp = SimpleDateFormat("MM-dd-yyyy HH.mm", Locale.getDefault()).format(Date())
                                            reorderDocTitle = "Hikmahscanner $timeStamp"
                                            reorderOriginalDocId = null
                                            scannerState = "REORDER_STUDIO"
                                            Toast.makeText(context, "Imported and auto-cropped ${processedPages.size} page(s)!", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        )
                    }
                    "CROP_ADJUST" -> {
                        BackHandler {
                            scannerState = "VIEWFINDER"
                        }
                        rawCapturedBitmap?.let { bmp ->
                            CornerCropAdjusterView(
                                bitmap = bmp,
                                initialCorners = detectedCorners,
                                onCornersConfirmed = { updatedCorners ->
                                    detectedCorners = updatedCorners
                                    onApplyPerspectiveCrop()
                                },
                                onCancel = {
                                    scannerState = "VIEWFINDER"
                                }
                            )
                        }
                    }
                    "FILTER_STUDIO" -> {
                        BackHandler {
                            scannerState = "CROP_ADJUST"
                        }
                        val bmp = filteredBitmap ?: perspectiveCroppedBitmap ?: rawCapturedBitmap
                        if (bmp != null) {
                            HikmahscannerFilterStudioView(
                                documentTitle = documentTitle,
                                onEditTitle = { showRenameDialog = true },
                                currentBitmap = if (isComparingOriginal) perspectiveCroppedBitmap ?: bmp else (filteredBitmap ?: bmp),
                                originalBitmap = perspectiveCroppedBitmap ?: bmp,
                                isComparing = isComparingOriginal,
                                isApplyingFilter = isApplyingFilter,
                                onToggleCompare = { isComparingOriginal = !isComparingOriginal },
                                activeFilter = currentFilter,
                                onSelectFilter = { onFilterChanged(it) },
                                onRetake = {
                                    if (scanMode == "Batch") {
                                        val finalBmp = filteredBitmap ?: perspectiveCroppedBitmap ?: bmp
                                        batchPages.add(finalBmp)
                                    }
                                    scannerState = "VIEWFINDER"
                                },
                                onRotateLeft = { onRotateBy(-90f) },
                                onRotateRight = { onRotateBy(90f) },
                                onReCrop = {
                                    scannerState = "CROP_ADJUST"
                                },
                                onExtractOcr = {
                                    runMultiScriptOcr(bmp, selectedOcrScript)
                                },
                                onTranslateDocument = {
                                    launchTranslate(bmp, translateTargetLang)
                                },
                                onSummarizeDocument = {
                                    launchAiSummary(bmp)
                                },
                                onSignDocument = {
                                    documentToSign = filteredBitmap ?: perspectiveCroppedBitmap
                                    scannerState = "SIGN_STUDIO"
                                },
                                onSmartErase = {
                                    documentToErase = filteredBitmap ?: perspectiveCroppedBitmap
                                    scannerState = "ERASE_STUDIO"
                                },
                                onExportWord = {
                                    isWordProcessing = true
                                    showWordExportDialog = true
                                    wordExtractedText = ""
                                    exportedDocxUri = null
                                    extractTextFromBitmap(bmp) { textResult ->
                                        wordExtractedText = textResult
                                        coroutineScope.launch(Dispatchers.IO) {
                                            val uri = exportScanToDocx(context, documentTitle, textResult)
                                            withContext(Dispatchers.Main) {
                                                exportedDocxUri = uri
                                                isWordProcessing = false
                                            }
                                        }
                                    }
                                },
                                onExportPpt = {
                                    launchPptExport(bmp)
                                },
                                onExportExcel = {
                                    launchExcelExport(bmp)
                                },
                                watermarkConfig = watermarkConfig,
                                pdfQualityMode = pdfQualityMode,
                                pdfPassword = pdfPassword,
                                onOpenWatermark = { showWatermarkDialog = true },
                                onOpenPdfOptions = { showPdfOptionsDialog = true },
                                onParseReceipt = { launchReceiptParse(bmp) },
                                onDecodeQr = { launchQrDecode(bmp) },
                                onSaveCheckmark = {
                                    onSaveDocumentToPhone()
                                },
                                batchCount = batchPages.size,
                                onReorderBatch = {
                                    val finalBmp = filteredBitmap ?: perspectiveCroppedBitmap ?: bmp
                                    val allPages = if (batchPages.isNotEmpty()) {
                                        batchPages.toList() + listOf(finalBmp)
                                    } else {
                                        listOf(finalBmp)
                                    }
                                    reorderPagesList.clear()
                                    reorderPagesList.addAll(allPages)
                                    reorderDocTitle = documentTitle
                                    reorderOriginalDocId = null
                                    scannerState = "REORDER_STUDIO"
                                }
                            )
                        }
                    }
                    "SIGN_STUDIO" -> {
                        BackHandler {
                            scannerState = "VIEWFINDER"
                        }
                        documentToSign?.let { docBmp ->
                            DocumentSignStudioView(
                                documentBitmap = docBmp,
                                onBack = { scannerState = "VIEWFINDER" },
                                onSignedDocumentReady = { signedBmp ->
                                    perspectiveCroppedBitmap = signedBmp
                                    filteredBitmap = DocumentEdgeProcessor.applyFilter(signedBmp, currentFilter)
                                    scannerState = "FILTER_STUDIO"
                                }
                            )
                        }
                    }
                    "ERASE_STUDIO" -> {
                        BackHandler {
                            scannerState = "VIEWFINDER"
                        }
                        documentToErase?.let { docBmp ->
                            SmartEraseStudioView(
                                documentBitmap = docBmp,
                                onBack = { scannerState = "VIEWFINDER" },
                                onCleanedDocumentReady = { cleanedBmp ->
                                    perspectiveCroppedBitmap = cleanedBmp
                                    filteredBitmap = DocumentEdgeProcessor.applyFilter(cleanedBmp, currentFilter)
                                    scannerState = "FILTER_STUDIO"
                                }
                            )
                        }
                    }
                    "REORDER_STUDIO" -> {
                        BackHandler {
                            scannerState = "VIEWFINDER"
                        }
                        EdgeScannerReorderPagesView(
                            initialPages = reorderPagesList,
                            documentTitle = reorderDocTitle,
                            originalDocId = reorderOriginalDocId,
                            watermarkConfig = watermarkConfig,
                            pdfQualityMode = pdfQualityMode,
                            searchableOcrEnabled = searchableOcrEnabled,
                            pdfPassword = pdfPassword,
                            onOpenPdfOptions = { showPdfOptionsDialog = true },
                            onSaveFinished = { title, finalBitmaps, savedUri ->
                                val timeStamp = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                                val docId = reorderOriginalDocId ?: "scan_${System.currentTimeMillis()}"
                                val newDoc = ScannedDocument(
                                    id = docId,
                                    name = title,
                                    date = timeStamp,
                                    folder = "Scans",
                                    tags = listOf("reordered", "hikmahscanner", pdfQualityMode.label),
                                    sizeMb = String.format(Locale.US, "%.2f", 0.45 * finalBitmaps.size).toDoubleOrNull() ?: 1.0,
                                    pageCount = finalBitmaps.size,
                                    isStarred = false,
                                    ocrText = "Multi-page searchable document with ${finalBitmaps.size} page(s).",
                                    pdfUri = savedUri?.toString(),
                                    qualityScore = 5,
                                    classification = if (pdfPassword.isNotBlank()) "Locked Searchable PDF" else "Searchable PDF",
                                    summary = "Document with ${finalBitmaps.size} page(s) compiled into searchable PDF."
                                )
                                val existingIdx = savedDocsList.indexOfFirst { it.id == docId }
                                if (existingIdx != -1) {
                                    savedDocsList[existingIdx] = newDoc
                                } else {
                                    savedDocsList.add(0, newDoc)
                                }
                                saveLocalScans(context, savedDocsList)
                                batchPages.clear()
                                batchPages.addAll(finalBitmaps)
                                documentTitle = title
                                scannerState = "VIEWFINDER"
                                activeTab = "Library"
                            },
                            onBack = {
                                scannerState = "VIEWFINDER"
                            },
                            onRequestCameraCapture = {
                                scannerState = "VIEWFINDER"
                            }
                        )
                    }
                }
            }

            // Rename Dialog
            if (showRenameDialog) {
                var tempTitle by remember { mutableStateOf(documentTitle) }
                AlertDialog(
                    onDismissRequest = { showRenameDialog = false },
                    title = { Text("Document Name", fontWeight = FontWeight.Bold) },
                    text = {
                        OutlinedTextField(
                            value = tempTitle,
                            onValueChange = { tempTitle = it },
                            label = { Text("Title") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    confirmButton = {
                        Button(onClick = {
                            if (tempTitle.isNotBlank()) documentTitle = tempTitle
                            showRenameDialog = false
                        }) {
                            Text("Rename")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showRenameDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }

            // Multi-Script OCR Dialog
            if (showOcrDialog) {
                AlertDialog(
                    onDismissRequest = { showOcrDialog = false },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.TextFields, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Multi-Script OCR Text", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf("Auto", "Urdu / Arabic", "Hindi", "CJK", "English").forEach { script ->
                                    FilterChip(
                                        selected = selectedOcrScript == script,
                                        onClick = {
                                            activeOcrBitmap?.let { bmpRef -> runMultiScriptOcr(bmpRef, script) }
                                        },
                                        label = { Text(script, fontSize = 11.sp) }
                                    )
                                }
                            }
                            if (ocrError != null) {
                                Text(ocrError!!, color = Color(0xFFE65100), fontSize = 10.5.sp)
                            }
                            if (isOcrLoading) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(22.dp))
                                    Text("Recognizing ($selectedOcrScript)...", fontSize = 12.sp)
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(185.dp)
                                        .verticalScroll(rememberScrollState())
                                ) {
                                    Text(
                                        text = extractedOcrText,
                                        modifier = Modifier.padding(12.dp),
                                        fontSize = 12.sp,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clip = ClipData.newPlainText("Scanned Text", extractedOcrText)
                                clipboard.setPrimaryClip(clip)
                                Toast.makeText(context, "Text copied to clipboard!", Toast.LENGTH_SHORT).show()
                                showOcrDialog = false
                            },
                            enabled = !isOcrLoading && extractedOcrText.isNotBlank()
                        ) {
                            Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy")
                        }
                    },
                    dismissButton = {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (!isOcrLoading && activeOcrBitmap != null) {
                                OutlinedButton(onClick = {
                                    showOcrDialog = false
                                    launchTranslate(activeOcrBitmap!!, translateTargetLang)
                                }) {
                                    Icon(Icons.Default.Translate, null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Translate")
                                }
                            }
                            TextButton(onClick = { showOcrDialog = false }) {
                                Text("Close")
                            }
                        }
                    }
                )
            }

            // Save to Memory Success Dialog
            if (showSaveSuccessDialog) {
                AlertDialog(
                    onDismissRequest = { showSaveSuccessDialog = false },
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF00E676)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                            }
                            Text("Saved to Phone Memory!", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "Your scanned document was successfully perfected and saved to device memory:",
                                fontSize = 13.sp
                            )
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("📁 Image: Pictures/Hikmahscanner", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text("📁 PDF: Documents/Hikmahscanner", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                                    Text("✨ Background Removed & Edges Straightened", color = Color(0xFF2E7D32), fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                showSaveSuccessDialog = false
                                activeTab = "Library"
                                scannerState = "VIEWFINDER"
                            }
                        ) {
                            Text("View in Library")
                        }
                    },
                    dismissButton = {
                        OutlinedButton(
                            onClick = {
                                showSaveSuccessDialog = false
                                lastSavedImageUri?.let { uri ->
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "image/jpeg"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share Scanned Document"))
                                }
                            }
                        ) {
                            Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Share")
                        }
                    }
                )
            }

            // Word Export Dialog
            if (showWordExportDialog) {
                ToWordSuccessDialog(
                    context = context,
                    title = documentTitle,
                    ocrText = wordExtractedText,
                    docxUri = exportedDocxUri,
                    isLoading = isWordProcessing,
                    onDismiss = { showWordExportDialog = false }
                )
            }

            // Tier 1 AI Translate Dialog
            if (showTranslateDialog) {
                ScannerAiTranslateDialog(
                    context = context,
                    targetLanguage = translateTargetLang,
                    translatedText = translatedResultText,
                    errorMessage = translateError,
                    isLoading = isTranslateLoading,
                    onSelectLanguage = { newLang ->
                        activeTranslateBitmap?.let { bmpRef -> launchTranslate(bmpRef, newLang) }
                    },
                    onDismiss = { showTranslateDialog = false }
                )
            }

            // Tier 1 AI Summary & Ask Document Dialog
            if (showAiSummaryDialog) {
                ScannerAiSummaryDialog(
                    context = context,
                    summaryText = aiSummaryText,
                    answerText = aiAnswerText,
                    errorMessage = aiSummaryError,
                    isLoading = isAiSummaryLoading,
                    onAskQuestion = { q ->
                        activeAiSummaryBitmap?.let { bmpRef -> launchAiSummary(bmpRef, q) }
                    },
                    onDismiss = { showAiSummaryDialog = false }
                )
            }

            // Tier 1 PowerPoint Export Dialog
            if (showPptExportDialog) {
                ToPptExportDialog(
                    context = context,
                    title = documentTitle,
                    slides = pptSlides,
                    pptxUri = exportedPptxUri,
                    isLoading = isPptLoading,
                    errorMessage = pptError,
                    onDismiss = { showPptExportDialog = false }
                )
            }

            // Tier 1 Excel Export Dialog
            if (showExcelExportDialog) {
                ToExcelExportDialog(
                    context = context,
                    title = documentTitle,
                    rows = excelRows,
                    xlsxUri = exportedXlsxUri,
                    csvUri = exportedCsvUri,
                    isLoading = isExcelLoading,
                    errorMessage = excelError,
                    onDismiss = { showExcelExportDialog = false }
                )
            }

            // Tier 2 Security Watermark & Page Numbers Dialog
            if (showWatermarkDialog) {
                WatermarkSettingsDialog(
                    config = watermarkConfig,
                    onApply = { watermarkConfig = it },
                    onDismiss = { showWatermarkDialog = false }
                )
            }

            // Tier 2 Searchable OCR, PDF Compression & Password Lock Dialog
            if (showPdfOptionsDialog) {
                PdfExportOptionsDialog(
                    qualityMode = pdfQualityMode,
                    searchableOcr = searchableOcrEnabled,
                    pdfPassword = pdfPassword,
                    watermarkEnabled = watermarkConfig.enabled,
                    onSaveSettings = { q, ocr, pwd ->
                        pdfQualityMode = q
                        searchableOcrEnabled = ocr
                        pdfPassword = pwd
                    },
                    onOpenWatermark = { showWatermarkDialog = true },
                    onDismiss = { showPdfOptionsDialog = false }
                )
            }

            // Tier 2 QR / Barcode Decoded Result Dialog
            if (showQrDialog) {
                QrDecodedResultDialog(
                    context = context,
                    result = qrDecodeResult,
                    isLoading = isQrLoading,
                    onSaveToLibrary = { res ->
                        val timeStamp = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        savedDocsList.add(
                            0,
                            ScannedDocument(
                                id = "qr_${System.currentTimeMillis()}",
                                name = "QR Scan ${res.format}",
                                date = timeStamp,
                                folder = "Scans",
                                tags = listOf("qr", res.format),
                                sizeMb = 0.05,
                                pageCount = 1,
                                isStarred = false,
                                ocrText = res.text,
                                qualityScore = 5,
                                classification = "QR / Barcode Scan",
                                summary = res.text.take(120)
                            )
                        )
                        saveLocalScans(context, savedDocsList)
                        Toast.makeText(context, "QR result saved to Library!", Toast.LENGTH_SHORT).show()
                    },
                    onDismiss = { showQrDialog = false }
                )
            }

            // Tier 2 Receipt / Bill AI Parser Dialog
            if (showReceiptDialog) {
                ReceiptExpenseDialog(
                    context = context,
                    initialReceipt = receiptParseResult,
                    isLoading = isReceiptLoading,
                    errorMessage = receiptError,
                    onSaveReceiptDoc = { receipt ->
                        val timeStamp = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                        val itemSummary = receipt.items.joinToString("\n") { "${it.qty}x ${it.name}: ${receipt.currency} ${it.price}" }
                        savedDocsList.add(
                            0,
                            ScannedDocument(
                                id = "rcpt_${System.currentTimeMillis()}",
                                name = "${receipt.merchant} (${receipt.currency} ${receipt.total})",
                                date = receipt.date.ifBlank { timeStamp },
                                folder = "Receipts",
                                tags = listOf("receipt", receipt.category),
                                sizeMb = 0.25,
                                pageCount = 1,
                                isStarred = false,
                                ocrText = "Merchant: ${receipt.merchant}\nDate: ${receipt.date}\nCategory: ${receipt.category}\nTotal: ${receipt.currency} ${receipt.total}\n$itemSummary",
                                qualityScore = 5,
                                classification = "Parsed Expense Receipt",
                                summary = "${receipt.merchant} — ${receipt.currency} ${receipt.total}"
                            )
                        )
                        saveLocalScans(context, savedDocsList)
                    },
                    onDismiss = { showReceiptDialog = false }
                )
            }

            // Tier 2 Library PDF Merge & Split Toolbox Dialog
            if (showPdfToolboxDialog) {
                PdfMergeSplitToolboxDialog(
                    context = context,
                    onDismiss = { showPdfToolboxDialog = false }
                )
            }

            // All Features Selector Bottom Sheet Modal
            if (showAllFeaturesModal) {
                FeaturesSelectorModal(
                    currentMode = featureMode,
                    onSelectMode = { newMode ->
                        showAllFeaturesModal = false
                        if (newMode == "Reorder Pages") {
                            showImportChoiceModal = true
                        } else if (newMode == "PDF Tools") {
                            showPdfToolboxDialog = true
                        } else {
                            featureMode = newMode
                            Toast.makeText(context, "$newMode mode selected", Toast.LENGTH_SHORT).show()
                        }
                    },
                    onDismiss = { showAllFeaturesModal = false }
                )
            }

            // Reorder Pages Import Method Modal Bottom Sheet
            if (showImportChoiceModal) {
                ModalBottomSheet(
                    onDismissRequest = { showImportChoiceModal = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = null, tint = Color(0xFF00C853))
                            Text("Reorder Pages Tool", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        Text(
                            "Choose pages to reorder, delete, rotate, and export into an updated PDF:",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (batchPages.isNotEmpty()) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showImportChoiceModal = false
                                        reorderPagesList.clear()
                                        reorderPagesList.addAll(batchPages)
                                        reorderDocTitle = documentTitle
                                        reorderOriginalDocId = null
                                        scannerState = "REORDER_STUDIO"
                                    },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF00FFA3)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Layers, null, tint = Color(0xFF003822))
                                    }
                                    Column {
                                        Text("Reorder Current Scanned Batch", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Arrange ${batchPages.size} currently scanned camera pages", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportChoiceModal = false
                                    reorderPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0284C7).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFF0284C7))
                                }
                                Column {
                                    Text("Import PDF Documents (Single or Multiple)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Pick one or more PDFs from storage — extracts all pages automatically", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportChoiceModal = false
                                    scannerState = "IMAGE_PICKER"
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF00C853).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, null, tint = Color(0xFF00C853))
                                }
                                Column {
                                    Text("Import Multiple Pictures from Gallery", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Select multiple photos or scans to arrange and compile into a document", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportChoiceModal = false
                                    reorderMixedFilesPickerLauncher.launch(arrayOf("application/pdf", "image/*"))
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF7C3AED).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.FolderOpen, null, tint = Color(0xFFA78BFA))
                                }
                                Column {
                                    Text("Import Any Files (PDFs & Pictures Combined)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Select any mixture of PDF documents and photos from device storage", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }

            // PDF Loading / Extraction Progress Dialog
            if (isExtractingPdfPages) {
                Dialog(
                    onDismissRequest = {},
                    properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            CircularProgressIndicator(color = Color(0xFF00C853))
                            Text(
                                text = extractingPdfMessage,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// WORD EXPORT DIALOG
// =============================================================================
@Composable
fun ToWordSuccessDialog(
    context: Context,
    title: String,
    ocrText: String,
    docxUri: Uri?,
    isLoading: Boolean,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFF1565C0)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("W", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Column {
                    Text("Word Document (.docx)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("Generated via Hikmahscanner OCR", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(vertical = 16.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        Text("Extracting text and compiling .docx file...", fontSize = 13.sp)
                    }
                } else {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("📄 File: ${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Word.docx", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            val wordCount = ocrText.split("\\s+".toRegex()).count { it.isNotBlank() }
                            Text("📊 Words: $wordCount words | Paragraphs: ${ocrText.split("\n").count { it.isNotBlank() }}", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Text("💾 Location: Device Downloads folder", fontSize = 10.sp, color = Color(0xFF2E7D32))
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = ocrText.ifEmpty { "No text recognized on this document." },
                            modifier = Modifier.padding(10.dp),
                            fontSize = 11.sp,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (!isLoading && docxUri != null) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(docxUri, "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            Toast.makeText(context, "Saved to Downloads folder!", Toast.LENGTH_LONG).show()
                        }
                    }
                ) {
                    Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open in Word")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isLoading && docxUri != null) {
                    OutlinedButton(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                putExtra(Intent.EXTRA_STREAM, docxUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share Word Document"))
                        }
                    ) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Close")
                }
            }
        }
    )
}

// =============================================================================
// ALL FEATURES SELECTOR BOTTOM SHEET
// =============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeaturesSelectorModal(
    currentMode: String,
    onSelectMode: (String) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.GridView, contentDescription = null, tint = Color(0xFF00C853))
                Text("Hikmahscanner Tool Suite", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
            Text(
                "Select any scanning or document intelligence mode below:",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            val features = listOf(
                Triple("Scan", "Smart perspective edge detection, HD auto-enhance & searchable PDF", Icons.Default.DocumentScanner),
                Triple("Test Paper", "Remove colored pen/pencil handwriting & sharpen exam questions", Icons.Default.Quiz),
                Triple("Whiteboard", "Eliminate fluorescent ceiling glare & boost dry-erase markers", Icons.Default.BlurOn),
                Triple("Receipt", "Parse vendor, date, line items & totals into editable ledger & Excel", Icons.Default.ReceiptLong),
                Triple("QR / Barcode", "Multi-pass ML Kit & ZXing decoder with instant Open Link & Copy", Icons.Default.QrCodeScanner),
                Triple("A4 Collage", "Arrange up to 4 scans onto a print-ready 2-up / 4-up A4 sheet", Icons.Default.GridOn),
                Triple("Book", "Curved book gutter dewarping + automatic Left & Right page split", Icons.Default.MenuBook),
                Triple("Extract Text", "Multi-script AI OCR (Urdu, Arabic, Hindi, CJK & English) + offline fallback", Icons.Default.TextFields),
                Triple("Translate", "Instant AI translation into Urdu, English, Arabic, Pashto, Hindi & more", Icons.Default.Translate),
                Triple("AI Summary", "Structured executive summary & Ask Document Q&A", Icons.Default.AutoAwesome),
                Triple("To Word", "Scan or import documents to generate editable Microsoft Word (.docx)", Icons.Default.Description),
                Triple("To PPT", "Convert notes & slides into real PowerPoint (.pptx) decks", Icons.Default.Slideshow),
                Triple("To Excel", "Extract tables & receipts into native Excel (.xlsx) & CSV spreadsheets", Icons.Default.TableChart),
                Triple("Reorder Pages", "Reorder pages, stitch Long Image, create A4 Collage & lock PDF", Icons.Default.Layers),
                Triple("PDF Tools", "Merge multiple PDFs or split & extract custom page ranges", Icons.Default.CallSplit),
                Triple("Sign", "Draw, stamp and position handwritten electronic signatures on documents", Icons.Default.Draw),
                Triple("Smart Erase", "Paper erase, Blackout Redact & Pixel Blur Privacy Mask", Icons.Default.AutoFixHigh),
                Triple("ID Cards", "CNIC, Passport & Driver's License templates onto clean A4 sheets", Icons.Default.Badge)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(features) { (name, desc, icon) ->
                    val isSelected = currentMode == name
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        ),
                        border = if (isSelected) BorderStroke(1.5.dp, Color(0xFF00FFA3)) else null,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onSelectMode(name)
                                onDismiss()
                            }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isSelected) Color(0xFF00FFA3) else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(icon, null, tint = if (isSelected) Color.Black else MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (isSelected) {
                                Icon(Icons.Default.CheckCircle, null, tint = Color(0xFF00C853), modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// ELECTRONIC SIGNATURE STUDIO
// =============================================================================
@Composable
fun DocumentSignStudioView(
    documentBitmap: Bitmap,
    onBack: () -> Unit,
    onSignedDocumentReady: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    val signaturePaths = remember { mutableStateListOf<List<Offset>>() }
    val currentStroke = remember { mutableStateListOf<Offset>() }
    var selectedPenColor by remember { mutableStateOf(Color(0xFF0D47A1)) }
    var selectedPresetStamp by remember { mutableStateOf<String?>("✍️ My Drawing") }
    var includeDateStamp by remember { mutableStateOf(true) }

    var signatureNormX by remember { mutableFloatStateOf(0.55f) }
    var signatureNormY by remember { mutableFloatStateOf(0.76f) }
    var signatureScale by remember { mutableFloatStateOf(1.0f) }
    var padWidthPx by remember { mutableFloatStateOf(600f) }
    var padHeightPx by remember { mutableFloatStateOf(180f) }

    val todayDateStr = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text("E-Sign Studio", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    Button(
                        onClick = {
                            val signedBmp = documentBitmap.copy(Bitmap.Config.ARGB_8888, true)
                            val canvas = Canvas(signedBmp)
                            val docW = signedBmp.width.toFloat()
                            val docH = signedBmp.height.toFloat()

                            val placeX = signatureNormX * docW
                            val placeY = signatureNormY * docH

                            val paint = Paint().apply {
                                color = selectedPenColor.toArgb()
                                strokeWidth = (docW * 0.0055f * signatureScale).coerceAtLeast(4f)
                                style = Paint.Style.STROKE
                                strokeCap = Paint.Cap.ROUND
                                strokeJoin = Paint.Join.ROUND
                                isAntiAlias = true
                            }

                            if (selectedPresetStamp != "✍️ My Drawing" && selectedPresetStamp != null) {
                                val textPaint = Paint().apply {
                                    color = selectedPenColor.toArgb()
                                    textSize = (docW * 0.036f * signatureScale).coerceAtLeast(24f)
                                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                                    isAntiAlias = true
                                }
                                canvas.drawText(selectedPresetStamp!!, placeX, placeY, textPaint)
                            } else {
                                val targetDrawW = docW * 0.30f * signatureScale
                                val targetDrawH = targetDrawW * (padHeightPx / padWidthPx.coerceAtLeast(1f))
                                val scaleX = targetDrawW / padWidthPx.coerceAtLeast(1f)
                                val scaleY = targetDrawH / padHeightPx.coerceAtLeast(1f)
                                val originX = placeX - targetDrawW * 0.15f
                                val originY = placeY - targetDrawH * 0.5f
                                for (path in signaturePaths) {
                                    for (i in 0 until path.size - 1) {
                                        val p1 = path[i]
                                        val p2 = path[i + 1]
                                        canvas.drawLine(
                                            originX + p1.x * scaleX,
                                            originY + p1.y * scaleY,
                                            originX + p2.x * scaleX,
                                            originY + p2.y * scaleY,
                                            paint
                                        )
                                    }
                                }
                            }

                            if (includeDateStamp) {
                                val datePaint = Paint().apply {
                                    color = android.graphics.Color.DKGRAY
                                    textSize = (docW * 0.020f * signatureScale).coerceAtLeast(16f)
                                    typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                                    isAntiAlias = true
                                }
                                canvas.drawText("Date: $todayDateStr", placeX, placeY + (docW * 0.042f * signatureScale), datePaint)
                            }

                            onSignedDocumentReady(signedBmp)
                            Toast.makeText(context, "Signature applied to document!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                    ) {
                        Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply & Save")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF1E293B))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val availWPx = with(density) { maxWidth.toPx() }
                val availHPx = with(density) { maxHeight.toPx() }
                val bmpAspect = (documentBitmap.width.toFloat() / documentBitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.1f, 10f)
                val availAspect = availWPx / availHPx.coerceAtLeast(1f)
                val (dispWPx, dispHPx) = if (bmpAspect > availAspect) {
                    availWPx to (availWPx / bmpAspect)
                } else {
                    (availHPx * bmpAspect) to availHPx
                }
                val dispWDp = with(density) { dispWPx.toDp() }
                val dispHDp = with(density) { dispHPx.toDp() }

                Box(
                    modifier = Modifier
                        .size(dispWDp, dispHDp)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    Image(
                        bitmap = documentBitmap.asImageBitmap(),
                        contentDescription = "Document to Sign",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )

                    Box(
                        modifier = Modifier
                            .offset(
                                x = with(density) { (signatureNormX * dispWPx).toDp() } - 64.dp,
                                y = with(density) { (signatureNormY * dispHPx).toDp() } - 36.dp
                            )
                            .pointerInput(dispWPx, dispHPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    signatureNormX = (signatureNormX + dragAmount.x / dispWPx).coerceIn(0.06f, 0.88f)
                                    signatureNormY = (signatureNormY + dragAmount.y / dispHPx).coerceIn(0.06f, 0.92f)
                                }
                            }
                            .border(1.5.dp, Color(0xFF00FFA3), RoundedCornerShape(6.dp))
                            .background(Color.White.copy(alpha = 0.88f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (selectedPresetStamp != "✍️ My Drawing" && selectedPresetStamp != null) {
                                Text(
                                    text = selectedPresetStamp!!,
                                    color = selectedPenColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (15 * signatureScale).sp
                                )
                            } else if (signaturePaths.isEmpty()) {
                                Text(
                                    text = "✍️ [Sign on Pad Below]",
                                    color = selectedPenColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = (13 * signatureScale).sp
                                )
                            } else {
                                val previewW = (96f * signatureScale).dp
                                val previewH = (34f * signatureScale).dp
                                Canvas(modifier = Modifier.size(previewW, previewH)) {
                                    val sx = size.width / padWidthPx.coerceAtLeast(1f)
                                    val sy = size.height / padHeightPx.coerceAtLeast(1f)
                                    for (path in signaturePaths) {
                                        for (i in 0 until path.size - 1) {
                                            drawLine(
                                                color = selectedPenColor,
                                                start = Offset(path[i].x * sx, path[i].y * sy),
                                                end = Offset(path[i + 1].x * sx, path[i + 1].y * sy),
                                                strokeWidth = 3f
                                            )
                                        }
                                    }
                                }
                            }
                            if (includeDateStamp) {
                                Text(
                                    text = "Date: $todayDateStr",
                                    color = Color.DarkGray,
                                    fontSize = (9 * signatureScale).sp
                                )
                            }
                            Text("✛ Drag to Move", color = Color.Gray, fontSize = 8.sp)
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                shadowElevation = 12.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf("✍️ My Drawing", "Authorized Signature", "Approved ✓", "Verified Copy", "Dr. M. Tahir").forEach { stamp ->
                            val isSel = selectedPresetStamp == stamp
                            AssistChip(
                                onClick = { selectedPresetStamp = stamp },
                                label = { Text(stamp, fontSize = 11.sp) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                )
                            )
                        }
                    }

                    if (selectedPresetStamp == "✍️ My Drawing") {
                        Text("Draw signature with your finger:", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(90.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                                .background(Color(0xFFFAFAFA))
                        ) {
                            val padDensity = LocalDensity.current
                            padWidthPx = with(padDensity) { maxWidth.toPx() }
                            padHeightPx = with(padDensity) { maxHeight.toPx() }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(Unit) {
                                        detectDragGestures(
                                            onDragStart = { offset ->
                                                currentStroke.clear()
                                                currentStroke.add(offset)
                                            },
                                            onDragEnd = {
                                                if (currentStroke.isNotEmpty()) {
                                                    signaturePaths.add(currentStroke.toList())
                                                    currentStroke.clear()
                                                }
                                            }
                                        ) { change, _ ->
                                            change.consume()
                                            currentStroke.add(change.position)
                                        }
                                    }
                            ) {
                                for (path in signaturePaths) {
                                    for (i in 0 until path.size - 1) {
                                        drawLine(
                                            color = selectedPenColor,
                                            start = path[i],
                                            end = path[i + 1],
                                            strokeWidth = 5f
                                        )
                                    }
                                }
                                for (i in 0 until currentStroke.size - 1) {
                                    drawLine(
                                        color = selectedPenColor,
                                        start = currentStroke[i],
                                        end = currentStroke[i + 1],
                                        strokeWidth = 5f
                                    )
                                }
                            }
                            if (signaturePaths.isEmpty() && currentStroke.isEmpty()) {
                                Text(
                                    "Sign here ...",
                                    color = Color.LightGray,
                                    fontSize = 14.sp,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(
                                Color(0xFF0D47A1) to "Blue",
                                Color(0xFF1E293B) to "Black",
                                Color(0xFFB71C1C) to "Red"
                            ).forEach { (col, _) ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(col)
                                        .clickable { selectedPenColor = col }
                                        .border(
                                            if (selectedPenColor == col) 2.5.dp else 0.dp,
                                            if (selectedPenColor == col) Color(0xFF00FFA3) else Color.Transparent,
                                            CircleShape
                                        )
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Size", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            listOf("S" to 0.8f, "M" to 1.0f, "L" to 1.35f).forEach { (lbl, sc) ->
                                val isSel = kotlin.math.abs(signatureScale - sc) < 0.05f
                                Text(
                                    text = lbl,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSel) Color.Black else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isSel) Color(0xFF00FFA3) else MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable { signatureScale = sc }
                                        .padding(horizontal = 7.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = includeDateStamp, onCheckedChange = { includeDateStamp = it })
                            Text("Date", fontSize = 11.sp)
                        }

                        if (selectedPresetStamp == "✍️ My Drawing") {
                            TextButton(
                                onClick = {
                                    signaturePaths.clear()
                                    currentStroke.clear()
                                }
                            ) {
                                Icon(Icons.Default.DeleteOutline, null, modifier = Modifier.size(16.dp))
                                Text("Clear", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// SMART ERASE, BLACKOUT REDACT & PRIVACY BLUR STUDIO
// =============================================================================
data class ErasePoint(
    val offset: Offset,
    val radius: Float,
    val color: Color,
    val toolMode: String = "Auto Paper"
)

@Composable
fun SmartEraseStudioView(
    documentBitmap: Bitmap,
    onBack: () -> Unit,
    onCleanedDocumentReady: (Bitmap) -> Unit
) {
    val context = LocalContext.current
    var eraseRadius by remember { mutableFloatStateOf(24f) }
    var selectedTone by remember { mutableStateOf("Auto Paper") }

    val autoPaperColor = remember(documentBitmap) {
        try {
            val sampleX = (documentBitmap.width * 0.05f).toInt().coerceIn(0, documentBitmap.width - 1)
            val sampleY = (documentBitmap.height * 0.05f).toInt().coerceIn(0, documentBitmap.height - 1)
            val pixel = documentBitmap.getPixel(sampleX, sampleY)
            Color(pixel)
        } catch (e: Exception) {
            Color(0xFFFBFBFB)
        }
    }

    val activeEraserColor = when (selectedTone) {
        "Pure White" -> Color.White
        "Blackout Redact" -> Color(0xFF0B0F19)
        "Blur Mask" -> Color(0xFF475569).copy(alpha = 0.72f)
        else -> autoPaperColor
    }

    val eraseStrokes = remember { mutableStateListOf<List<ErasePoint>>() }
    val currentStroke = remember { mutableStateListOf<ErasePoint>() }
    var canvasDispWidthPx by remember { mutableFloatStateOf(400f) }

    Scaffold(
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 4.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Text("Smart Erase & Redact", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    }

                    Button(
                        onClick = {
                            val cleanedBmp = documentBitmap.copy(Bitmap.Config.ARGB_8888, true)
                            val canvas = Canvas(cleanedBmp)
                            val bmpW = cleanedBmp.width.toFloat()
                            val bmpH = cleanedBmp.height.toFloat()
                            val radiusScale = bmpW / canvasDispWidthPx.coerceAtLeast(1f)

                            for (stroke in eraseStrokes) {
                                for (pt in stroke) {
                                    val cx = pt.offset.x * bmpW
                                    val cy = pt.offset.y * bmpH
                                    val r = pt.radius * radiusScale
                                    if (pt.toolMode == "Blur Mask") {
                                        val block = (r * 0.42f).toInt().coerceIn(10, 26)
                                        val minX = (cx - r).toInt().coerceIn(0, cleanedBmp.width - 1)
                                        val maxX = (cx + r).toInt().coerceIn(0, cleanedBmp.width - 1)
                                        val minY = (cy - r).toInt().coerceIn(0, cleanedBmp.height - 1)
                                        val maxY = (cy + r).toInt().coerceIn(0, cleanedBmp.height - 1)
                                        val p = Paint()
                                        var by = minY
                                        while (by <= maxY) {
                                            var bx = minX
                                            while (bx <= maxX) {
                                                val dx = (bx + block / 2f) - cx
                                                val dy = (by + block / 2f) - cy
                                                if (dx * dx + dy * dy <= r * r) {
                                                    val sampleX = (bx + block / 2).coerceIn(0, documentBitmap.width - 1)
                                                    val sampleY = (by + block / 2).coerceIn(0, documentBitmap.height - 1)
                                                    p.color = documentBitmap.getPixel(sampleX, sampleY)
                                                    canvas.drawRect(
                                                        bx.toFloat(),
                                                        by.toFloat(),
                                                        (bx + block).coerceAtMost(cleanedBmp.width).toFloat(),
                                                        (by + block).coerceAtMost(cleanedBmp.height).toFloat(),
                                                        p
                                                    )
                                                }
                                                bx += block
                                            }
                                            by += block
                                        }
                                    } else {
                                        val paint = Paint().apply {
                                            color = if (pt.toolMode == "Blackout Redact") android.graphics.Color.rgb(11, 15, 25) else pt.color.toArgb()
                                            isAntiAlias = true
                                        }
                                        canvas.drawCircle(cx, cy, r, paint)
                                    }
                                }
                            }

                            onCleanedDocumentReady(cleanedBmp)
                            Toast.makeText(context, "Document cleaned & redacted!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853))
                    ) {
                        Icon(Icons.Default.Check, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply & Save")
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color(0xFF0F172A))
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                val density = LocalDensity.current
                val availWPx = with(density) { maxWidth.toPx() }
                val availHPx = with(density) { maxHeight.toPx() }
                val bmpAspect = (documentBitmap.width.toFloat() / documentBitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.1f, 10f)
                val availAspect = availWPx / availHPx.coerceAtLeast(1f)
                val (dispWPx, dispHPx) = if (bmpAspect > availAspect) {
                    availWPx to (availWPx / bmpAspect)
                } else {
                    (availHPx * bmpAspect) to availHPx
                }
                canvasDispWidthPx = dispWPx
                val dispWDp = with(density) { dispWPx.toDp() }
                val dispHDp = with(density) { dispHPx.toDp() }

                Box(
                    modifier = Modifier
                        .size(dispWDp, dispHDp)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    Image(
                        bitmap = documentBitmap.asImageBitmap(),
                        contentDescription = "Document to Erase",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds
                    )

                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(eraseRadius, activeEraserColor, selectedTone, dispWPx, dispHPx) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        currentStroke.clear()
                                        currentStroke.add(
                                            ErasePoint(
                                                offset = Offset((offset.x / dispWPx).coerceIn(0f, 1f), (offset.y / dispHPx).coerceIn(0f, 1f)),
                                                radius = eraseRadius,
                                                color = activeEraserColor,
                                                toolMode = selectedTone
                                            )
                                        )
                                    },
                                    onDragEnd = {
                                        if (currentStroke.isNotEmpty()) {
                                            eraseStrokes.add(currentStroke.toList())
                                            currentStroke.clear()
                                        }
                                    }
                                ) { change, _ ->
                                    change.consume()
                                    currentStroke.add(
                                        ErasePoint(
                                            offset = Offset((change.position.x / dispWPx).coerceIn(0f, 1f), (change.position.y / dispHPx).coerceIn(0f, 1f)),
                                            radius = eraseRadius,
                                            color = activeEraserColor,
                                            toolMode = selectedTone
                                        )
                                    )
                                }
                            }
                    ) {
                        val w = size.width
                        val h = size.height

                        for (stroke in eraseStrokes) {
                            for (pt in stroke) {
                                drawCircle(
                                    color = pt.color,
                                    radius = pt.radius,
                                    center = Offset(pt.offset.x * w, pt.offset.y * h)
                                )
                            }
                        }
                        for (pt in currentStroke) {
                            drawCircle(
                                color = pt.color,
                                radius = pt.radius,
                                center = Offset(pt.offset.x * w, pt.offset.y * h)
                            )
                        }
                    }
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "Swipe to erase marks, apply solid Blackout Redact, or Blur sensitive details:",
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Auto Paper", "Pure White", "Blackout Redact", "Blur Mask").forEach { tone ->
                            val isSel = selectedTone == tone
                            AssistChip(
                                onClick = { selectedTone = tone },
                                label = { Text(tone, fontSize = 11.sp) },
                                colors = AssistChipDefaults.assistChipColors(
                                    containerColor = if (isSel) {
                                        if (tone == "Blackout Redact" || tone == "Blur Mask") Color(0xFF0F172A) else Color(0xFF00C853).copy(alpha = 0.22f)
                                    } else MaterialTheme.colorScheme.surfaceVariant,
                                    labelColor = if (isSel && (tone == "Blackout Redact" || tone == "Blur Mask")) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Fine" to 14f, "Medium" to 28f, "Broad" to 48f).forEach { (label, r) ->
                                val isSel = eraseRadius == r
                                AssistChip(
                                    onClick = { eraseRadius = r },
                                    label = { Text(label, fontSize = 11.sp) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = if (isSel) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = {
                                    if (eraseStrokes.isNotEmpty()) {
                                        eraseStrokes.removeAt(eraseStrokes.size - 1)
                                    }
                                },
                                enabled = eraseStrokes.isNotEmpty()
                            ) {
                                Icon(Icons.Default.Undo, null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Undo", fontSize = 11.sp)
                            }

                            TextButton(
                                onClick = { eraseStrokes.clear() },
                                enabled = eraseStrokes.isNotEmpty()
                            ) {
                                Text("Reset", color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

// =============================================================================
// 1. LIVE CAMERA VIEWFINDER (Hikmahscanner Viewfinder with live edge overlay)
// =============================================================================
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveCameraViewfinderView(
    context: Context,
    scanMode: String,
    onScanModeChanged: (String) -> Unit,
    featureMode: String,
    onFeatureModeChanged: (String) -> Unit,
    idCardStep: Int,
    idCardFrontBitmap: Bitmap?,
    idTemplateType: IdTemplateType = IdTemplateType.CNIC,
    onIdTemplateChanged: (IdTemplateType) -> Unit = {},
    collageCount: Int = 0,
    onBuildCollageNow: () -> Unit = {},
    onClearCollage: () -> Unit = {},
    onResetIdCard: () -> Unit,
    onFinishSingleSideIdCard: () -> Unit,
    batchCount: Int,
    onImageCaptured: (Bitmap, DocCorners?) -> Unit,
    onClose: () -> Unit,
    onSwitchToLibrary: () -> Unit,
    onOpenAllFeatures: () -> Unit,
    onOpenReorderPages: () -> Unit = {},
    onImportPdfForReorder: () -> Unit = {},
    onImportMultiImagesForReorder: () -> Unit = {},
    onImportMixedFilesForReorder: () -> Unit = {},
    onOpenMultiImagePicker: () -> Unit = {}
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    val previewView = remember { PreviewView(context) }

    var flashMode by remember { mutableStateOf("Off") }
    var showGrid by remember { mutableStateOf(false) }
    var isHdEnabled by remember { mutableStateOf(true) }
    var showMoreMenu by remember { mutableStateOf(false) }

    // Live Quadrilateral Corner Coordinates (Normalized 0.0 to 1.0)
    var tlX by remember { mutableFloatStateOf(0.015f) }
    var tlY by remember { mutableFloatStateOf(0.015f) }
    var trX by remember { mutableFloatStateOf(0.985f) }
    var trY by remember { mutableFloatStateOf(0.015f) }
    var brX by remember { mutableFloatStateOf(0.985f) }
    var brY by remember { mutableFloatStateOf(0.985f) }
    var blX by remember { mutableFloatStateOf(0.015f) }
    var blY by remember { mutableFloatStateOf(0.985f) }

    var isUserDragging by remember { mutableStateOf(false) }
    var activeHandle by remember { mutableStateOf<String?>(null) }
    var hasUserManuallyAdjusted by remember { mutableStateOf(false) }
    var isAutoDetectActive by remember { mutableStateOf(true) }

    // Real-time Detection State
    var isDocDetected by remember { mutableStateOf(false) }
    var detectionConfidence by remember { mutableFloatStateOf(0f) }
    var detectionMessage by remember { mutableStateOf("Align document inside frame") }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasCameraPermission = isGranted
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val bmp = loadAndCorrectOrientationFromUri(context, uri)
                if (bmp != null) {
                    onImageCaptured(bmp, null)
                } else {
                    Toast.makeText(context, "Failed to decode image", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Failed to load image from gallery", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Periodic Background Document Edge & Presence Analyzer (runs on camera preview)
    LaunchedEffect(hasCameraPermission, isAutoDetectActive) {
        if (!hasCameraPermission) return@LaunchedEffect
        while (isActive) {
            delay(400)
            if (!isUserDragging && isAutoDetectActive) {
                try {
                    val previewBitmap = previewView.bitmap
                    if (previewBitmap != null) {
                        val result = withContext(Dispatchers.Default) {
                            DocumentEdgeProcessor.detectDocument(previewBitmap)
                        }
                        isDocDetected = result.isDetected
                        detectionConfidence = result.confidence
                        detectionMessage = result.statusMessage

                        // Only auto-snap with smooth Exponential Moving Average (EMA) if confident
                        if (result.isDetected && !hasUserManuallyAdjusted) {
                            val c = result.corners
                            val smooth = 0.55f
                            tlX = tlX * (1f - smooth) + c.topLeft.x * smooth
                            tlY = tlY * (1f - smooth) + c.topLeft.y * smooth
                            trX = trX * (1f - smooth) + c.topRight.x * smooth
                            trY = trY * (1f - smooth) + c.topRight.y * smooth
                            brX = brX * (1f - smooth) + c.bottomRight.x * smooth
                            brY = brY * (1f - smooth) + c.bottomRight.y * smooth
                            blX = blX * (1f - smooth) + c.bottomLeft.x * smooth
                            blY = blY * (1f - smooth) + c.bottomLeft.y * smooth
                        }
                    }
                } catch (e: Exception) {
                    // Suppress transient camera frame grab errors
                }
            }
        }
    }

    LaunchedEffect(hasCameraPermission, flashMode) {
        if (hasCameraPermission) {
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = androidx.camera.core.Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)

                val imageCaptureLocal = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setFlashMode(
                        when (flashMode) {
                            "On" -> ImageCapture.FLASH_MODE_ON
                            "Auto" -> ImageCapture.FLASH_MODE_AUTO
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    )
                    .build()

                val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA
                cameraProvider.unbindAll()
                cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageCaptureLocal
                )
                imageCapture = imageCaptureLocal
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // 1. Clean Top Black Camera Toolbar: X on left, Flash + Auto-Edge + HD + More on right
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close Scanner", tint = Color.White, modifier = Modifier.size(24.dp))
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(onClick = {
                    flashMode = when (flashMode) {
                        "Off" -> "On"
                        "On" -> "Auto"
                        else -> "Off"
                    }
                }) {
                    Icon(
                        imageVector = when (flashMode) {
                            "On" -> Icons.Default.FlashOn
                            "Auto" -> Icons.Default.FlashAuto
                            else -> Icons.Default.FlashOff
                        },
                        contentDescription = "Flash",
                        tint = if (flashMode != "Off") Color(0xFFFFD600) else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                // Auto Edge / Magic Enhance toggle
                IconButton(onClick = {
                    hasUserManuallyAdjusted = false
                    isAutoDetectActive = !isAutoDetectActive
                    if (isAutoDetectActive) {
                        val currentBmp = previewView.bitmap
                        if (currentBmp != null) {
                            val result = DocumentEdgeProcessor.detectDocument(currentBmp)
                            isDocDetected = result.isDetected
                            detectionConfidence = result.confidence
                            if (result.isDetected) {
                                val c = result.corners
                                tlX = c.topLeft.x; tlY = c.topLeft.y
                                trX = c.topRight.x; trY = c.topRight.y
                                brX = c.bottomRight.x; brY = c.bottomRight.y
                                blX = c.bottomLeft.x; blY = c.bottomLeft.y
                            }
                        }
                    }
                    Toast.makeText(
                        context,
                        if (isAutoDetectActive) "Auto Edge Detection On" else "Auto Edge Detection Off",
                        Toast.LENGTH_SHORT
                    ).show()
                }) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Auto Edge Detection",
                        tint = if (isAutoDetectActive) Color(0xFF00CFA3) else Color.White,
                        modifier = Modifier.size(21.dp)
                    )
                }

                // Crisp HD Toggle Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .clickable {
                            isHdEnabled = !isHdEnabled
                            Toast.makeText(context, if (isHdEnabled) "HD Scan Enabled" else "Standard Resolution", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (isHdEnabled) Color.White else Color.Transparent,
                        border = BorderStroke(1.5.dp, Color.White)
                    ) {
                        Text(
                            text = "HD",
                            color = if (isHdEnabled) Color.Black else Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                // Three-dot Overflow Menu (Doc Library, Grid, Full Frame, Reset, Reorder)
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More Options", tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Doc Library") },
                            leadingIcon = { Icon(Icons.Default.Folder, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                onSwitchToLibrary()
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(if (showGrid) "Hide Grid" else "Show Grid") },
                            leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                showGrid = !showGrid
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Full Page Frame") },
                            leadingIcon = { Icon(Icons.Default.CropFree, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                hasUserManuallyAdjusted = true
                                isAutoDetectActive = false
                                tlX = 0.02f; tlY = 0.02f
                                trX = 0.98f; trY = 0.02f
                                brX = 0.98f; brY = 0.98f
                                blX = 0.02f; blY = 0.98f
                            }
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Reset Edge Frame") },
                            leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                            onClick = {
                                showMoreMenu = false
                                hasUserManuallyAdjusted = false
                                isAutoDetectActive = true
                                tlX = 0.04f; tlY = 0.04f
                                trX = 0.96f; trY = 0.04f
                                brX = 0.96f; brY = 0.96f
                                blX = 0.04f; blY = 0.96f
                            }
                        )
                        if (batchCount > 0) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("Reorder Batch ($batchCount)") },
                                leadingIcon = { Icon(Icons.Default.Layers, contentDescription = null) },
                                onClick = {
                                    showMoreMenu = false
                                    onOpenReorderPages()
                                }
                            )
                        }
                    }
                }
            }
        }

        // 2. Large Spacious Camera Viewfinder Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
                .background(Color(0xFF0A0A0A))
        ) {
            if (hasCameraPermission) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Default.CameraAlt, null, tint = Color.White, modifier = Modifier.size(56.dp))
                    Spacer(modifier = Modifier.height(14.dp))
                    Text("Camera Permission Required", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Grant camera access to detect document edges in real time.",
                        color = Color.LightGray,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Button(
                        onClick = { permissionLauncher.launch(android.Manifest.permission.CAMERA) },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00CFA3))
                    ) {
                        Text("Allow Camera", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Clean Teal Document Boundary Overlay (unobtrusive thin lines + invisible corner drag targets)
            BoxWithConstraints(
                modifier = Modifier.fillMaxSize()
            ) {
                val boxW = maxWidth.value
                val boxH = maxHeight.value
                val density = LocalDensity.current
                val boxWPx = with(density) { maxWidth.toPx() }
                val boxHPx = with(density) { maxHeight.toPx() }

                val animSpec = if (isUserDragging) snap() else tween<Float>(durationMillis = 180, easing = FastOutSlowInEasing)
                val curTlX by animateFloatAsState(targetValue = tlX, animationSpec = animSpec, label = "tlX")
                val curTlY by animateFloatAsState(targetValue = tlY, animationSpec = animSpec, label = "tlY")
                val curTrX by animateFloatAsState(targetValue = trX, animationSpec = animSpec, label = "trX")
                val curTrY by animateFloatAsState(targetValue = trY, animationSpec = animSpec, label = "trY")
                val curBrX by animateFloatAsState(targetValue = brX, animationSpec = animSpec, label = "brX")
                val curBrY by animateFloatAsState(targetValue = brY, animationSpec = animSpec, label = "brY")
                val curBlX by animateFloatAsState(targetValue = blX, animationSpec = animSpec, label = "blX")
                val curBlY by animateFloatAsState(targetValue = blY, animationSpec = animSpec, label = "blY")

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    val pTl = Offset(curTlX * w, curTlY * h)
                    val pTr = Offset(curTrX * w, curTrY * h)
                    val pBr = Offset(curBrX * w, curBrY * h)
                    val pBl = Offset(curBlX * w, curBlY * h)

                    val maskPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()

                        moveTo(pTl.x, pTl.y)
                        lineTo(pBl.x, pBl.y)
                        lineTo(pBr.x, pBr.y)
                        lineTo(pTr.x, pTr.y)
                        close()

                        fillType = PathFillType.EvenOdd
                    }
                    drawPath(maskPath, color = Color.Black.copy(alpha = 0.22f))

                    val quadColor = Color(0xFF00CFA3)
                    drawLine(color = quadColor, start = pTl, end = pTr, strokeWidth = 3f, cap = StrokeCap.Round)
                    drawLine(color = quadColor, start = pTr, end = pBr, strokeWidth = 3f, cap = StrokeCap.Round)
                    drawLine(color = quadColor, start = pBr, end = pBl, strokeWidth = 3f, cap = StrokeCap.Round)
                    drawLine(color = quadColor, start = pBl, end = pTl, strokeWidth = 3f, cap = StrokeCap.Round)

                    if (showGrid) {
                        val gridColor = Color.White.copy(alpha = 0.22f)
                        drawLine(color = gridColor, start = Offset(w / 3f, 0f), end = Offset(w / 3f, h), strokeWidth = 1f)
                        drawLine(color = gridColor, start = Offset(2 * w / 3f, 0f), end = Offset(2 * w / 3f, h), strokeWidth = 1f)
                        drawLine(color = gridColor, start = Offset(0f, h / 3f), end = Offset(w, h / 3f), strokeWidth = 1f)
                        drawLine(color = gridColor, start = Offset(0f, 2 * h / 3f), end = Offset(w, 2 * h / 3f), strokeWidth = 1f)
                    }
                }

                // Subtle invisible corner drag hitboxes (visible small ring only while actively dragging)
                Box(
                    modifier = Modifier
                        .offset(x = (tlX * boxW).dp - 22.dp, y = (tlY * boxH).dp - 22.dp)
                        .size(44.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isUserDragging = true; activeHandle = "TL"; hasUserManuallyAdjusted = true },
                                onDragEnd = { isUserDragging = false; activeHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                tlX = (tlX + dragAmount.x / boxWPx).coerceIn(0.01f, trX - 0.05f)
                                tlY = (tlY + dragAmount.y / boxHPx).coerceIn(0.01f, blY - 0.05f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activeHandle == "TL") {
                        Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF00CFA3)).border(2.dp, Color.White, CircleShape))
                    }
                }
                Box(
                    modifier = Modifier
                        .offset(x = (trX * boxW).dp - 22.dp, y = (trY * boxH).dp - 22.dp)
                        .size(44.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isUserDragging = true; activeHandle = "TR"; hasUserManuallyAdjusted = true },
                                onDragEnd = { isUserDragging = false; activeHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                trX = (trX + dragAmount.x / boxWPx).coerceIn(tlX + 0.05f, 0.99f)
                                trY = (trY + dragAmount.y / boxHPx).coerceIn(0.01f, brY - 0.05f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activeHandle == "TR") {
                        Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF00CFA3)).border(2.dp, Color.White, CircleShape))
                    }
                }
                Box(
                    modifier = Modifier
                        .offset(x = (brX * boxW).dp - 22.dp, y = (brY * boxH).dp - 22.dp)
                        .size(44.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isUserDragging = true; activeHandle = "BR"; hasUserManuallyAdjusted = true },
                                onDragEnd = { isUserDragging = false; activeHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                brX = (brX + dragAmount.x / boxWPx).coerceIn(blX + 0.05f, 0.99f)
                                brY = (brY + dragAmount.y / boxHPx).coerceIn(trY + 0.05f, 0.99f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activeHandle == "BR") {
                        Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF00CFA3)).border(2.dp, Color.White, CircleShape))
                    }
                }
                Box(
                    modifier = Modifier
                        .offset(x = (blX * boxW).dp - 22.dp, y = (blY * boxH).dp - 22.dp)
                        .size(44.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { isUserDragging = true; activeHandle = "BL"; hasUserManuallyAdjusted = true },
                                onDragEnd = { isUserDragging = false; activeHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                blX = (blX + dragAmount.x / boxWPx).coerceIn(0.01f, brX - 0.05f)
                                blY = (blY + dragAmount.y / boxHPx).coerceIn(tlY + 0.05f, 0.99f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (activeHandle == "BL") {
                        Box(modifier = Modifier.size(18.dp).clip(CircleShape).background(Color(0xFF00CFA3)).border(2.dp, Color.White, CircleShape))
                    }
                }
            }

            // Compact subtle hint badge + ID Template / A4 Collage controls
            if (featureMode == "ID Cards") {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    IdTemplateType.values().forEach { tmpl ->
                        val isSel = idTemplateType == tmpl
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (isSel) Color(0xFF00CFA3) else Color.Black.copy(alpha = 0.68f),
                            border = BorderStroke(1.dp, if (isSel) Color(0xFF00CFA3) else Color.White.copy(alpha = 0.3f)),
                            modifier = Modifier.clickable { onIdTemplateChanged(tmpl) }
                        ) {
                            Text(
                                text = tmpl.label,
                                color = if (isSel) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            } else if (featureMode == "A4 Collage") {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color(0xFF00CFA3).copy(alpha = 0.65f)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "A4 Collage ($collageCount/4)",
                            color = Color(0xFF00CFA3),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        if (collageCount > 0) {
                            Text(
                                text = "Build A4 Sheet",
                                color = Color.Black,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color(0xFF00CFA3))
                                    .clickable { onBuildCollageNow() }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                            Text(
                                text = "Clear",
                                color = Color(0xFFFCA5A5),
                                fontSize = 10.sp,
                                modifier = Modifier.clickable { onClearCollage() }
                            )
                        }
                    }
                }
            } else if (featureMode != "Scan") {
                val hintLabel = when (featureMode) {
                    "Test Paper" -> "Test Paper • Erase Colored Ink & Pencil"
                    "Whiteboard" -> "Whiteboard • Anti-Glare & Marker Boost"
                    "Receipt" -> "Receipt AI • Extract Vendor, Items & Total"
                    "QR / Barcode" -> "QR / Barcode • Point & Scan Any Code"
                    "Book" -> "Book • Curved Dewarp + 2-Page Split"
                    "Sign" -> "Sign • Scan to Add Signature"
                    "Smart Erase" -> "Smart Erase • Clean, Blackout & Blur"
                    "Extract Text" -> "Extract Text • Multi-Script OCR"
                    "Translate" -> "Translate • Instant AI Translator"
                    "AI Summary" -> "AI Summary • Executive Brief & Q&A"
                    "To Word" -> "To Word • Convert to .docx"
                    "To PPT" -> "To PPT • Convert to .pptx Slides"
                    "To Excel" -> "To Excel • Extract Table to .xlsx"
                    else -> featureMode
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.62f),
                    border = BorderStroke(1.dp, Color(0xFF00CFA3).copy(alpha = 0.55f)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = hintLabel,
                        color = Color(0xFF00CFA3),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            // ID Card Front Captured Mini-Badge (only shown during step 2 of ID Card scan)
            if (featureMode == "ID Cards" && idCardStep == 2 && idCardFrontBitmap != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.8f),
                    border = BorderStroke(1.dp, Color(0xFF00CFA3)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(12.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Front Saved • Scan Back", color = Color(0xFF00CFA3), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        Image(
                            bitmap = idCardFrontBitmap.asImageBitmap(),
                            contentDescription = "Front Side",
                            modifier = Modifier
                                .size(width = 60.dp, height = 38.dp)
                                .clip(RoundedCornerShape(4.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Single-Side",
                                color = Color.Black,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFF00CFA3))
                                    .clickable { onFinishSingleSideIdCard() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            Text(
                                text = "Reset",
                                color = Color.LightGray,
                                fontSize = 9.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color.DarkGray)
                                    .clickable { onResetIdCard() }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Sleek [ Single | Batch ] Pill inside bottom-center of viewfinder
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF1F2429).copy(alpha = 0.78f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp)
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isSingle = scanMode == "Single"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isSingle) Color(0xFF7B7F84) else Color.Transparent)
                            .clickable { onScanModeChanged("Single") }
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Single",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (isSingle) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                    val isBatch = scanMode == "Batch"
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(if (isBatch) Color(0xFF7B7F84) else Color.Transparent)
                            .clickable { onScanModeChanged("Batch") }
                            .padding(horizontal = 16.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (batchCount > 0) "Batch ($batchCount)" else "Batch",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = if (isBatch) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            // Subtle Mint Pointer Notch on bottom seam
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color(0xFF00CFA3))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
                    .size(width = 16.dp, height = 3.dp)
                    .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                    .background(Color(0xFF00CFA3))
            )
        }

        // 3. Clean Bottom Black Control Area (Mode Strip + Shutter Action Row — NO footer menu)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Horizontal Mode Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(
                    "Test Paper",
                    "Whiteboard",
                    "Receipt",
                    "QR / Barcode",
                    "A4 Collage",
                    "Extract Text",
                    "To Word",
                    "To PPT",
                    "To Excel",
                    "Translate",
                    "AI Summary",
                    "Sign",
                    "Scan",
                    "Smart Erase",
                    "ID Cards",
                    "Book"
                ).forEach { mode ->
                    val isSelected = mode == featureMode
                    Text(
                        text = mode,
                        color = if (isSelected) Color(0xFF00CFA3) else Color(0xFFD4D4D8),
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onFeatureModeChanged(mode) }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    )
                }
            }

            if (batchCount > 0) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF00CFA3),
                    modifier = Modifier.clickable { onOpenReorderPages() }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Layers, contentDescription = null, tint = Color.Black, modifier = Modifier.size(15.dp))
                        Text(
                            text = "Review $batchCount Page${if (batchCount > 1) "s" else ""}",
                            color = Color.Black,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.5.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            var showImportPickerSheet by remember { mutableStateOf(false) }

            // Shutter Row: All Features (Left) | Large Shutter Button (Center) | Import Images + Import Files (Right)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Slot: All Features
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenAllFeatures() }
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Apps, contentDescription = "All Features", tint = Color.White, modifier = Modifier.size(24.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text("All Features", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Normal)
                    }
                }

                // Center Slot: Large White Shutter Circle inside Teal Ring
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .border(3.dp, Color(0xFF00CFA3), CircleShape)
                        .padding(5.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF3F4F6))
                        .testTag("camera_shutter_button")
                        .clickable {
                            val activeCorners = if (hasUserManuallyAdjusted) {
                                DocCorners(
                                    topLeft = PointF(tlX, tlY),
                                    topRight = PointF(trX, trY),
                                    bottomRight = PointF(brX, brY),
                                    bottomLeft = PointF(blX, blY)
                                )
                            } else {
                                null
                            }
                            val imgCap = imageCapture
                            if (hasCameraPermission && imgCap != null) {
                                val file = File(context.cacheDir, "scan_raw_${System.currentTimeMillis()}.jpg")
                                val outputOptions = ImageCapture.OutputFileOptions.Builder(file).build()
                                imgCap.takePicture(
                                    outputOptions,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            try {
                                                val bmp = loadAndCorrectOrientationFromFile(file.absolutePath)
                                                if (bmp != null) {
                                                    onImageCaptured(bmp, activeCorners)
                                                } else {
                                                    onImageCaptured(createDocumentPreviewSample("Assignment"), activeCorners)
                                                }
                                            } catch (e: Exception) {
                                                onImageCaptured(createDocumentPreviewSample("Assignment"), activeCorners)
                                            }
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            onImageCaptured(createDocumentPreviewSample("Assignment"), activeCorners)
                                        }
                                    }
                                )
                            } else {
                                onImageCaptured(createDocumentPreviewSample("Assignment"), activeCorners)
                            }
                        }
                )

                // Right Slot: Import Images & Import Files
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.Top
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onOpenMultiImagePicker() }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = "Import Images", tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Import\nImages",
                            color = Color.White,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onImportMixedFilesForReorder() }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.UploadFile, contentDescription = "Import Files", tint = Color.White, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Import\nFiles",
                            color = Color.White,
                            fontSize = 10.sp,
                            lineHeight = 12.sp,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            if (showImportPickerSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showImportPickerSheet = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color(0xFF00C853))
                            Text("Import & Reorder Pages", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportPickerSheet = false
                                    onImportMultiImagesForReorder()
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF00C853).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, null, tint = Color(0xFF00C853))
                                }
                                Column {
                                    Text("Import Multiple Pictures (Gallery)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Select multiple photos or scans to arrange and compile into a document", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportPickerSheet = false
                                    onImportPdfForReorder()
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF0284C7).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PictureAsPdf, null, tint = Color(0xFF0284C7))
                                }
                                Column {
                                    Text("Import PDF Files (Single or Multiple)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Select one or multiple PDF documents — extracts all pages automatically", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportPickerSheet = false
                                    onImportMixedFilesForReorder()
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF7C3AED).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.FolderOpen, null, tint = Color(0xFFA78BFA))
                                }
                                Column {
                                    Text("Import Any Files (PDFs & Pictures Combined)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Select any mixture of PDF documents and photos from device storage", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showImportPickerSheet = false
                                    galleryLauncher.launch("image/*")
                                },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF9800).copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Image, null, tint = Color(0xFFFF9800))
                                }
                                Column {
                                    Text("Import Single Photo (Manual Crop & Edit)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                    Text("Single picture scan with interactive 4-corner perspective adjustment", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }
            }
        }
    }
}

// =============================================================================
// 2. INTERACTIVE 4-CORNER & 4-EDGE CROP ADJUSTER VIEW
// =============================================================================
@Composable
fun CornerCropAdjusterView(
    bitmap: Bitmap,
    initialCorners: DocCorners,
    onCornersConfirmed: (DocCorners) -> Unit,
    onCancel: () -> Unit
) {
    var tlX by remember { mutableFloatStateOf(initialCorners.topLeft.x) }
    var tlY by remember { mutableFloatStateOf(initialCorners.topLeft.y) }
    var trX by remember { mutableFloatStateOf(initialCorners.topRight.x) }
    var trY by remember { mutableFloatStateOf(initialCorners.topRight.y) }
    var brX by remember { mutableFloatStateOf(initialCorners.bottomRight.x) }
    var brY by remember { mutableFloatStateOf(initialCorners.bottomRight.y) }
    var blX by remember { mutableFloatStateOf(initialCorners.bottomLeft.x) }
    var blY by remember { mutableFloatStateOf(initialCorners.bottomLeft.y) }

    var activeAdjustHandle by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text("Adjust Document Edges", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            IconButton(onClick = {
                onCornersConfirmed(
                    DocCorners(
                        topLeft = PointF(tlX, tlY),
                        topRight = PointF(trX, trY),
                        bottomRight = PointF(brX, brY),
                        bottomLeft = PointF(blX, blY)
                    )
                )
            }) {
                Icon(Icons.Default.Check, contentDescription = "Done", tint = Color(0xFF00FFA3))
            }
        }

        Surface(
            color = Color(0xFF1E293B),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "💡 Drag any corner pin or edge handle to fit document borders. Perspective warp will rectify paper flat.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            val availableW = maxWidth
            val availableH = maxHeight
            val density = LocalDensity.current
            val availableWPx = with(density) { availableW.toPx() }
            val availableHPx = with(density) { availableH.toPx() }

            val bmpAspect = (bitmap.width.toFloat() / bitmap.height.toFloat().coerceAtLeast(1f)).coerceIn(0.1f, 10f)
            val availAspect = availableWPx / availableHPx.coerceAtLeast(1f)

            val (dispWPx, dispHPx) = if (bmpAspect > availAspect) {
                availableWPx to (availableWPx / bmpAspect)
            } else {
                (availableHPx * bmpAspect) to availableHPx
            }

            val dispWDp = with(density) { dispWPx.toDp() }
            val dispHDp = with(density) { dispHPx.toDp() }

            // Document Photo with 1:1 Pixel-Matched Quad Overlay
            Box(
                modifier = Modifier
                    .size(dispWDp, dispHDp)
            ) {
                // 1. Scaled Photo Image (safely clipped to image size)
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Document photo",
                    modifier = Modifier
                        .fillMaxSize()
                        .clipToBounds(),
                    contentScale = ContentScale.FillBounds
                )

                // 2. Crop Overlay & Border Lines
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height

                    val pTl = Offset(tlX * w, tlY * h)
                    val pTr = Offset(trX * w, trY * h)
                    val pBr = Offset(brX * w, brY * h)
                    val pBl = Offset(blX * w, blY * h)

                    // Scrim dark mask outside crop quadrilateral
                    val path = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(w, 0f)
                        lineTo(w, h)
                        lineTo(0f, h)
                        close()

                        moveTo(pTl.x, pTl.y)
                        lineTo(pBl.x, pBl.y)
                        lineTo(pBr.x, pBr.y)
                        lineTo(pTr.x, pTr.y)
                        close()

                        fillType = PathFillType.EvenOdd
                    }
                    drawPath(path, color = Color.Black.copy(alpha = 0.42f))

                    // Alignment Rule-of-Thirds Grid Lines
                    val gridColor = Color(0xFF00FFA3).copy(alpha = 0.22f)
                    for (step in 1..2) {
                        val frac = step / 3f
                        val leftInterp = Offset(
                            pTl.x + (pBl.x - pTl.x) * frac,
                            pTl.y + (pBl.y - pTl.y) * frac
                        )
                        val rightInterp = Offset(
                            pTr.x + (pBr.x - pTr.x) * frac,
                            pTr.y + (pBr.y - pTr.y) * frac
                        )
                        drawLine(color = gridColor, start = leftInterp, end = rightInterp, strokeWidth = 1f)

                        val topInterp = Offset(
                            pTl.x + (pTr.x - pTl.x) * frac,
                            pTl.y + (pTr.y - pTl.y) * frac
                        )
                        val botInterp = Offset(
                            pBl.x + (pBr.x - pBl.x) * frac,
                            pBl.y + (pBr.y - pBl.y) * frac
                        )
                        drawLine(color = gridColor, start = topInterp, end = botInterp, strokeWidth = 1f)
                    }

                    // Bold Outer Crop Borders
                    val stroke = 3.5f
                    val quadColor = Color(0xFF00FFA3)
                    drawLine(color = quadColor, start = pTl, end = pTr, strokeWidth = stroke)
                    drawLine(color = quadColor, start = pTr, end = pBr, strokeWidth = stroke)
                    drawLine(color = quadColor, start = pBr, end = pBl, strokeWidth = stroke)
                    drawLine(color = quadColor, start = pBl, end = pTl, strokeWidth = stroke)
                }

                // ==========================================
                // CENTER MOVE HANDLE (Translate Entire Frame)
                // ==========================================
                val cCenterX = (tlX + trX + brX + blX) / 4f
                val cCenterY = (tlY + trY + brY + blY) / 4f
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (cCenterX * dispWPx).toDp() } - 22.dp,
                            y = with(density) { (cCenterY * dispHPx).toDp() } - 22.dp
                        )
                        .size(44.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "CENTER" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                val minX = minOf(tlX, trX, brX, blX)
                                val maxX = maxOf(tlX, trX, brX, blX)
                                val minY = minOf(tlY, trY, brY, blY)
                                val maxY = maxOf(tlY, trY, brY, blY)

                                val clampedDx = dx.coerceIn(-minX, 1f - maxX)
                                val clampedDy = dy.coerceIn(-minY, 1f - maxY)

                                tlX = (tlX + clampedDx).coerceIn(0f, 1f)
                                trX = (trX + clampedDx).coerceIn(0f, 1f)
                                brX = (brX + clampedDx).coerceIn(0f, 1f)
                                blX = (blX + clampedDx).coerceIn(0f, 1f)

                                tlY = (tlY + clampedDy).coerceIn(0f, 1f)
                                trY = (trY + clampedDy).coerceIn(0f, 1f)
                                brY = (brY + clampedDy).coerceIn(0f, 1f)
                                blY = (blY + clampedDy).coerceIn(0f, 1f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF0F172A).copy(alpha = 0.82f),
                        border = BorderStroke(2.dp, Color(0xFF00FFA3)),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            Icons.Default.OpenWith,
                            contentDescription = "Move Whole Crop Frame",
                            tint = Color.White,
                            modifier = Modifier.padding(6.dp)
                        )
                    }
                }

                // ==========================================
                // 4 FULLY DRAGGABLE EDGE HANDLES
                // ==========================================

                // Top Edge Handle (drag up or down across full height)
                val cMidTopX = (tlX + trX) / 2f
                val cMidTopY = (tlY + trY) / 2f
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (cMidTopX * dispWPx).toDp() } - 42.dp,
                            y = with(density) { (cMidTopY * dispHPx).toDp() } - 24.dp
                        )
                        .size(width = 84.dp, height = 48.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "EDGE_TOP" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dy = dragAmount.y / dispHPx
                                val dx = dragAmount.x / dispWPx
                                val maxAllowedY = minOf(blY, brY) - 0.005f
                                tlY = (tlY + dy).coerceIn(0f, maxAllowedY)
                                trY = (trY + dy).coerceIn(0f, maxAllowedY)
                                if (dx != 0f) {
                                    val minTopX = minOf(tlX, trX)
                                    val maxTopX = maxOf(tlX, trX)
                                    val clampedDx = dx.coerceIn(-minTopX, 1f - maxTopX)
                                    tlX = (tlX + clampedDx).coerceIn(0f, 1f)
                                    trX = (trX + clampedDx).coerceIn(0f, 1f)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A),
                        border = BorderStroke(1.5.dp, if (activeAdjustHandle == "EDGE_TOP") Color(0xFF00FFA3) else Color(0xFF00B4D8)),
                        modifier = Modifier.size(width = 54.dp, height = 24.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("▲", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF00FFA3)))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("▼", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Bottom Edge Handle (drag up or down across full height)
                val cMidBotX = (blX + brX) / 2f
                val cMidBotY = (blY + brY) / 2f
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (cMidBotX * dispWPx).toDp() } - 42.dp,
                            y = with(density) { (cMidBotY * dispHPx).toDp() } - 24.dp
                        )
                        .size(width = 84.dp, height = 48.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "EDGE_BOTTOM" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dy = dragAmount.y / dispHPx
                                val dx = dragAmount.x / dispWPx
                                val minAllowedY = maxOf(tlY, trY) + 0.005f
                                blY = (blY + dy).coerceIn(minAllowedY, 1f)
                                brY = (brY + dy).coerceIn(minAllowedY, 1f)
                                if (dx != 0f) {
                                    val minBotX = minOf(blX, brX)
                                    val maxBotX = maxOf(blX, brX)
                                    val clampedDx = dx.coerceIn(-minBotX, 1f - maxBotX)
                                    blX = (blX + clampedDx).coerceIn(0f, 1f)
                                    brX = (brX + clampedDx).coerceIn(0f, 1f)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A),
                        border = BorderStroke(1.5.dp, if (activeAdjustHandle == "EDGE_BOTTOM") Color(0xFF00FFA3) else Color(0xFF00B4D8)),
                        modifier = Modifier.size(width = 54.dp, height = 24.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("▲", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(5.dp))
                            Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF00FFA3)))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text("▼", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Left Edge Handle (drag left or right across full width)
                val cMidLeftX = (tlX + blX) / 2f
                val cMidLeftY = (tlY + blY) / 2f
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (cMidLeftX * dispWPx).toDp() } - 24.dp,
                            y = with(density) { (cMidLeftY * dispHPx).toDp() } - 42.dp
                        )
                        .size(width = 48.dp, height = 84.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "EDGE_LEFT" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                val maxAllowedX = minOf(trX, brX) - 0.005f
                                tlX = (tlX + dx).coerceIn(0f, maxAllowedX)
                                blX = (blX + dx).coerceIn(0f, maxAllowedX)
                                if (dy != 0f) {
                                    val minLeftY = minOf(tlY, blY)
                                    val maxLeftY = maxOf(tlY, blY)
                                    val clampedDy = dy.coerceIn(-minLeftY, 1f - maxLeftY)
                                    tlY = (tlY + clampedDy).coerceIn(0f, 1f)
                                    blY = (blY + clampedDy).coerceIn(0f, 1f)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A),
                        border = BorderStroke(1.5.dp, if (activeAdjustHandle == "EDGE_LEFT") Color(0xFF00FFA3) else Color(0xFF00B4D8)),
                        modifier = Modifier.size(width = 24.dp, height = 54.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("◀", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(5.dp))
                            Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF00FFA3)))
                            Spacer(modifier = Modifier.height(5.dp))
                            Text("▶", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Right Edge Handle (drag left or right across full width)
                val cMidRightX = (trX + brX) / 2f
                val cMidRightY = (trY + brY) / 2f
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (cMidRightX * dispWPx).toDp() } - 24.dp,
                            y = with(density) { (cMidRightY * dispHPx).toDp() } - 42.dp
                        )
                        .size(width = 48.dp, height = 84.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "EDGE_RIGHT" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                val minAllowedX = maxOf(tlX, blX) + 0.005f
                                trX = (trX + dx).coerceIn(minAllowedX, 1f)
                                brX = (brX + dx).coerceIn(minAllowedX, 1f)
                                if (dy != 0f) {
                                    val minRightY = minOf(trY, brY)
                                    val maxRightY = maxOf(trY, brY)
                                    val clampedDy = dy.coerceIn(-minRightY, 1f - maxRightY)
                                    trY = (trY + clampedDy).coerceIn(0f, 1f)
                                    brY = (brY + clampedDy).coerceIn(0f, 1f)
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0F172A),
                        border = BorderStroke(1.5.dp, if (activeAdjustHandle == "EDGE_RIGHT") Color(0xFF00FFA3) else Color(0xFF00B4D8)),
                        modifier = Modifier.size(width = 24.dp, height = 54.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("◀", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(5.dp))
                            Box(modifier = Modifier.size(4.dp).clip(CircleShape).background(Color(0xFF00FFA3)))
                            Spacer(modifier = Modifier.height(5.dp))
                            Text("▶", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // ==========================================
                // 4 CORNER PINS (High-Precision Dragging)
                // ==========================================

                // Top-Left Pin
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (tlX * dispWPx).toDp() } - 32.dp,
                            y = with(density) { (tlY * dispHPx).toDp() } - 32.dp
                        )
                        .size(64.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "TL" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                tlX = (tlX + dx).coerceIn(0f, trX - 0.002f)
                                tlY = (tlY + dy).coerceIn(0f, blY - 0.002f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (activeAdjustHandle == "TL") 48.dp else 38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3).copy(alpha = if (activeAdjustHandle == "TL") 0.40f else 0.22f))
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3))
                            .border(2.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
                    }
                }

                // Top-Right Pin
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (trX * dispWPx).toDp() } - 32.dp,
                            y = with(density) { (trY * dispHPx).toDp() } - 32.dp
                        )
                        .size(64.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "TR" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                trX = (trX + dx).coerceIn(tlX + 0.002f, 1f)
                                trY = (trY + dy).coerceIn(0f, brY - 0.002f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (activeAdjustHandle == "TR") 48.dp else 38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3).copy(alpha = if (activeAdjustHandle == "TR") 0.40f else 0.22f))
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3))
                            .border(2.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
                    }
                }

                // Bottom-Right Pin
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (brX * dispWPx).toDp() } - 32.dp,
                            y = with(density) { (brY * dispHPx).toDp() } - 32.dp
                        )
                        .size(64.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "BR" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                brX = (brX + dx).coerceIn(blX + 0.002f, 1f)
                                brY = (brY + dy).coerceIn(trY + 0.002f, 1f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (activeAdjustHandle == "BR") 48.dp else 38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3).copy(alpha = if (activeAdjustHandle == "BR") 0.40f else 0.22f))
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3))
                            .border(2.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
                    }
                }

                // Bottom-Left Pin
                Box(
                    modifier = Modifier
                        .offset(
                            x = with(density) { (blX * dispWPx).toDp() } - 32.dp,
                            y = with(density) { (blY * dispHPx).toDp() } - 32.dp
                        )
                        .size(64.dp)
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { activeAdjustHandle = "BL" },
                                onDragEnd = { activeAdjustHandle = null },
                                onDragCancel = { activeAdjustHandle = null }
                            ) { change, dragAmount ->
                                change.consume()
                                val dx = dragAmount.x / dispWPx
                                val dy = dragAmount.y / dispHPx
                                blX = (blX + dx).coerceIn(0f, brX - 0.002f)
                                blY = (blY + dy).coerceIn(tlY + 0.002f, 1f)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (activeAdjustHandle == "BL") 48.dp else 38.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3).copy(alpha = if (activeAdjustHandle == "BL") 0.40f else 0.22f))
                    )
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF00FFA3))
                            .border(2.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(Color.Black))
                    }
                }
            }

            // ==========================================
            // FLOATING MAGNIFIER LOUPE (Real-Time Zoom)
            // ==========================================
            val activeNormPoint = when (activeAdjustHandle) {
                "TL" -> PointF(tlX, tlY)
                "TR" -> PointF(trX, trY)
                "BR" -> PointF(brX, brY)
                "BL" -> PointF(blX, blY)
                "EDGE_TOP" -> PointF((tlX + trX) / 2f, (tlY + trY) / 2f)
                "EDGE_BOTTOM" -> PointF((blX + brX) / 2f, (blY + brY) / 2f)
                "EDGE_LEFT" -> PointF((tlX + blX) / 2f, (tlY + blY) / 2f)
                "EDGE_RIGHT" -> PointF((trX + brX) / 2f, (trY + brY) / 2f)
                else -> null
            }

            if (activeNormPoint != null) {
                val isTopHalf = activeNormPoint.y < 0.48f
                val loupeAlign = if (isTopHalf) Alignment.BottomCenter else Alignment.TopCenter

                Box(
                    modifier = Modifier
                        .align(loupeAlign)
                        .padding(12.dp)
                        .size(116.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(3.dp, Color(0xFF00FFA3), CircleShape)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val lw = size.width
                        val lh = size.height
                        val normX = activeNormPoint.x.coerceIn(0f, 1f)
                        val normY = activeNormPoint.y.coerceIn(0f, 1f)

                        val sampleFraction = 0.18f
                        val srcW = (bitmap.width * sampleFraction).toInt().coerceIn(20, bitmap.width)
                        val srcH = (bitmap.height * sampleFraction).toInt().coerceIn(20, bitmap.height)
                        val srcX = (normX * bitmap.width - srcW / 2).toInt().coerceIn(0, (bitmap.width - srcW).coerceAtLeast(0))
                        val srcY = (normY * bitmap.height - srcH / 2).toInt().coerceIn(0, (bitmap.height - srcH).coerceAtLeast(0))

                        drawImage(
                            image = bitmap.asImageBitmap(),
                            srcOffset = IntOffset(srcX, srcY),
                            srcSize = IntSize(srcW, srcH),
                            dstSize = IntSize(lw.toInt(), lh.toInt())
                        )

                        // Center Crosshair
                        val cx = lw / 2f
                        val cy = lh / 2f
                        drawLine(Color(0xFF00FFA3), Offset(cx - 20f, cy), Offset(cx + 20f, cy), strokeWidth = 2.5f)
                        drawLine(Color(0xFF00FFA3), Offset(cx, cy - 20f), Offset(cx, cy + 20f), strokeWidth = 2.5f)
                        drawCircle(Color(0xFF00FFA3), radius = 4f)
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color.Black.copy(alpha = 0.82f))
                            .padding(vertical = 3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when (activeAdjustHandle) {
                                "TL" -> "Top-Left Pin"
                                "TR" -> "Top-Right Pin"
                                "BR" -> "Bottom-Right Pin"
                                "BL" -> "Bottom-Left Pin"
                                "EDGE_TOP" -> "Top Edge"
                                "EDGE_BOTTOM" -> "Bottom Edge"
                                "EDGE_LEFT" -> "Left Edge"
                                "EDGE_RIGHT" -> "Right Edge"
                                else -> "Adjusting"
                            },
                            color = Color(0xFF00FFA3),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // ==========================================
        // BOTTOM TOOLBAR & PRESETS
        // ==========================================
        Surface(
            color = Color(0xFF0B1120),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                // Quick preset buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = {
                            val auto = DocumentEdgeProcessor.detectDocument(bitmap)
                            tlX = auto.corners.topLeft.x
                            tlY = auto.corners.topLeft.y
                            trX = auto.corners.topRight.x
                            trY = auto.corners.topRight.y
                            brX = auto.corners.bottomRight.x
                            brY = auto.corners.bottomRight.y
                            blX = auto.corners.bottomLeft.x
                            blY = auto.corners.bottomLeft.y
                        },
                        label = { Text("🪄 Auto Edge", color = Color.White, fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E293B))
                    )

                    AssistChip(
                        onClick = {
                            // Center receipt / business card preset
                            tlX = 0.18f; tlY = 0.16f
                            trX = 0.82f; trY = 0.16f
                            brX = 0.82f; brY = 0.84f
                            blX = 0.18f; blY = 0.84f
                        },
                        label = { Text("🧾 Center / Receipt", color = Color.White, fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E293B))
                    )

                    AssistChip(
                        onClick = {
                            tlX = 0.0f; tlY = 0.0f
                            trX = 1.0f; trY = 0.0f
                            brX = 1.0f; brY = 1.0f
                            blX = 0.0f; blY = 1.0f
                        },
                        label = { Text("🔲 Full Page", color = Color.White, fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E293B))
                    )

                    AssistChip(
                        onClick = {
                            // Expand crop outward by 4%
                            tlX = (tlX - 0.04f).coerceAtLeast(0f)
                            tlY = (tlY - 0.04f).coerceAtLeast(0f)
                            trX = (trX + 0.04f).coerceAtMost(1f)
                            trY = (trY - 0.04f).coerceAtLeast(0f)
                            brX = (brX + 0.04f).coerceAtMost(1f)
                            brY = (brY + 0.04f).coerceAtMost(1f)
                            blX = (blX - 0.04f).coerceAtLeast(0f)
                            blY = (blY + 0.04f).coerceAtMost(1f)
                        },
                        label = { Text("↔ Expand (+4%)", color = Color(0xFF00FFA3), fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E293B))
                    )

                    AssistChip(
                        onClick = {
                            // Pull crop inward by 4%
                            val maxInsetX = (trX - tlX) * 0.2f
                            val maxInsetY = (blY - tlY) * 0.2f
                            val stepX = 0.04f.coerceAtMost(maxInsetX)
                            val stepY = 0.04f.coerceAtMost(maxInsetY)
                            tlX = (tlX + stepX).coerceIn(0f, 0.45f)
                            tlY = (tlY + stepY).coerceIn(0f, 0.45f)
                            trX = (trX - stepX).coerceIn(0.55f, 1f)
                            trY = (trY + stepY).coerceIn(0f, 0.45f)
                            brX = (brX - stepX).coerceIn(0.55f, 1f)
                            brY = (brY - stepY).coerceIn(0.55f, 1f)
                            blX = (blX + stepX).coerceIn(0f, 0.45f)
                            blY = (blY - stepY).coerceIn(0.55f, 1f)
                        },
                        label = { Text("🔍 Inward (-4%)", color = Color(0xFF38BDF8), fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E293B))
                    )

                    AssistChip(
                        onClick = {
                            tlX = initialCorners.topLeft.x
                            tlY = initialCorners.topLeft.y
                            trX = initialCorners.topRight.x
                            trY = initialCorners.topRight.y
                            brX = initialCorners.bottomRight.x
                            brY = initialCorners.bottomRight.y
                            blX = initialCorners.bottomLeft.x
                            blY = initialCorners.bottomLeft.y
                        },
                        label = { Text("↺ Reset", color = Color.LightGray, fontSize = 11.sp) },
                        colors = AssistChipDefaults.assistChipColors(containerColor = Color(0xFF1E293B))
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Touch edges, pins, or center to fit paper",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp
                    )

                    Button(
                        onClick = {
                            onCornersConfirmed(
                                DocCorners(
                                    topLeft = PointF(tlX, tlY),
                                    topRight = PointF(trX, trY),
                                    bottomRight = PointF(brX, brY),
                                    bottomLeft = PointF(blX, blY)
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00FFA3)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Next ➔", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

// =============================================================================
// 3. HIKMAHSCANNER FILTER STUDIO VIEW
// =============================================================================
@Composable
fun HikmahscannerFilterStudioView(
    documentTitle: String,
    onEditTitle: () -> Unit,
    currentBitmap: Bitmap,
    originalBitmap: Bitmap,
    isComparing: Boolean,
    isApplyingFilter: Boolean = false,
    onToggleCompare: () -> Unit,
    activeFilter: ScanFilter,
    onSelectFilter: (ScanFilter) -> Unit,
    onRetake: () -> Unit,
    onRotateLeft: () -> Unit,
    onRotateRight: () -> Unit,
    onReCrop: () -> Unit,
    onExtractOcr: () -> Unit,
    onTranslateDocument: () -> Unit = {},
    onSummarizeDocument: () -> Unit = {},
    onSignDocument: () -> Unit = {},
    onSmartErase: () -> Unit = {},
    onExportWord: () -> Unit = {},
    onExportPpt: () -> Unit = {},
    onExportExcel: () -> Unit = {},
    watermarkConfig: ScannerWatermarkConfig = ScannerWatermarkConfig(),
    pdfQualityMode: PdfQualityMode = PdfQualityMode.HD,
    pdfPassword: String = "",
    onOpenWatermark: () -> Unit = {},
    onOpenPdfOptions: () -> Unit = {},
    onParseReceipt: () -> Unit = {},
    onDecodeQr: () -> Unit = {},
    onSaveCheckmark: () -> Unit,
    batchCount: Int = 0,
    onReorderBatch: () -> Unit = {}
) {
    val previewBitmap = remember(currentBitmap, isComparing, watermarkConfig, batchCount) {
        if (!isComparing && (watermarkConfig.enabled || watermarkConfig.showPageNumbers)) {
            applyWatermarkAndPageNumber(currentBitmap, watermarkConfig, 0, batchCount + 1)
        } else {
            currentBitmap
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF1F5F9))
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(onClick = onReCrop) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onEditTitle() }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = documentTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(14.dp), tint = Color.Gray)
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = onRetake) {
                        Text("Add Page", fontWeight = FontWeight.Bold, color = Color(0xFF00B4D8), fontSize = 13.sp)
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF00C853),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onReorderBatch() }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text(
                                text = "Reorder (${batchCount + 1})",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(4.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp)
            ) {
                Image(
                    bitmap = previewBitmap.asImageBitmap(),
                    contentDescription = "Scanned document page",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            }

            if (isApplyingFilter) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.75f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color(0xFF00FFA3),
                            strokeWidth = 2.dp
                        )
                        Text(
                            text = "Applying Filter...",
                            color = Color.White,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            if (isComparing) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color.Black.copy(alpha = 0.7f),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 12.dp)
                ) {
                    Text(
                        text = "Viewing Original Photo",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFE2E8F0)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text("◀ 1/1 ▶", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color.DarkGray)
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isComparing) Color(0xFF00B4D8) else Color(0xFFE2E8F0),
                modifier = Modifier.clickable { onToggleCompare() }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = "Compare",
                        modifier = Modifier.size(13.dp),
                        tint = if (isComparing) Color.White else Color.DarkGray
                    )
                    Text(
                        text = "Compare",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isComparing) Color.White else Color.DarkGray
                    )
                }
            }
        }

        // Hikmahscanner Filter Carousel
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 4.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(vertical = 8.dp)) {
                // Active filter description banner
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FILTER: ",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00838F)
                    )
                    Text(
                        text = "${activeFilter.displayName} — ${activeFilter.description}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(ScanFilter.values()) { filter ->
                        val isSelected = activeFilter == filter
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelectFilter(filter) }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        when (filter) {
                                            ScanFilter.ENHANCE -> Color(0xFFE0F7FA)
                                            ScanFilter.MAGIC_PRO -> Color(0xFFE8F5E9)
                                            ScanFilter.TEST_PAPER -> Color(0xFFE1F5FE)
                                            ScanFilter.WHITEBOARD -> Color(0xFFF0FDF4)
                                            ScanFilter.DE_MOIRE -> Color(0xFFEDE9FE)
                                            ScanFilter.NO_SHADOW -> Color(0xFFFFF3E0)
                                            ScanFilter.NO_WATERMARK -> Color(0xFFF3E5F5)
                                            ScanFilter.BW -> Color(0xFFECEFF1)
                                            ScanFilter.BW_SOFT -> Color(0xFFE0F2F1)
                                            ScanFilter.COLOR_HD -> Color(0xFFFCE4EC)
                                            ScanFilter.BLUEPRINT -> Color(0xFFEDE7F6)
                                            ScanFilter.EYE_CARE -> Color(0xFFFFF8E1)
                                            ScanFilter.GRAYSCALE -> Color(0xFFE0E0E0)
                                            ScanFilter.ORIGINAL -> Color(0xFFFFFDE7)
                                            ScanFilter.LIGHTEN -> Color(0xFFFFF9C4)
                                            ScanFilter.ECO_PRINT -> Color(0xFFEFEBE9)
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 0.5.dp,
                                        color = if (isSelected) Color(0xFF00B4D8) else Color.LightGray,
                                        shape = RoundedCornerShape(8.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                when (filter) {
                                    ScanFilter.ENHANCE -> {
                                        Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF00838F), modifier = Modifier.size(22.dp))
                                    }
                                    ScanFilter.MAGIC_PRO -> {
                                        Text("AI+", fontWeight = FontWeight.Bold, color = Color(0xFF2E7D32), fontSize = 13.sp)
                                    }
                                    ScanFilter.TEST_PAPER -> {
                                        Text("📝", fontSize = 16.sp)
                                    }
                                    ScanFilter.WHITEBOARD -> {
                                        Text("📋", fontSize = 16.sp)
                                    }
                                    ScanFilter.DE_MOIRE -> {
                                        Text("🖥", fontSize = 16.sp)
                                    }
                                    ScanFilter.NO_SHADOW -> {
                                        Text("☀", fontSize = 18.sp, color = Color(0xFFE65100))
                                    }
                                    ScanFilter.NO_WATERMARK -> {
                                        Text("✨", fontSize = 16.sp)
                                    }
                                    ScanFilter.BW -> {
                                        Box(modifier = Modifier.size(16.dp).background(Color.Black, CircleShape))
                                    }
                                    ScanFilter.BW_SOFT -> {
                                        Text("✒", fontSize = 16.sp, color = Color(0xFF00695C))
                                    }
                                    ScanFilter.COLOR_HD -> {
                                        Text("🎨", fontSize = 16.sp)
                                    }
                                    ScanFilter.BLUEPRINT -> {
                                        Text("📐", fontSize = 16.sp)
                                    }
                                    ScanFilter.EYE_CARE -> {
                                        Text("📖", fontSize = 16.sp)
                                    }
                                    ScanFilter.GRAYSCALE -> {
                                        Box(modifier = Modifier.size(16.dp).background(Color.Gray, CircleShape))
                                    }
                                    ScanFilter.ORIGINAL -> {
                                        Icon(Icons.Default.Image, null, tint = Color(0xFFF57F17), modifier = Modifier.size(20.dp))
                                    }
                                    ScanFilter.LIGHTEN -> {
                                        Text("💡", fontSize = 16.sp)
                                    }
                                    ScanFilter.ECO_PRINT -> {
                                        Text("🖨", fontSize = 16.sp)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Text(
                                text = filter.displayName,
                                fontSize = 10.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) Color(0xFF00838F) else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Bottom Action Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onRetake() }
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Retake", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text("Retake", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onRotateLeft() }
                ) {
                    Icon(Icons.Default.RotateLeft, contentDescription = "Left", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text("Left", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onReCrop() }
                ) {
                    Icon(Icons.Default.Crop, contentDescription = "Crop", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text("Crop", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSignDocument() }
                ) {
                    Icon(Icons.Default.Draw, contentDescription = "Sign", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                    Text("Sign", fontSize = 9.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSmartErase() }
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Erase", tint = Color(0xFFE65100), modifier = Modifier.size(22.dp))
                    Text("Erase", fontSize = 9.sp, color = Color(0xFFE65100), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onExportWord() }
                ) {
                    Icon(Icons.Default.Description, contentDescription = "To Word", tint = Color(0xFF1565C0), modifier = Modifier.size(22.dp))
                    Text("To Word", fontSize = 9.sp, color = Color(0xFF1565C0), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onExportPpt() }
                ) {
                    Icon(Icons.Default.Slideshow, contentDescription = "To PPT", tint = Color(0xFFD84315), modifier = Modifier.size(22.dp))
                    Text("To PPT", fontSize = 9.sp, color = Color(0xFFD84315), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onExportExcel() }
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = "To Excel", tint = Color(0xFF2E7D32), modifier = Modifier.size(22.dp))
                    Text("To Excel", fontSize = 9.sp, color = Color(0xFF2E7D32), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onExtractOcr() }
                ) {
                    Icon(Icons.Default.TextFields, contentDescription = "OCR", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text("OCR", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onTranslateDocument() }
                ) {
                    Icon(Icons.Default.Translate, contentDescription = "Translate", tint = Color(0xFF00838F), modifier = Modifier.size(22.dp))
                    Text("Translate", fontSize = 9.sp, color = Color(0xFF00838F), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSummarizeDocument() }
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "Summary", tint = Color(0xFF00C853), modifier = Modifier.size(22.dp))
                    Text("Summary", fontSize = 9.sp, color = Color(0xFF00C853), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onOpenWatermark() }
                ) {
                    Icon(Icons.Default.VerifiedUser, contentDescription = "Watermark", tint = if (watermarkConfig.enabled) Color(0xFFDC2626) else Color(0xFF00838F), modifier = Modifier.size(22.dp))
                    Text("Watermark", fontSize = 9.sp, color = if (watermarkConfig.enabled) Color(0xFFDC2626) else Color(0xFF00838F), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onOpenPdfOptions() }
                ) {
                    Icon(Icons.Default.Lock, contentDescription = "PDF Lock", tint = if (pdfPassword.isNotBlank()) Color(0xFF1D4ED8) else MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
                    Text(if (pdfPassword.isNotBlank()) "Locked" else pdfQualityMode.label.substringBefore(" "), fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onParseReceipt() }
                ) {
                    Icon(Icons.Default.ReceiptLong, contentDescription = "Receipt AI", tint = Color(0xFF059669), modifier = Modifier.size(22.dp))
                    Text("Receipt", fontSize = 9.sp, color = Color(0xFF059669), fontWeight = FontWeight.SemiBold)
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onDecodeQr() }
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = "QR Decode", tint = Color(0xFF00838F), modifier = Modifier.size(22.dp))
                    Text("QR Scan", fontSize = 9.sp, color = Color(0xFF00838F), fontWeight = FontWeight.SemiBold)
                }

                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF00C853))
                        .testTag("save_and_done_button")
                        .clickable { onSaveCheckmark() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Check, contentDescription = "Save and Done", tint = Color.White, modifier = Modifier.size(28.dp))
                }
            }
        }
    }
}

// =============================================================================
// 4. DOCUMENT LIBRARY TAB VIEW
// =============================================================================
@Composable
fun ScannerLibraryView(
    context: Context,
    savedDocsList: MutableList<ScannedDocument>,
    onReorderDoc: (ScannedDocument) -> Unit = {},
    onOpenPdfToolbox: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var viewingDoc by remember { mutableStateOf<ScannedDocument?>(null) }

    val filteredList = savedDocsList.filter { doc ->
        val matchesQuery = searchQuery.isBlank() || doc.name.contains(searchQuery, ignoreCase = true) || doc.ocrText.contains(searchQuery, ignoreCase = true)
        val matchesCategory = selectedCategory == "All" || doc.folder.equals(selectedCategory, ignoreCase = true)
        matchesQuery && matchesCategory
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search documents or OCR text...") },
                leadingIcon = { Icon(Icons.Default.Search, null) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp)
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0284C7),
                modifier = Modifier.clickable { onOpenPdfToolbox() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.CallSplit, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Merge/Split", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("All", "Study", "Receipts", "IDs", "Scans").forEach { cat ->
                val isSelected = selectedCategory == cat
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.clickable { selectedCategory = cat }
                ) {
                    Text(
                        text = cat,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        if (filteredList.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Default.Folder, null, modifier = Modifier.size(56.dp), tint = Color.LightGray)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("No documents found.", fontWeight = FontWeight.Bold, color = Color.Gray)
                    Text("Use the Edge Camera to capture and scan pages.", fontSize = 11.sp, color = Color.Gray)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredList) { doc ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewingDoc = doc },
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(0.5.dp, Color.LightGray)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.PictureAsPdf, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(doc.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, maxLines = 1)
                                Text("Folder: ${doc.folder} | Pages: ${doc.pageCount} | Size: ${doc.sizeMb} MB", fontSize = 10.sp, color = Color.Gray)
                                Text("Date: ${doc.date} | ${doc.classification}", fontSize = 9.5.sp, color = Color(0xFF00838F), fontWeight = FontWeight.Medium)
                            }

                            IconButton(onClick = {
                                onReorderDoc(doc)
                            }) {
                                Icon(
                                    imageVector = Icons.Default.Layers,
                                    contentDescription = "Reorder Pages",
                                    tint = Color(0xFF00C853)
                                )
                            }

                            IconButton(onClick = {
                                val idx = savedDocsList.indexOfFirst { it.id == doc.id }
                                if (idx != -1) {
                                    val updated = savedDocsList[idx].copy(isStarred = !savedDocsList[idx].isStarred)
                                    savedDocsList[idx] = updated
                                    saveLocalScans(context, savedDocsList)
                                }
                            }) {
                                Icon(
                                    imageVector = if (doc.isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = "Star",
                                    tint = if (doc.isStarred) Color(0xFFFFC107) else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    viewingDoc?.let { doc ->
        DocumentDetailViewerDialog(
            context = context,
            doc = doc,
            onDismiss = { viewingDoc = null },
            onDelete = {
                savedDocsList.removeAll { it.id == doc.id }
                saveLocalScans(context, savedDocsList)
                viewingDoc = null
                Toast.makeText(context, "Document deleted", Toast.LENGTH_SHORT).show()
            },
            onToggleStar = {
                val idx = savedDocsList.indexOfFirst { it.id == doc.id }
                if (idx != -1) {
                    val updated = savedDocsList[idx].copy(isStarred = !savedDocsList[idx].isStarred)
                    savedDocsList[idx] = updated
                    saveLocalScans(context, savedDocsList)
                    viewingDoc = updated
                }
            },
            onReorder = {
                viewingDoc = null
                onReorderDoc(doc)
            }
        )
    }
}

/**
 * High-fidelity Dialog for viewing any ScannedDocument in the library (both old and newly captured).
 */
@Composable
fun DocumentDetailViewerDialog(
    context: Context,
    doc: ScannedDocument,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onToggleStar: () -> Unit,
    onReorder: () -> Unit = {}
) {
    val previewBmp = remember(doc.id) { loadDocumentPreviewBitmap(context, doc) }
    var selectedTab by remember { mutableStateOf(0) } // 0 = Preview, 1 = OCR Text

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = doc.name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${doc.date} • ${doc.folder} • ${doc.pageCount} page(s)",
                            fontSize = 11.sp,
                            color = Color.Gray
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onToggleStar) {
                            Icon(
                                imageVector = if (doc.isStarred) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = "Star",
                                tint = if (doc.isStarred) Color(0xFFFFC107) else Color.Gray
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                // Tab Selector (Document Preview vs Extracted Text)
                TabRow(selectedTabIndex = selectedTab) {
                    Tab(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        text = { Text("Document Preview", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                    Tab(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        text = { Text("OCR Text", fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }

                // Content Box
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(0xFFF8FAFC)),
                    contentAlignment = Alignment.Center
                ) {
                    if (selectedTab == 0) {
                        Image(
                            bitmap = previewBmp.asImageBitmap(),
                            contentDescription = doc.name,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp),
                            contentScale = ContentScale.Fit
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = if (doc.ocrText.isNotBlank()) doc.ocrText else "No OCR text extracted for this document. You can scan again or run OCR from the scanner studio.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                lineHeight = 18.sp
                            )
                        }
                    }
                }

                // Bottom Action Buttons Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Reorder Pages button
                    Button(
                        onClick = {
                            onDismiss()
                            onReorder()
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00C853)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Layers, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reorder", fontSize = 11.5.sp)
                    }

                    // Open PDF button if available
                    if (doc.pdfUri != null) {
                        Button(
                            onClick = {
                                try {
                                    val uri = Uri.parse(doc.pdfUri)
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/pdf")
                                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Open PDF with"))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "No PDF viewer app found", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00838F)),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Open PDF", fontSize = 11.5.sp)
                        }
                    }

                    // Share button
                    OutlinedButton(
                        onClick = {
                            try {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    if (doc.pdfUri != null) {
                                        val uri = Uri.parse(doc.pdfUri)
                                        type = "application/pdf"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    } else {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, doc.name)
                                        putExtra(Intent.EXTRA_TEXT, "${doc.name}\n\n${doc.ocrText}")
                                    }
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share Document"))
                            } catch (e: Exception) {
                                Toast.makeText(context, "Failed to share document", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share", fontSize = 12.sp)
                    }

                    // Copy Text button
                    IconButton(onClick = {
                        val textToCopy = if (doc.ocrText.isNotBlank()) doc.ocrText else doc.name
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("Document Text", textToCopy))
                        Toast.makeText(context, "Text copied to clipboard", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy Text")
                    }

                    // Delete button
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color.Red)
                    }
                }
            }
        }
    }
}
