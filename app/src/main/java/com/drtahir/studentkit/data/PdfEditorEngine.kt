package com.drtahir.studentkit.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.AccessPermission
import com.tom_roush.pdfbox.pdmodel.encryption.StandardProtectionPolicy
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTerminalField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import com.tom_roush.pdfbox.util.Matrix
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * PDF Editor Pro Engine (Apache PDFBox-Android):
 * - Preserves original vector text, fonts & layout when editing/reordering/saving
 * - Extracts per-page selectable/searchable text word bounding boxes via PDFTextStripper
 * - Detects & fills interactive AcroForm fields (Text, CheckBox, Radio, ComboBox/ListBox)
 * - Exports vector annotations (Text boxes, White-Out replace, Highlights, Underlines, Strikeouts,
 *   Freehand Ink, Rectangles, Circles, Lines, Arrows, Checkmarks, Crosses, Signatures, Images & Redactions)
 * - Supports page organizer actions (reorder, per-page rotate, duplicate, delete, insert Blank/Ruled/Grid/Image/PDF)
 * - Optional AcroForm flattening & 128-bit password encryption
 */
object PdfEditorEngine {

    enum class EditorToolMode(val label: String) {
        VIEW_PAN("Pan/Select"),
        TEXT_SELECT("Select Text"),
        ADD_TEXT("Text Box"),
        WHITE_OUT_REPLACE("White-Out"),
        HIGHLIGHT("Highlight"),
        UNDERLINE("Underline"),
        STRIKEOUT("Strikeout"),
        PEN_INK("Pen Ink"),
        SHAPE_RECT("Rectangle"),
        SHAPE_CIRCLE("Circle"),
        SHAPE_LINE("Line"),
        SHAPE_ARROW("Arrow"),
        CHECKMARK("Check ✓"),
        CROSSMARK("Cross ✗"),
        SIGNATURE("Signature"),
        IMAGE_STAMP("Image"),
        BLACK_REDACT("Redact")
    }

    enum class MarkStyle {
        HIGHLIGHT,
        UNDERLINE,
        STRIKEOUT,
        WHITE_OUT,
        BLACK_REDACT
    }

    enum class EditorShapeType {
        RECT,
        CIRCLE,
        LINE,
        ARROW,
        CHECKMARK,
        CROSSMARK
    }

    enum class AcroFieldType {
        TEXT,
        CHECKBOX,
        RADIO,
        CHOICE
    }

    enum class PageSourceType {
        PDF_PAGE,
        BLANK_PAGE,
        IMAGE_PAGE
    }

    enum class BlankPageStyle(val label: String) {
        BLANK("Blank White"),
        RULED("Lined Notebook"),
        GRID("Graph Grid")
    }

    sealed class PdfEditorElement {
        abstract val id: String
        abstract val pageIndex: Int

        data class TextElement(
            override val id: String = UUID.randomUUID().toString(),
            override val pageIndex: Int,
            val xNorm: Float,
            val yNorm: Float,
            val widthNorm: Float = 0.42f,
            val text: String,
            val fontSizePt: Float = 14f,
            val colorInt: Int = Color.parseColor("#0F172A"),
            val isBold: Boolean = false,
            val isItalic: Boolean = false,
            val bgColorInt: Int? = null
        ) : PdfEditorElement()

        data class MarkRectElement(
            override val id: String = UUID.randomUUID().toString(),
            override val pageIndex: Int,
            val style: MarkStyle,
            val xNorm: Float,
            val yNorm: Float,
            val widthNorm: Float,
            val heightNorm: Float,
            val colorInt: Int,
            val alpha: Float = 0.35f
        ) : PdfEditorElement()

        data class ShapeElement(
            override val id: String = UUID.randomUUID().toString(),
            override val pageIndex: Int,
            val shapeType: EditorShapeType,
            val xNorm: Float,
            val yNorm: Float,
            val widthNorm: Float,
            val heightNorm: Float,
            val colorInt: Int,
            val strokeWidthPt: Float = 2.5f,
            val fillAlpha: Float = 0f
        ) : PdfEditorElement()

        data class InkPathElement(
            override val id: String = UUID.randomUUID().toString(),
            override val pageIndex: Int,
            val points: List<Pair<Float, Float>>,
            val colorInt: Int,
            val strokeWidthPt: Float = 2.8f,
            val alpha: Float = 1f
        ) : PdfEditorElement()

        data class ImageOrSigElement(
            override val id: String = UUID.randomUUID().toString(),
            override val pageIndex: Int,
            val xNorm: Float,
            val yNorm: Float,
            val widthNorm: Float = 0.28f,
            val heightNorm: Float = 0.12f,
            val bitmap: Bitmap? = null,
            val strokes: List<List<Pair<Float, Float>>>? = null,
            val inkColorInt: Int = Color.parseColor("#0F172A")
        ) : PdfEditorElement()
    }

    data class ExtractedWordBox(
        val pageIndex: Int,
        val text: String,
        val xNorm: Float,
        val yNorm: Float,
        val widthNorm: Float,
        val heightNorm: Float
    )

    data class PdfSearchMatch(
        val pageIndex: Int,
        val snippet: String,
        val boxes: List<ExtractedWordBox>
    )

    data class AcroFormFieldModel(
        val qualifiedName: String,
        val label: String,
        val fieldType: AcroFieldType,
        val value: String,
        val isChecked: Boolean,
        val options: List<String>,
        val pageIndex: Int,
        val xNorm: Float,
        val yNorm: Float,
        val widthNorm: Float,
        val heightNorm: Float,
        val isReadOnly: Boolean
    )

    data class EditorPageSlot(
        val id: String = UUID.randomUUID().toString(),
        val sourceType: PageSourceType,
        val sourceUri: Uri? = null,
        val sourcePageIndex: Int = 0,
        val extraRotationDeg: Int = 0,
        val blankStyle: BlankPageStyle = BlankPageStyle.BLANK,
        val imageBitmap: Bitmap? = null,
        val label: String = ""
    )

    data class PdfInspectionResult(
        val pageCount: Int,
        val hasTextLayer: Boolean,
        val acroFields: List<AcroFormFieldModel>,
        val pageSlots: List<EditorPageSlot>,
        val requiresPassword: Boolean = false,
        val errorMessage: String? = null
    )

    fun ensureInitialized(context: Context) {
        try {
            PDFBoxResourceLoader.init(context.applicationContext)
        } catch (_: Exception) {
        }
    }

    private fun loadPdDocument(context: Context, uri: Uri, password: String?): PDDocument? {
        ensureInitialized(context)
        val stream = context.contentResolver.openInputStream(uri) ?: return null
        return stream.use { input ->
            if (!password.isNullOrEmpty()) {
                PDDocument.load(input, password)
            } else {
                PDDocument.load(input)
            }
        }
    }

    suspend fun inspectPdf(
        context: Context,
        uri: Uri,
        password: String? = null
    ): PdfInspectionResult = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        var doc: PDDocument? = null
        try {
            doc = loadPdDocument(context, uri, password)
                ?: return@withContext PdfInspectionResult(0, false, emptyList(), emptyList(), errorMessage = "Unable to open PDF stream.")

            val pageCount = doc.numberOfPages
            val slots = (0 until pageCount).map { idx ->
                EditorPageSlot(
                    sourceType = PageSourceType.PDF_PAGE,
                    sourceUri = uri,
                    sourcePageIndex = idx,
                    extraRotationDeg = 0,
                    label = "Page ${idx + 1}"
                )
            }

            // Probe page 1 text layer quickly
            val hasText = try {
                val stripper = PDFTextStripper().apply {
                    startPage = 1
                    endPage = min(3, pageCount)
                }
                stripper.getText(doc).trim().isNotEmpty()
            } catch (_: Exception) {
                false
            }

            // Parse AcroForm interactive fields
            val fields = mutableListOf<AcroFormFieldModel>()
            try {
                val acro = doc.documentCatalog?.acroForm
                if (acro != null) {
                    val pagesList = doc.pages.toList()
                    for (field in acro.fieldTree) {
                        if (field !is PDTerminalField) continue
                        val widget = field.widgets?.firstOrNull()
                        val widgetPage = widget?.page
                        val pIdx = if (widgetPage != null) pagesList.indexOf(widgetPage).coerceAtLeast(0) else 0
                        val pdPage = pagesList.getOrNull(pIdx)
                        val box = pdPage?.cropBox ?: pdPage?.mediaBox ?: PDRectangle.A4
                        val rect = widget?.rectangle
                        val (nx, ny, nw, nh) = if (rect != null && box.width > 0f && box.height > 0f) {
                            pdfRectToVisualNorm(
                                pdfX = rect.lowerLeftX,
                                pdfY = rect.lowerLeftY,
                                pdfW = rect.width,
                                pdfH = rect.height,
                                box = box,
                                rotationDeg = pdPage?.rotation ?: 0
                            )
                        } else {
                            Quad(0.05f, 0.05f, 0.25f, 0.04f)
                        }

                        val qName = field.fullyQualifiedName ?: continue
                        val label = field.alternateFieldName?.takeIf { it.isNotBlank() } ?: qName.substringAfterLast(".")
                        val ro = field.isReadOnly

                        when (field) {
                            is PDCheckBox -> {
                                fields.add(
                                    AcroFormFieldModel(
                                        qualifiedName = qName,
                                        label = label,
                                        fieldType = AcroFieldType.CHECKBOX,
                                        value = if (field.isChecked) "Yes" else "Off",
                                        isChecked = field.isChecked,
                                        options = listOf("Yes", "Off"),
                                        pageIndex = pIdx,
                                        xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                        isReadOnly = ro
                                    )
                                )
                            }
                            is PDRadioButton -> {
                                val opts = try {
                                    field.onValues?.toList()?.filter { it.isNotBlank() } ?: emptyList()
                                } catch (_: Exception) {
                                    emptyList()
                                }
                                fields.add(
                                    AcroFormFieldModel(
                                        qualifiedName = qName,
                                        label = label,
                                        fieldType = AcroFieldType.RADIO,
                                        value = field.value ?: "",
                                        isChecked = false,
                                        options = opts,
                                        pageIndex = pIdx,
                                        xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                        isReadOnly = ro
                                    )
                                )
                            }
                            is PDChoice -> {
                                val opts = try {
                                    field.options ?: emptyList()
                                } catch (_: Exception) {
                                    emptyList()
                                }
                                fields.add(
                                    AcroFormFieldModel(
                                        qualifiedName = qName,
                                        label = label,
                                        fieldType = AcroFieldType.CHOICE,
                                        value = field.valueAsString ?: "",
                                        isChecked = false,
                                        options = opts,
                                        pageIndex = pIdx,
                                        xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                        isReadOnly = ro
                                    )
                                )
                            }
                            is PDTextField -> {
                                fields.add(
                                    AcroFormFieldModel(
                                        qualifiedName = qName,
                                        label = label,
                                        fieldType = AcroFieldType.TEXT,
                                        value = field.value ?: "",
                                        isChecked = false,
                                        options = emptyList(),
                                        pageIndex = pIdx,
                                        xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                        isReadOnly = ro
                                    )
                                )
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }

            PdfInspectionResult(
                pageCount = pageCount,
                hasTextLayer = hasText,
                acroFields = fields,
                pageSlots = slots
            )
        } catch (e: Exception) {
            val msg = e.message ?: "Error opening PDF"
            val isPwdErr = msg.contains("password", ignoreCase = true) ||
                msg.contains("decrypt", ignoreCase = true) ||
                e.javaClass.simpleName.contains("InvalidPassword", ignoreCase = true)
            PdfInspectionResult(
                pageCount = 0,
                hasTextLayer = false,
                acroFields = emptyList(),
                pageSlots = emptyList(),
                requiresPassword = isPwdErr,
                errorMessage = if (isPwdErr) "Password required or incorrect password." else msg
            )
        } finally {
            try { doc?.close() } catch (_: Exception) {}
        }
    }

    suspend fun extractWordsForPage(
        context: Context,
        uri: Uri,
        pageIndex: Int,
        password: String? = null
    ): List<ExtractedWordBox> = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        var doc: PDDocument? = null
        try {
            doc = loadPdDocument(context, uri, password) ?: return@withContext emptyList()
            if (pageIndex !in 0 until doc.numberOfPages) return@withContext emptyList()
            extractWordsFromPdDoc(doc, pageIndex)
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { doc?.close() } catch (_: Exception) {}
        }
    }

    suspend fun searchPdfText(
        context: Context,
        uri: Uri,
        query: String,
        password: String? = null
    ): List<PdfSearchMatch> = withContext(Dispatchers.IO) {
        val cleanQ = query.trim()
        if (cleanQ.isBlank()) return@withContext emptyList()
        ensureInitialized(context)
        var doc: PDDocument? = null
        try {
            doc = loadPdDocument(context, uri, password) ?: return@withContext emptyList()
            val matches = mutableListOf<PdfSearchMatch>()
            val total = doc.numberOfPages
            for (pIdx in 0 until total) {
                val words = extractWordsFromPdDoc(doc, pIdx)
                val joined = words.joinToString(" ") { it.text }
                if (joined.contains(cleanQ, ignoreCase = true)) {
                    val tokens = cleanQ.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
                    val hitBoxes = words.filter { wb ->
                        val lower = wb.text.lowercase()
                        tokens.any { tk -> lower.contains(tk) }
                    }
                    val idx = joined.lowercase().indexOf(cleanQ.lowercase()).coerceAtLeast(0)
                    val start = (idx - 20).coerceAtLeast(0)
                    val end = (idx + cleanQ.length + 35).coerceAtMost(joined.length)
                    val snippet = (if (start > 0) "…" else "") + joined.substring(start, end) + (if (end < joined.length) "…" else "")
                    matches.add(PdfSearchMatch(pageIndex = pIdx, snippet = snippet, boxes = hitBoxes))
                }
            }
            matches
        } catch (_: Exception) {
            emptyList()
        } finally {
            try { doc?.close() } catch (_: Exception) {}
        }
    }

    private fun extractWordsFromPdDoc(doc: PDDocument, pageIndex: Int): List<ExtractedWordBox> {
        val out = mutableListOf<ExtractedWordBox>()
        val stripper = object : PDFTextStripper() {
            init {
                startPage = pageIndex + 1
                endPage = pageIndex + 1
            }

            override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                if (textPositions.isEmpty()) return
                var buf = StringBuilder()
                var minX = Float.MAX_VALUE
                var maxX = 0f
                var minY = Float.MAX_VALUE
                var maxY = 0f
                var pw = 595f
                var ph = 842f

                fun flushWord() {
                    val word = buf.toString().trim()
                    if (word.isNotEmpty() && maxX > minX && pw > 0f && ph > 0f) {
                        val nx = (minX / pw).coerceIn(0f, 0.99f)
                        val ny = (minY / ph).coerceIn(0f, 0.99f)
                        val nw = ((maxX - minX) / pw).coerceIn(0.01f, 1f - nx)
                        val nh = ((maxY - minY) / ph).coerceIn(0.012f, 1f - ny)
                        out.add(ExtractedWordBox(pageIndex, word, nx, ny, nw, nh))
                    }
                    buf = StringBuilder()
                    minX = Float.MAX_VALUE
                    maxX = 0f
                    minY = Float.MAX_VALUE
                    maxY = 0f
                }

                for (tp in textPositions) {
                    val ch = tp.unicode ?: ""
                    pw = tp.pageWidth.takeIf { it > 0f } ?: pw
                    ph = tp.pageHeight.takeIf { it > 0f } ?: ph
                    if (ch.isBlank()) {
                        flushWord()
                    } else {
                        val x = tp.xDirAdj
                        val w = tp.widthDirAdj.coerceAtLeast(1f)
                        val h = tp.heightDir.coerceAtLeast(6f)
                        val topY = (tp.yDirAdj - h * 0.9f).coerceAtLeast(0f)
                        val botY = (tp.yDirAdj + h * 0.25f).coerceAtMost(ph)
                        minX = min(minX, x)
                        maxX = max(maxX, x + w)
                        minY = min(minY, topY)
                        maxY = max(maxY, botY)
                        buf.append(ch)
                    }
                }
                flushWord()
            }
        }
        stripper.getText(doc)
        return out
    }

    /**
     * Renders a preview thumbnail/page for an EditorPageSlot cleanly (handles PDF pages, Blank/Ruled/Grid, Images & rotation).
     */
    suspend fun renderSlotBitmap(
        context: Context,
        slot: EditorPageSlot,
        maxDim: Int = 1100
    ): Bitmap? = withContext(Dispatchers.IO) {
        when (slot.sourceType) {
            PageSourceType.BLANK_PAGE -> {
                val w = (maxDim * 0.707f).toInt().coerceAtLeast(420)
                val h = maxDim.coerceAtLeast(600)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bmp)
                canvas.drawColor(Color.WHITE)
                val p = Paint().apply {
                    isAntiAlias = true
                    strokeWidth = 1.4f
                }
                when (slot.blankStyle) {
                    BlankPageStyle.BLANK -> Unit
                    BlankPageStyle.RULED -> {
                        p.color = Color.parseColor("#CBD5E1")
                        val spacing = (h / 28f).coerceAtLeast(18f)
                        var y = spacing * 2.2f
                        while (y < h - spacing) {
                            canvas.drawLine(w * 0.08f, y, w * 0.92f, y, p)
                            y += spacing
                        }
                        p.color = Color.parseColor("#FCA5A5")
                        canvas.drawLine(w * 0.12f, 0f, w * 0.12f, h.toFloat(), p)
                    }
                    BlankPageStyle.GRID -> {
                        p.color = Color.parseColor("#E2E8F0")
                        val step = (w / 24f).coerceAtLeast(16f)
                        var x = step
                        while (x < w) {
                            canvas.drawLine(x, 0f, x, h.toFloat(), p)
                            x += step
                        }
                        var y = step
                        while (y < h) {
                            canvas.drawLine(0f, y, w.toFloat(), y, p)
                            y += step
                        }
                    }
                }
                rotateBitmapIfNeeded(bmp, slot.extraRotationDeg)
            }
            PageSourceType.IMAGE_PAGE -> {
                val src = slot.imageBitmap ?: return@withContext null
                val scale = min(maxDim.toFloat() / src.width.coerceAtLeast(1), maxDim.toFloat() / src.height.coerceAtLeast(1)).coerceAtMost(1f)
                val scaled = if (scale < 0.99f) {
                    Bitmap.createScaledBitmap(src, (src.width * scale).toInt().coerceAtLeast(1), (src.height * scale).toInt().coerceAtLeast(1), true)
                } else src
                rotateBitmapIfNeeded(scaled, slot.extraRotationDeg)
            }
            PageSourceType.PDF_PAGE -> {
                val uri = slot.sourceUri ?: return@withContext null
                val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@withContext null
                var renderer: PdfRenderer? = null
                try {
                    renderer = PdfRenderer(pfd)
                    if (slot.sourcePageIndex !in 0 until renderer.pageCount) return@withContext null
                    val page = renderer.openPage(slot.sourcePageIndex)
                    val ratio = page.width.toFloat() / page.height.coerceAtLeast(1).toFloat()
                    val (bw, bh) = if (ratio >= 1f) {
                        maxDim to (maxDim / ratio).toInt().coerceAtLeast(1)
                    } else {
                        (maxDim * ratio).toInt().coerceAtLeast(1) to maxDim
                    }
                    val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
                    Canvas(bmp).drawColor(Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    page.close()
                    rotateBitmapIfNeeded(bmp, slot.extraRotationDeg)
                } catch (_: Exception) {
                    null
                } finally {
                    try { renderer?.close() } catch (_: Exception) {}
                    try { pfd.close() } catch (_: Exception) {}
                }
            }
        }
    }

    private fun rotateBitmapIfNeeded(bmp: Bitmap, deg: Int): Bitmap {
        val normDeg = ((deg % 360) + 360) % 360
        if (normDeg == 0) return bmp
        val m = android.graphics.Matrix().apply { postRotate(normDeg.toFloat()) }
        return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }

    /**
     * Full Vector PDF Export:
     * - Rebuilds page tree according to pageSlots (preserving original vector pages, fonts & images)
     * - Applies AcroForm values (plus optional form flattening)
     * - Draws all vector overlays via PDPageContentStream
     * - Applies optional 128-bit encryption
     */
    suspend fun exportEditedVectorPdf(
        context: Context,
        outputFileName: String,
        pageSlots: List<EditorPageSlot>,
        elements: List<PdfEditorElement>,
        acroFormUpdates: Map<String, AcroFormFieldModel>,
        flattenForms: Boolean,
        sourcePassword: String? = null,
        encryptPassword: String? = null,
        onProgress: (Float, String) -> Unit
    ): Uri? = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        if (pageSlots.isEmpty()) return@withContext null

        val openDocs = mutableMapOf<Uri, PDDocument>()
        var outDoc: PDDocument? = null
        try {
            onProgress(0.08f, "Loading vector PDF structure...")

            pageSlots.mapNotNull { it.sourceUri }.distinct().forEach { u ->
                val d = loadPdDocument(context, u, sourcePassword)
                if (d != null) openDocs[u] = d
            }

            val primaryUri = pageSlots.firstOrNull { it.sourceUri != null }?.sourceUri
            val primaryDoc = primaryUri?.let { openDocs[it] }

            // Update AcroForm values on primaryDoc first so widgets & appearances stay bound to original pages
            onProgress(0.20f, "Updating AcroForm fields...")
            if (primaryDoc != null) {
                applyAcroFormUpdates(primaryDoc, acroFormUpdates, flattenForms)
            }

            // Detect if pageSlots is an un-reordered 1:1 match of primaryDoc (only rotations/overlays/AcroForms changed)
            val isDirectPrimaryStructure = primaryDoc != null &&
                pageSlots.size == primaryDoc.numberOfPages &&
                pageSlots.withIndex().all { (i, slot) ->
                    slot.sourceType == PageSourceType.PDF_PAGE &&
                        slot.sourceUri == primaryUri &&
                        slot.sourcePageIndex == i
                }

            val targetDoc: PDDocument
            val targetPages: List<PDPage>

            if (isDirectPrimaryStructure && primaryDoc != null) {
                targetDoc = primaryDoc
                targetPages = pageSlots.mapIndexed { idx, slot ->
                    val p = primaryDoc.getPage(idx)
                    p.rotation = ((p.rotation + slot.extraRotationDeg) % 360 + 360) % 360
                    p
                }
            } else {
                val assembledDoc = PDDocument()
                outDoc = assembledDoc
                val builtPages = mutableListOf<PDPage>()
                for ((slotIdx, slot) in pageSlots.withIndex()) {
                    onProgress(0.25f + 0.30f * (slotIdx.toFloat() / pageSlots.size), "Building page ${slotIdx + 1} of ${pageSlots.size}...")
                    val pdPage: PDPage = when (slot.sourceType) {
                        PageSourceType.PDF_PAGE -> {
                            val srcDoc = slot.sourceUri?.let { openDocs[it] }
                            val srcPage = srcDoc?.pages?.get(slot.sourcePageIndex.coerceIn(0, (srcDoc.numberOfPages - 1).coerceAtLeast(0)))
                            if (srcPage != null) {
                                val imported = assembledDoc.importPage(srcPage)
                                imported.rotation = ((srcPage.rotation + slot.extraRotationDeg) % 360 + 360) % 360
                                imported
                            } else {
                                PDPage(PDRectangle.A4).also { assembledDoc.addPage(it) }
                            }
                        }
                        PageSourceType.BLANK_PAGE -> {
                            val blank = PDPage(PDRectangle.A4)
                            blank.rotation = ((slot.extraRotationDeg) % 360 + 360) % 360
                            assembledDoc.addPage(blank)
                            drawBlankPageBackground(assembledDoc, blank, slot.blankStyle)
                            blank
                        }
                        PageSourceType.IMAGE_PAGE -> {
                            val imgPage = PDPage(PDRectangle.A4)
                            imgPage.rotation = ((slot.extraRotationDeg) % 360 + 360) % 360
                            assembledDoc.addPage(imgPage)
                            val bmp = slot.imageBitmap
                            if (bmp != null) {
                                val pdImg = LosslessFactory.createFromImage(assembledDoc, bmp)
                                PDPageContentStream(assembledDoc, imgPage, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
                                    val box = imgPage.mediaBox
                                    val scale = min((box.width - 36f) / bmp.width.coerceAtLeast(1), (box.height - 36f) / bmp.height.coerceAtLeast(1))
                                    val dw = bmp.width * scale
                                    val dh = bmp.height * scale
                                    val dx = (box.width - dw) / 2f
                                    val dy = (box.height - dh) / 2f
                                    cs.drawImage(pdImg, dx, dy, dw, dh)
                                }
                            }
                            imgPage
                        }
                    }
                    builtPages.add(pdPage)
                }
                targetDoc = assembledDoc
                targetPages = builtPages
            }

            val unicodeFont: PDFont? = loadBestSystemTtfFont(targetDoc)

            // Draw all vector annotations per output page
            val grouped = elements.groupBy { it.pageIndex }
            for ((slotIdx, page) in targetPages.withIndex()) {
                val pageEls = grouped[slotIdx] ?: continue
                if (pageEls.isEmpty()) continue
                onProgress(0.60f + 0.30f * (slotIdx.toFloat() / targetPages.size.coerceAtLeast(1)), "Writing vector overlays (Page ${slotIdx + 1})...")
                drawElementsOntoPdfPage(targetDoc, page, pageEls, unicodeFont)
            }

            // Optional 128-bit PDF encryption while preserving vector text
            val pwd = encryptPassword?.trim()
            if (!pwd.isNullOrEmpty()) {
                onProgress(0.92f, "Applying 128-bit PDF encryption...")
                val ap = AccessPermission()
                val spp = StandardProtectionPolicy(pwd, pwd, ap).apply {
                    setEncryptionKeyLength(128)
                }
                targetDoc.protect(spp)
            }

            onProgress(0.96f, "Saving PDF to Downloads...")
            val cleanName = outputFileName.trim().ifBlank { "Edited_PDF_${System.currentTimeMillis()}" }
                .let { if (it.endsWith(".pdf", ignoreCase = true)) it else "$it.pdf" }

            val savedUri = savePdDocumentToDownloads(context, targetDoc, cleanName)
            onProgress(1f, "Done!")
            savedUri
        } catch (e: Exception) {
            e.printStackTrace()
            null
        } finally {
            try { outDoc?.close() } catch (_: Exception) {}
            openDocs.values.forEach { d -> try { d.close() } catch (_: Exception) {} }
        }
    }

    private fun applyAcroFormUpdates(
        doc: PDDocument,
        updates: Map<String, AcroFormFieldModel>,
        flatten: Boolean
    ) {
        if (updates.isEmpty() && !flatten) return
        try {
            val acro = doc.documentCatalog?.acroForm ?: return
            acro.setNeedAppearances(true)
            updates.forEach { (qName, model) ->
                val field = acro.getField(qName) ?: return@forEach
                try {
                    when (field) {
                        is PDCheckBox -> if (model.isChecked) field.check() else field.unCheck()
                        is PDRadioButton -> if (model.value.isNotBlank()) field.setValue(model.value)
                        is PDChoice -> if (model.value.isNotBlank()) field.setValue(model.value)
                        is PDTextField -> field.setValue(model.value)
                    }
                } catch (_: Exception) {
                }
            }
            if (flatten) {
                try {
                    acro.flatten()
                } catch (_: Exception) {
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun drawBlankPageBackground(outDoc: PDDocument, page: PDPage, style: BlankPageStyle) {
        if (style == BlankPageStyle.BLANK) return
        val box = page.mediaBox ?: PDRectangle.A4
        PDPageContentStream(outDoc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            cs.setLineWidth(0.6f)
            when (style) {
                BlankPageStyle.BLANK -> Unit
                BlankPageStyle.RULED -> {
                    cs.setStrokingColor(203, 213, 225)
                    val step = 28f
                    var y = box.height - 64f
                    while (y > 40f) {
                        cs.moveTo(42f, y)
                        cs.lineTo(box.width - 42f, y)
                        y -= step
                    }
                    cs.stroke()
                    cs.setStrokingColor(252, 165, 165)
                    cs.moveTo(68f, 0f)
                    cs.lineTo(68f, box.height)
                    cs.stroke()
                }
                BlankPageStyle.GRID -> {
                    cs.setStrokingColor(226, 232, 240)
                    val step = 22f
                    var x = step
                    while (x < box.width) {
                        cs.moveTo(x, 0f)
                        cs.lineTo(x, box.height)
                        x += step
                    }
                    var y = step
                    while (y < box.height) {
                        cs.moveTo(0f, y)
                        cs.lineTo(box.width, y)
                        y += step
                    }
                    cs.stroke()
                }
            }
        }
    }

    private fun drawElementsOntoPdfPage(
        outDoc: PDDocument,
        page: PDPage,
        elements: List<PdfEditorElement>,
        unicodeFont: PDFont?
    ) {
        val box = page.cropBox ?: page.mediaBox ?: PDRectangle.A4
        val rot = ((page.rotation % 360) + 360) % 360
        val visualW = if (rot == 90 || rot == 270) box.height else box.width
        val visualH = if (rot == 90 || rot == 270) box.width else box.height

        PDPageContentStream(outDoc, page, PDPageContentStream.AppendMode.APPEND, true, true).use { cs ->
            // Transform content stream from rotated visual space (origin bottom-left of rotated view) back to mediaBox space
            when (rot) {
                90 -> {
                    cs.transform(Matrix(0f, 1f, -1f, 0f, box.lowerLeftX + box.width, box.lowerLeftY))
                }
                180 -> {
                    cs.transform(Matrix(-1f, 0f, 0f, -1f, box.lowerLeftX + box.width, box.lowerLeftY + box.height))
                }
                270 -> {
                    cs.transform(Matrix(0f, -1f, 1f, 0f, box.lowerLeftX, box.lowerLeftY + box.height))
                }
                else -> {
                    if (box.lowerLeftX != 0f || box.lowerLeftY != 0f) {
                        cs.transform(Matrix.getTranslateInstance(box.lowerLeftX, box.lowerLeftY))
                    }
                }
            }

            for (el in elements) {
                when (el) {
                    is PdfEditorElement.MarkRectElement -> {
                        val px = el.xNorm * visualW
                        val pw = el.widthNorm * visualW
                        val ph = el.heightNorm * visualH
                        val py = visualH - (el.yNorm * visualH) - ph

                        val gs = PDExtendedGraphicsState().apply {
                            val a = when (el.style) {
                                MarkStyle.WHITE_OUT, MarkStyle.BLACK_REDACT -> 1f
                                else -> el.alpha.coerceIn(0.1f, 1f)
                            }
                            setNonStrokingAlphaConstant(a)
                            setStrokingAlphaConstant(a)
                        }
                        cs.saveGraphicsState()
                        cs.setGraphicsStateParameters(gs)

                        val r = Color.red(el.colorInt)
                        val g = Color.green(el.colorInt)
                        val b = Color.blue(el.colorInt)
                        when (el.style) {
                            MarkStyle.HIGHLIGHT, MarkStyle.WHITE_OUT, MarkStyle.BLACK_REDACT -> {
                                if (el.style == MarkStyle.WHITE_OUT) {
                                    cs.setNonStrokingColor(255, 255, 255)
                                } else if (el.style == MarkStyle.BLACK_REDACT) {
                                    cs.setNonStrokingColor(0, 0, 0)
                                } else {
                                    cs.setNonStrokingColor(r, g, b)
                                }
                                cs.addRect(px, py, pw, ph)
                                cs.fill()
                            }
                            MarkStyle.UNDERLINE -> {
                                cs.setStrokingColor(r, g, b)
                                cs.setLineWidth(1.8f)
                                cs.moveTo(px, py + 1.5f)
                                cs.lineTo(px + pw, py + 1.5f)
                                cs.stroke()
                            }
                            MarkStyle.STRIKEOUT -> {
                                cs.setStrokingColor(r, g, b)
                                cs.setLineWidth(1.8f)
                                cs.moveTo(px, py + ph * 0.5f)
                                cs.lineTo(px + pw, py + ph * 0.5f)
                                cs.stroke()
                            }
                        }
                        cs.restoreGraphicsState()
                    }

                    is PdfEditorElement.ShapeElement -> {
                        val px = el.xNorm * visualW
                        val pw = el.widthNorm * visualW
                        val ph = el.heightNorm * visualH
                        val py = visualH - (el.yNorm * visualH) - ph
                        val r = Color.red(el.colorInt)
                        val g = Color.green(el.colorInt)
                        val b = Color.blue(el.colorInt)

                        cs.saveGraphicsState()
                        cs.setStrokingColor(r, g, b)
                        cs.setLineWidth(el.strokeWidthPt)

                        when (el.shapeType) {
                            EditorShapeType.RECT -> {
                                if (el.fillAlpha > 0.01f) {
                                    val gs = PDExtendedGraphicsState().apply { setNonStrokingAlphaConstant(el.fillAlpha) }
                                    cs.setGraphicsStateParameters(gs)
                                    cs.setNonStrokingColor(r, g, b)
                                    cs.addRect(px, py, pw, ph)
                                    cs.fillAndStroke()
                                } else {
                                    cs.addRect(px, py, pw, ph)
                                    cs.stroke()
                                }
                            }
                            EditorShapeType.CIRCLE -> {
                                val cx = px + pw / 2f
                                val cy = py + ph / 2f
                                val rx = pw / 2f
                                val ry = ph / 2f
                                val k = 0.5522847f
                                cs.moveTo(cx + rx, cy)
                                cs.curveTo(cx + rx, cy + ry * k, cx + rx * k, cy + ry, cx, cy + ry)
                                cs.curveTo(cx - rx * k, cy + ry, cx - rx, cy + ry * k, cx - rx, cy)
                                cs.curveTo(cx - rx, cy - ry * k, cx - rx * k, cy - ry, cx, cy - ry)
                                cs.curveTo(cx + rx * k, cy - ry, cx + rx, cy - ry * k, cx + rx, cy)
                                cs.closePath()
                                cs.stroke()
                            }
                            EditorShapeType.LINE -> {
                                cs.moveTo(px, py + ph)
                                cs.lineTo(px + pw, py)
                                cs.stroke()
                            }
                            EditorShapeType.ARROW -> {
                                val x1 = px
                                val y1 = py + ph * 0.5f
                                val x2 = px + pw
                                val y2 = py + ph * 0.5f
                                cs.moveTo(x1, y1)
                                cs.lineTo(x2, y2)
                                val headLen = min(14f, max(7f, pw * 0.22f))
                                val ang = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                                val a1 = ang + Math.toRadians(150.0)
                                val a2 = ang - Math.toRadians(150.0)
                                cs.moveTo(x2, y2)
                                cs.lineTo((x2 + headLen * cos(a1)).toFloat(), (y2 + headLen * sin(a1)).toFloat())
                                cs.moveTo(x2, y2)
                                cs.lineTo((x2 + headLen * cos(a2)).toFloat(), (y2 + headLen * sin(a2)).toFloat())
                                cs.stroke()
                            }
                            EditorShapeType.CHECKMARK -> {
                                cs.moveTo(px + pw * 0.15f, py + ph * 0.45f)
                                cs.lineTo(px + pw * 0.42f, py + ph * 0.18f)
                                cs.lineTo(px + pw * 0.88f, py + ph * 0.85f)
                                cs.stroke()
                            }
                            EditorShapeType.CROSSMARK -> {
                                cs.moveTo(px + pw * 0.18f, py + ph * 0.82f)
                                cs.lineTo(px + pw * 0.82f, py + ph * 0.18f)
                                cs.moveTo(px + pw * 0.18f, py + ph * 0.18f)
                                cs.lineTo(px + pw * 0.82f, py + ph * 0.82f)
                                cs.stroke()
                            }
                        }
                        cs.restoreGraphicsState()
                    }

                    is PdfEditorElement.InkPathElement -> {
                        if (el.points.size >= 2) {
                            cs.saveGraphicsState()
                            if (el.alpha < 0.99f) {
                                val gs = PDExtendedGraphicsState().apply { setStrokingAlphaConstant(el.alpha) }
                                cs.setGraphicsStateParameters(gs)
                            }
                            cs.setStrokingColor(Color.red(el.colorInt), Color.green(el.colorInt), Color.blue(el.colorInt))
                            cs.setLineWidth(el.strokeWidthPt)
                            cs.setLineCapStyle(1)
                            cs.setLineJoinStyle(1)
                            val first = el.points.first()
                            cs.moveTo(first.first * visualW, visualH - first.second * visualH)
                            for (ptIdx in 1 until el.points.size) {
                                val pt = el.points[ptIdx]
                                cs.lineTo(pt.first * visualW, visualH - pt.second * visualH)
                            }
                            cs.stroke()
                            cs.restoreGraphicsState()
                        }
                    }

                    is PdfEditorElement.TextElement -> {
                        val px = el.xNorm * visualW
                        val pyTop = visualH - (el.yNorm * visualH)
                        val lines = el.text.split("\n")
                        val lineHeight = el.fontSizePt * 1.25f
                        val boxW = max(60f, el.widthNorm * visualW)
                        val boxH = lines.size * lineHeight + 6f

                        if (el.bgColorInt != null) {
                            cs.setNonStrokingColor(
                                Color.red(el.bgColorInt),
                                Color.green(el.bgColorInt),
                                Color.blue(el.bgColorInt)
                            )
                            cs.addRect(px - 3f, pyTop - boxH + 4f, boxW, boxH)
                            cs.fill()
                        }

                        val font: PDFont = when {
                            el.isBold && el.isItalic -> PDType1Font.HELVETICA_BOLD_OBLIQUE
                            el.isBold -> PDType1Font.HELVETICA_BOLD
                            el.isItalic -> PDType1Font.HELVETICA_OBLIQUE
                            else -> PDType1Font.HELVETICA
                        }

                        val needsUnicodeBitmap = el.text.any { it.code > 255 }
                        if (needsUnicodeBitmap) {
                            // High-DPI crisp transparent text stamp for Urdu/Arabic/Emoji/Special symbols
                            val bmp = renderTextToTransparentBitmap(el.text, el.fontSizePt * 2.5f, el.colorInt, el.isBold, el.isItalic)
                            val pdImg = LosslessFactory.createFromImage(outDoc, bmp)
                            val targetW = bmp.width / 2.5f
                            val targetH = bmp.height / 2.5f
                            cs.drawImage(pdImg, px, pyTop - targetH, targetW, targetH)
                        } else {
                            val activeFont = if (!el.isBold && !el.isItalic && unicodeFont != null) unicodeFont else font
                            cs.beginText()
                            cs.setFont(activeFont, el.fontSizePt)
                            cs.setNonStrokingColor(Color.red(el.colorInt), Color.green(el.colorInt), Color.blue(el.colorInt))
                            cs.newLineAtOffset(px, pyTop - el.fontSizePt)
                            for ((idx, line) in lines.withIndex()) {
                                val safeLine = sanitizeWinAnsi(line)
                                try {
                                    cs.showText(safeLine)
                                } catch (_: Exception) {
                                    cs.setFont(font, el.fontSizePt)
                                    cs.showText(safeLine.filter { it.code in 32..126 })
                                }
                                if (idx < lines.lastIndex) {
                                    cs.newLineAtOffset(0f, -lineHeight)
                                }
                            }
                            cs.endText()
                        }
                    }

                    is PdfEditorElement.ImageOrSigElement -> {
                        val px = el.xNorm * visualW
                        val pw = el.widthNorm * visualW
                        val ph = el.heightNorm * visualH
                        val py = visualH - (el.yNorm * visualH) - ph

                        val bmp = el.bitmap
                        val strokes = el.strokes
                        if (bmp != null) {
                            val pdImg = LosslessFactory.createFromImage(outDoc, bmp)
                            cs.drawImage(pdImg, px, py, pw, ph)
                        } else if (!strokes.isNullOrEmpty()) {
                            cs.saveGraphicsState()
                            cs.setStrokingColor(Color.red(el.inkColorInt), Color.green(el.inkColorInt), Color.blue(el.inkColorInt))
                            cs.setLineWidth(2.2f)
                            cs.setLineCapStyle(1)
                            cs.setLineJoinStyle(1)
                            strokes.forEach { stroke ->
                                if (stroke.size >= 2) {
                                    cs.moveTo(px + stroke[0].first * pw, py + (1f - stroke[0].second) * ph)
                                    for (i in 1 until stroke.size) {
                                        cs.lineTo(px + stroke[i].first * pw, py + (1f - stroke[i].second) * ph)
                                    }
                                }
                            }
                            cs.stroke()
                            cs.restoreGraphicsState()
                        }
                    }
                }
            }
        }
    }

    private fun renderTextToTransparentBitmap(
        text: String,
        pxSize: Float,
        colorInt: Int,
        isBold: Boolean,
        isItalic: Boolean
    ): Bitmap {
        val style = when {
            isBold && isItalic -> Typeface.BOLD_ITALIC
            isBold -> Typeface.BOLD
            isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        val tp = TextPaint().apply {
            isAntiAlias = true
            color = colorInt
            textSize = pxSize.coerceAtLeast(18f)
            typeface = Typeface.create(Typeface.DEFAULT, style)
        }
        val maxW = text.split("\n").maxOfOrNull { tp.measureText(it) }?.toInt()?.coerceIn(60, 1200) ?: 200
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, maxW + 12)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .build()
        val bmp = Bitmap.createBitmap(layout.width.coerceAtLeast(10), layout.height.coerceAtLeast(10), Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        layout.draw(c)
        return bmp
    }

    private fun loadBestSystemTtfFont(doc: PDDocument): PDFont? {
        val candidates = listOf(
            "/system/fonts/Roboto-Regular.ttf",
            "/system/fonts/NotoSans-Regular.ttf",
            "/system/fonts/DroidSans.ttf"
        )
        for (path in candidates) {
            val f = File(path)
            if (f.exists() && f.canRead()) {
                try {
                    return PDType0Font.load(doc, f)
                } catch (_: Exception) {
                }
            }
        }
        return null
    }

    private fun sanitizeWinAnsi(s: String): String {
        val sb = StringBuilder(s.length)
        for (ch in s) {
            sb.append(if (ch.code in 32..255 && ch.code != 127) ch else ' ')
        }
        return sb.toString()
    }

    private data class Quad(val a: Float, val b: Float, val c: Float, val d: Float)

    private fun pdfRectToVisualNorm(
        pdfX: Float,
        pdfY: Float,
        pdfW: Float,
        pdfH: Float,
        box: PDRectangle,
        rotationDeg: Int
    ): Quad {
        val bw = box.width.coerceAtLeast(1f)
        val bh = box.height.coerceAtLeast(1f)
        val rx = (pdfX - box.lowerLeftX) / bw
        val ryFromBottom = (pdfY - box.lowerLeftY) / bh
        val rw = (pdfW / bw).coerceIn(0.01f, 1f)
        val rh = (pdfH / bh).coerceIn(0.01f, 1f)
        val rot = ((rotationDeg % 360) + 360) % 360
        return when (rot) {
            90 -> Quad(
                ryFromBottom.coerceIn(0f, 0.98f),
                rx.coerceIn(0f, 0.98f),
                rh,
                rw
            )
            180 -> Quad(
                (1f - rx - rw).coerceIn(0f, 0.98f),
                ryFromBottom.coerceIn(0f, 0.98f),
                rw,
                rh
            )
            270 -> Quad(
                (1f - ryFromBottom - rh).coerceIn(0f, 0.98f),
                (1f - rx - rw).coerceIn(0f, 0.98f),
                rh,
                rw
            )
            else -> Quad(
                rx.coerceIn(0f, 0.98f),
                (1f - ryFromBottom - rh).coerceIn(0f, 0.98f),
                rw,
                rh
            )
        }
    }

    private fun savePdDocumentToDownloads(context: Context, doc: PDDocument, fileName: String): Uri? {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/StudentKit_PDFs")
                }
                val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    doc.save(out)
                }
                uri
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "StudentKit_PDFs")
                if (!dir.exists()) dir.mkdirs()
                val outFile = File(dir, fileName)
                outFile.outputStream().use { out -> doc.save(out) }
                Uri.fromFile(outFile)
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
