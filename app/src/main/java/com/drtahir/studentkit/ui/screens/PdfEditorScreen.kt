package com.drtahir.studentkit.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drtahir.studentkit.data.PdfEditorEngine
import com.drtahir.studentkit.data.PdfEditorEngine.AcroFieldType
import com.drtahir.studentkit.data.PdfEditorEngine.AcroFormFieldModel
import com.drtahir.studentkit.data.PdfEditorEngine.BlankPageStyle
import com.drtahir.studentkit.data.PdfEditorEngine.EditorPageSlot
import com.drtahir.studentkit.data.PdfEditorEngine.EditorShapeType
import com.drtahir.studentkit.data.PdfEditorEngine.EditorToolMode
import com.drtahir.studentkit.data.PdfEditorEngine.ExtractedWordBox
import com.drtahir.studentkit.data.PdfEditorEngine.MarkStyle
import com.drtahir.studentkit.data.PdfEditorEngine.PageSourceType
import com.drtahir.studentkit.data.PdfEditorEngine.PdfEditorElement
import com.drtahir.studentkit.data.PdfEditorEngine.PdfSearchMatch
import com.drtahir.studentkit.viewmodel.Screen
import com.drtahir.studentkit.viewmodel.StudentKitViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val EDITOR_PALETTE = listOf(
    "Ink Black" to AndroidColor.parseColor("#0F172A"),
    "Royal Navy" to AndroidColor.parseColor("#1D4ED8"),
    "Crimson" to AndroidColor.parseColor("#DC2626"),
    "Emerald" to AndroidColor.parseColor("#059669"),
    "Highlight Gold" to AndroidColor.parseColor("#FACC15"),
    "Cyan" to AndroidColor.parseColor("#06B6D4"),
    "Pure White" to AndroidColor.parseColor("#FFFFFF")
)

private data class PdfEditorSnapshot(
    val elements: List<PdfEditorElement>,
    val pageSlots: List<EditorPageSlot>,
    val currentSlotIdx: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfEditorScreen(viewModel: StudentKitViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Document State
    var sourceUri by remember { mutableStateOf<Uri?>(null) }
    var docDisplayName by remember { mutableStateOf("Untitled_Document.pdf") }
    var sourcePassword by remember { mutableStateOf<String?>(null) }
    var pageSlots by remember { mutableStateOf<List<EditorPageSlot>>(emptyList()) }
    var currentSlotIdx by remember { mutableIntStateOf(0) }
    var hasTextLayer by remember { mutableStateOf(false) }

    // Visual Canvas & Overlays
    var currentBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var activeTool by remember { mutableStateOf(EditorToolMode.VIEW_PAN) }
    var activeColorInt by remember { mutableIntStateOf(AndroidColor.parseColor("#1D4ED8")) }
    var activeFontSizePt by remember { mutableFloatStateOf(14f) }
    var activeStrokePt by remember { mutableFloatStateOf(2.8f) }
    var activeBold by remember { mutableStateOf(false) }

    // Undo / Redo Stacks for Document State (Overlays + Pages)
    var elements by remember { mutableStateOf<List<PdfEditorElement>>(emptyList()) }
    var undoStack by remember { mutableStateOf<List<PdfEditorSnapshot>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<PdfEditorSnapshot>>(emptyList()) }
    var sliderPreSnapshot by remember { mutableStateOf<PdfEditorSnapshot?>(null) }
    var selectedElementId by remember { mutableStateOf<String?>(null) }

    // Active drag drawing buffer (Pen / Highlight / Rect / Circle / Line / Arrow / White-Out / Redact)
    var liveInkPoints by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var liveDragBox by remember { mutableStateOf<Pair<Pair<Float, Float>, Pair<Float, Float>>?>(null) }

    // Vector Text Selection & Search State
    val wordsCache = remember { mutableStateMapOf<Int, List<ExtractedWordBox>>() }
    var selectedWordBox by remember { mutableStateOf<ExtractedWordBox?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showSearchSheet by remember { mutableStateOf(false) }
    var searchMatches by remember { mutableStateOf<List<PdfSearchMatch>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    // AcroForm Interactive Fields State
    val acroFieldsMap = remember { mutableStateMapOf<String, AcroFormFieldModel>() }
    var showAcroFormsSheet by remember { mutableStateOf(false) }
    var editingAcroField by remember { mutableStateOf<AcroFormFieldModel?>(null) }

    // Zoom & Pan State
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }

    // Dialogs & Sheets
    var pendingPasswordUri by remember { mutableStateOf<Uri?>(null) }
    var passwordPromptInput by remember { mutableStateOf("") }
    var showTextDialogAt by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var showWhiteOutTextMode by remember { mutableStateOf(false) }
    var editingExistingTextEl by remember { mutableStateOf<PdfEditorElement.TextElement?>(null) }
    var textInputDraft by remember { mutableStateOf("") }
    var pendingSigPos by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    var savedSignatureStrokes by remember { mutableStateOf<List<List<Pair<Float, Float>>>>(emptyList()) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var showPageOrganizer by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }

    // Progress & Export Results
    var isBusy by remember { mutableStateOf(false) }
    var busyMessage by remember { mutableStateOf("") }
    var busyProgress by remember { mutableFloatStateOf(0f) }
    var exportedPdfUri by remember { mutableStateOf<Uri?>(null) }

    fun pushUndoSnapshot(prevSnap: PdfEditorSnapshot) {
        undoStack = (undoStack + listOf(prevSnap)).takeLast(50)
        redoStack = emptyList()
    }

    fun pushElementsMutation(next: List<PdfEditorElement>) {
        pushUndoSnapshot(PdfEditorSnapshot(elements, pageSlots, currentSlotIdx))
        elements = next
    }

    fun pushDocumentMutation(
        nextSlots: List<EditorPageSlot>,
        nextElements: List<PdfEditorElement>,
        nextSlotIdx: Int
    ) {
        pushUndoSnapshot(PdfEditorSnapshot(elements, pageSlots, currentSlotIdx))
        pageSlots = nextSlots
        elements = nextElements
        currentSlotIdx = nextSlotIdx.coerceIn(0, (nextSlots.size - 1).coerceAtLeast(0))
    }

    fun performUndo() {
        if (undoStack.isNotEmpty()) {
            val prev = undoStack.last()
            redoStack = (redoStack + listOf(PdfEditorSnapshot(elements, pageSlots, currentSlotIdx))).takeLast(50)
            elements = prev.elements
            pageSlots = prev.pageSlots
            currentSlotIdx = prev.currentSlotIdx.coerceIn(0, (prev.pageSlots.size - 1).coerceAtLeast(0))
            undoStack = undoStack.dropLast(1)
            selectedElementId = null
            wordsCache.clear()
        }
    }

    fun performRedo() {
        if (redoStack.isNotEmpty()) {
            val next = redoStack.last()
            undoStack = (undoStack + listOf(PdfEditorSnapshot(elements, pageSlots, currentSlotIdx))).takeLast(50)
            elements = next.elements
            pageSlots = next.pageSlots
            currentSlotIdx = next.currentSlotIdx.coerceIn(0, (next.pageSlots.size - 1).coerceAtLeast(0))
            redoStack = redoStack.dropLast(1)
            selectedElementId = null
            wordsCache.clear()
        }
    }

    fun openPdfIntoEditor(uri: Uri, pwd: String? = null) {
        scope.launch {
            isBusy = true
            busyMessage = "Inspecting vector PDF & AcroForms..."
            busyProgress = 0.25f
            val res = PdfEditorEngine.inspectPdf(context, uri, pwd)
            isBusy = false
            if (res.requiresPassword) {
                pendingPasswordUri = uri
                Toast.makeText(context, res.errorMessage ?: "Enter password to unlock PDF", Toast.LENGTH_SHORT).show()
                return@launch
            }
            if (res.errorMessage != null || res.pageSlots.isEmpty()) {
                Toast.makeText(context, res.errorMessage ?: "Could not open PDF", Toast.LENGTH_LONG).show()
                return@launch
            }
            sourceUri = uri
            sourcePassword = pwd
            docDisplayName = parsePdfEditorFileName(context, uri)
            pageSlots = res.pageSlots
            currentSlotIdx = 0
            hasTextLayer = res.hasTextLayer
            elements = emptyList()
            undoStack = emptyList()
            redoStack = emptyList()
            selectedElementId = null
            wordsCache.clear()
            acroFieldsMap.clear()
            res.acroFields.forEach { acroFieldsMap[it.qualifiedName] = it }
            zoomScale = 1f
            panOffsetX = 0f
            panOffsetY = 0f
            exportedPdfUri = null
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            openPdfIntoEditor(uri)
        }
    }

    val insertPdfPagesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                isBusy = true
                busyMessage = "Reading external PDF pages..."
                val res = PdfEditorEngine.inspectPdf(context, uri)
                isBusy = false
                if (res.pageSlots.isNotEmpty()) {
                    pushDocumentMutation(pageSlots + res.pageSlots, elements, currentSlotIdx)
                    Toast.makeText(context, "Appended ${res.pageSlots.size} page(s)", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, res.errorMessage ?: "Could not read external PDF", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val insertImageStampPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = try {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } catch (_: Exception) {
                    null
                }
                withContext(Dispatchers.Main) {
                    if (bmp != null) {
                        val ratio = bmp.height.toFloat() / bmp.width.coerceAtLeast(1)
                        val nw = 0.30f
                        val nh = (nw * ratio * 0.72f).coerceIn(0.06f, 0.45f)
                        val newEl = PdfEditorElement.ImageOrSigElement(
                            pageIndex = currentSlotIdx,
                            xNorm = 0.32f,
                            yNorm = 0.35f,
                            widthNorm = nw,
                            heightNorm = nh,
                            bitmap = bmp
                        )
                        pushElementsMutation(elements + newEl)
                        selectedElementId = newEl.id
                        activeTool = EditorToolMode.VIEW_PAN
                        Toast.makeText(context, "Image placed — drag to move, 2-finger pinch or drag corner to resize", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    val insertImagePagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val bmp = try {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                } catch (_: Exception) {
                    null
                }
                withContext(Dispatchers.Main) {
                    if (bmp != null) {
                        val newSlot = EditorPageSlot(
                            sourceType = PageSourceType.IMAGE_PAGE,
                            imageBitmap = bmp,
                            label = "Image Page"
                        )
                        pushDocumentMutation(pageSlots + newSlot, elements, currentSlotIdx)
                        Toast.makeText(context, "Added image page at end", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    // Render active page bitmap & extract vector words whenever currentSlotIdx / slot changes
    val currentSlot = pageSlots.getOrNull(currentSlotIdx)
    LaunchedEffect(currentSlot?.id, currentSlot?.extraRotationDeg, currentSlot?.blankStyle, currentSlot?.sourcePageIndex) {
        val slot = currentSlot
        if (slot == null) {
            currentBitmap = null
            return@LaunchedEffect
        }
        selectedWordBox = null
        currentBitmap = PdfEditorEngine.renderSlotBitmap(context, slot, maxDim = 1350)

        if (slot.sourceType == PageSourceType.PDF_PAGE && slot.sourceUri != null && !wordsCache.containsKey(currentSlotIdx)) {
            val words = PdfEditorEngine.extractWordsForPage(context, slot.sourceUri, slot.sourcePageIndex, sourcePassword)
            wordsCache[currentSlotIdx] = words
        }
    }

    // Password prompt for encrypted PDFs
    if (pendingPasswordUri != null) {
        AlertDialog(
            onDismissRequest = { pendingPasswordUri = null; passwordPromptInput = "" },
            title = { Text("Unlock Encrypted PDF", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This PDF requires a password to open and edit.", fontSize = 12.sp)
                    OutlinedTextField(
                        value = passwordPromptInput,
                        onValueChange = { passwordPromptInput = it },
                        label = { Text("PDF Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val u = pendingPasswordUri
                    val p = passwordPromptInput
                    pendingPasswordUri = null
                    passwordPromptInput = ""
                    if (u != null) openPdfIntoEditor(u, p)
                }) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { pendingPasswordUri = null; passwordPromptInput = "" }) { Text("Cancel") }
            }
        )
    }

    // Add / Edit Text Box Dialog
    if (showTextDialogAt != null || editingExistingTextEl != null) {
        val editingEl = editingExistingTextEl
        AlertDialog(
            onDismissRequest = {
                showTextDialogAt = null
                editingExistingTextEl = null
                textInputDraft = ""
            },
            title = {
                Text(
                    text = if (editingEl != null) "Edit Text Box"
                    else if (showWhiteOutTextMode) "White-Out & Replace Text"
                    else "Add Vector Text",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = textInputDraft,
                        onValueChange = { textInputDraft = it },
                        label = { Text("Text Content (Multi-line supported)") },
                        minLines = 2,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = activeBold,
                            onClick = { activeBold = !activeBold },
                            label = { Text("Bold", fontWeight = FontWeight.Bold) }
                        )
                        Text("Size: ${activeFontSizePt.toInt()} pt", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = activeFontSizePt,
                        onValueChange = { activeFontSizePt = it },
                        valueRange = 9f..36f,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = textInputDraft.isNotBlank(),
                    onClick = {
                        if (editingEl != null) {
                            val updated = elements.map { el ->
                                if (el.id == editingEl.id && el is PdfEditorElement.TextElement) {
                                    el.copy(
                                        text = textInputDraft,
                                        fontSizePt = activeFontSizePt,
                                        colorInt = activeColorInt,
                                        isBold = activeBold
                                    )
                                } else el
                            }
                            pushElementsMutation(updated)
                        } else if (showTextDialogAt != null) {
                            val pos = showTextDialogAt!!
                            val newTextEl = PdfEditorElement.TextElement(
                                pageIndex = currentSlotIdx,
                                xNorm = pos.first.coerceIn(0.02f, 0.85f),
                                yNorm = pos.second.coerceIn(0.02f, 0.92f),
                                text = textInputDraft,
                                fontSizePt = activeFontSizePt,
                                colorInt = if (activeColorInt == AndroidColor.WHITE) AndroidColor.BLACK else activeColorInt,
                                isBold = activeBold,
                                bgColorInt = if (showWhiteOutTextMode) AndroidColor.WHITE else null
                            )
                            pushElementsMutation(elements + newTextEl)
                            selectedElementId = newElIdOrNull(newTextEl)
                        }
                        showTextDialogAt = null
                        editingExistingTextEl = null
                        textInputDraft = ""
                    }
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTextDialogAt = null
                    editingExistingTextEl = null
                    textInputDraft = ""
                }) { Text("Cancel") }
            }
        )
    }

    // Inline AcroForm Field Edit Dialog
    if (editingAcroField != null) {
        val field = editingAcroField!!
        var draftVal by remember(field.qualifiedName) { mutableStateOf(field.value) }
        var draftCheck by remember(field.qualifiedName) { mutableStateOf(field.isChecked) }

        AlertDialog(
            onDismissRequest = { editingAcroField = null },
            title = { Text(field.label, fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (field.fieldType) {
                        AcroFieldType.CHECKBOX -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { draftCheck = !draftCheck }
                                    .padding(vertical = 8.dp)
                            ) {
                                Checkbox(checked = draftCheck, onCheckedChange = { draftCheck = it })
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (draftCheck) "Checked (Yes)" else "Unchecked (Off)")
                            }
                        }
                        AcroFieldType.RADIO, AcroFieldType.CHOICE -> {
                            if (field.options.isNotEmpty()) {
                                Column(modifier = Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState())) {
                                    field.options.forEach { opt ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { draftVal = opt }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            RadioButton(selected = draftVal == opt, onClick = { draftVal = opt })
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(opt, fontSize = 13.sp)
                                        }
                                    }
                                }
                            } else {
                                OutlinedTextField(
                                    value = draftVal,
                                    onValueChange = { draftVal = it },
                                    label = { Text("Selected Option") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        AcroFieldType.TEXT -> {
                            OutlinedTextField(
                                value = draftVal,
                                onValueChange = { draftVal = it },
                                label = { Text("Form Field Value") },
                                minLines = 1,
                                maxLines = 4,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    acroFieldsMap[field.qualifiedName] = field.copy(
                        value = if (field.fieldType == AcroFieldType.CHECKBOX) (if (draftCheck) "Yes" else "Off") else draftVal,
                        isChecked = draftCheck
                    )
                    editingAcroField = null
                }) { Text("Save Field") }
            },
            dismissButton = {
                TextButton(onClick = { editingAcroField = null }) { Text("Cancel") }
            }
        )
    }

    // Draw Signature Pad Dialog
    if (showSignaturePad) {
        PdfEditorSignaturePadDialog(
            inkColorInt = if (activeColorInt == AndroidColor.WHITE) AndroidColor.parseColor("#0F172A") else activeColorInt,
            onSave = { strokes ->
                savedSignatureStrokes = strokes
                val pos = pendingSigPos ?: (0.35f to 0.72f)
                val sigEl = PdfEditorElement.ImageOrSigElement(
                    pageIndex = currentSlotIdx,
                    xNorm = pos.first.coerceIn(0.05f, 0.72f),
                    yNorm = pos.second.coerceIn(0.05f, 0.85f),
                    widthNorm = 0.28f,
                    heightNorm = 0.11f,
                    strokes = strokes,
                    inkColorInt = if (activeColorInt == AndroidColor.WHITE) AndroidColor.parseColor("#0F172A") else activeColorInt
                )
                pushElementsMutation(elements + sigEl)
                selectedElementId = sigEl.id
                activeTool = EditorToolMode.VIEW_PAN
                pendingSigPos = null
                showSignaturePad = false
            },
            onDismiss = {
                pendingSigPos = null
                showSignaturePad = false
            }
        )
    }

    // AcroForm List Sheet Dialog
    if (showAcroFormsSheet) {
        Dialog(
            onDismissRequest = { showAcroFormsSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.84f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Interactive PDF Form Fields", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("${acroFieldsMap.size} fillable AcroForm fields detected", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        IconButton(onClick = { showAcroFormsSheet = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    if (acroFieldsMap.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                "No interactive AcroForm fields found in this PDF.\nUse Text Box or Checkmark tools to fill flat/scanned forms.",
                                textAlign = TextAlign.Center,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(acroFieldsMap.values.toList(), key = { it.qualifiedName }) { fld ->
                                OutlinedCard(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            currentSlotIdx = fld.pageIndex.coerceIn(0, (pageSlots.size - 1).coerceAtLeast(0))
                                            editingAcroField = fld
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(fld.label, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                            Text(
                                                "Page ${fld.pageIndex + 1} • ${fld.fieldType.name} • Value: ${fld.value.ifBlank { "(empty)" }}",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Icon(Icons.Default.Edit, contentDescription = "Edit Field", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Text Search Sheet Dialog
    if (showSearchSheet) {
        Dialog(
            onDismissRequest = { showSearchSheet = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.75f),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Search PDF Text", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        IconButton(onClick = { showSearchSheet = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Search word or phrase...") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = sourceUri != null && searchQuery.isNotBlank() && !isSearching,
                            onClick = {
                                val u = sourceUri ?: return@Button
                                scope.launch {
                                    isSearching = true
                                    searchMatches = PdfEditorEngine.searchPdfText(context, u, searchQuery, sourcePassword)
                                    isSearching = false
                                }
                            }
                        ) {
                            Text(if (isSearching) "..." else "Find")
                        }
                    }
                    if (isSearching) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        items(searchMatches) { match ->
                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val targetSlot = pageSlots.indexOfFirst {
                                            it.sourceType == PageSourceType.PDF_PAGE && it.sourcePageIndex == match.pageIndex
                                        }
                                        if (targetSlot >= 0) {
                                            currentSlotIdx = targetSlot
                                            wordsCache[targetSlot] = wordsCache[targetSlot].orEmpty()
                                        }
                                        showSearchSheet = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text("Page ${match.pageIndex + 1} (${match.boxes.size} hit(s))", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(match.snippet, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Page Organizer Modal Dialog
    if (showPageOrganizer) {
        PdfEditorPageOrganizerDialog(
            context = context,
            pageSlots = pageSlots,
            currentSlotIdx = currentSlotIdx,
            onSelectPage = { idx ->
                currentSlotIdx = idx
                showPageOrganizer = false
            },
            onMoveSlot = { fromIdx, toIdx ->
                if (fromIdx in pageSlots.indices && toIdx in pageSlots.indices && fromIdx != toIdx) {
                    val mutable = pageSlots.toMutableList()
                    val moved = mutable.removeAt(fromIdx)
                    mutable.add(toIdx, moved)
                    // Remap overlays cleanly
                    val nextEls = elements.map { el ->
                        val np = when (el.pageIndex) {
                            fromIdx -> toIdx
                            in (min(fromIdx, toIdx)..max(fromIdx, toIdx)) -> {
                                if (fromIdx < toIdx) el.pageIndex - 1 else el.pageIndex + 1
                            }
                            else -> el.pageIndex
                        }
                        remapElementPage(el, np)
                    }
                    wordsCache.clear()
                    pushDocumentMutation(mutable, nextEls, toIdx)
                }
            },
            onRotateSlot = { idx ->
                val nextSlots = pageSlots.mapIndexed { i, slot ->
                    if (i == idx) slot.copy(extraRotationDeg = (slot.extraRotationDeg + 90) % 360) else slot
                }
                pushDocumentMutation(nextSlots, elements, currentSlotIdx)
            },
            onDuplicateSlot = { idx ->
                val orig = pageSlots.getOrNull(idx) ?: return@PdfEditorPageOrganizerDialog
                val copySlot = orig.copy(id = UUID.randomUUID().toString(), label = "${orig.label} (Copy)")
                val mutable = pageSlots.toMutableList()
                mutable.add(idx + 1, copySlot)
                val nextEls = elements.map { el ->
                    if (el.pageIndex > idx) remapElementPage(el, el.pageIndex + 1) else el
                }
                wordsCache.clear()
                pushDocumentMutation(mutable, nextEls, currentSlotIdx)
            },
            onDeleteSlot = { idx ->
                if (pageSlots.size > 1) {
                    val nextSlots = pageSlots.filterIndexed { i, _ -> i != idx }
                    val nextEls = elements.filterNot { it.pageIndex == idx }.map { el ->
                        if (el.pageIndex > idx) remapElementPage(el, el.pageIndex - 1) else el
                    }
                    wordsCache.clear()
                    pushDocumentMutation(nextSlots, nextEls, currentSlotIdx.coerceIn(0, nextSlots.lastIndex))
                }
            },
            onInsertBlank = { style ->
                val newSlot = EditorPageSlot(
                    sourceType = PageSourceType.BLANK_PAGE,
                    blankStyle = style,
                    label = style.label
                )
                val insertAt = if (pageSlots.isEmpty()) 0 else (currentSlotIdx + 1).coerceAtMost(pageSlots.size)
                val mutable = pageSlots.toMutableList()
                mutable.add(insertAt, newSlot)
                val nextEls = elements.map { el ->
                    if (el.pageIndex >= insertAt) remapElementPage(el, el.pageIndex + 1) else el
                }
                pushDocumentMutation(mutable, nextEls, insertAt)
            },
            onImportExternalPdf = { insertPdfPagesPicker.launch(arrayOf("application/pdf")) },
            onImportImagePage = { insertImagePagePicker.launch("image/*") },
            onDismiss = { showPageOrganizer = false }
        )
    }

    // Export Vector PDF Dialog
    if (showExportDialog) {
        var outFileName by remember { mutableStateOf("Edited_${docDisplayName.substringBeforeLast(".")}") }
        var flattenForms by remember { mutableStateOf(false) }
        var enablePwd by remember { mutableStateOf(false) }
        var exportPwd by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { if (!isBusy) showExportDialog = false },
            title = { Text("Export Edited Vector PDF", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = outFileName,
                        onValueChange = { outFileName = it },
                        label = { Text("Output File Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { flattenForms = !flattenForms }
                    ) {
                        Checkbox(checked = flattenForms, onCheckedChange = { flattenForms = it })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Flatten AcroForm fields permanently", fontSize = 12.sp)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { enablePwd = !enablePwd }
                    ) {
                        Checkbox(checked = enablePwd, onCheckedChange = { enablePwd = it })
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Protect with 128-bit Password", fontSize = 12.sp)
                    }
                    if (enablePwd) {
                        OutlinedTextField(
                            value = exportPwd,
                            onValueChange = { exportPwd = it },
                            label = { Text("Encryption Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text(
                        "Preserves original selectable vector text, fonts, page order & edits cleanly.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = !isBusy && (!enablePwd || exportPwd.isNotBlank()),
                    onClick = {
                        showExportDialog = false
                        scope.launch {
                            isBusy = true
                            busyProgress = 0.05f
                            busyMessage = "Preparing vector PDF..."
                            val saved = PdfEditorEngine.exportEditedVectorPdf(
                                context = context,
                                outputFileName = outFileName,
                                pageSlots = pageSlots,
                                elements = elements,
                                acroFormUpdates = acroFieldsMap.toMap(),
                                flattenForms = flattenForms,
                                sourcePassword = sourcePassword,
                                encryptPassword = if (enablePwd) exportPwd else null
                            ) { p, msg ->
                                busyProgress = p
                                busyMessage = msg
                            }
                            isBusy = false
                            if (saved != null) {
                                exportedPdfUri = saved
                                Toast.makeText(context, "Saved vector PDF to Downloads/StudentKit_PDFs!", Toast.LENGTH_LONG).show()
                            } else {
                                Toast.makeText(context, "Failed to save edited PDF.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) {
                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PDF")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportDialog = false }) { Text("Cancel") }
            }
        )
    }

    // MAIN EDITOR SHELL
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // 1. Compact Studio Top Bar
        Surface(tonalElevation = 3.dp, shadowElevation = 2.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        FilledTonalButton(
                            onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (pageSlots.isEmpty()) "Open PDF" else "Open", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        if (pageSlots.isNotEmpty()) {
                            Text(
                                text = docDisplayName,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            TextButton(
                                onClick = {
                                    pageSlots = listOf(EditorPageSlot(sourceType = PageSourceType.BLANK_PAGE, blankStyle = BlankPageStyle.BLANK, label = "Page 1"))
                                    docDisplayName = "New_Document.pdf"
                                    currentSlotIdx = 0
                                    elements = emptyList()
                                    undoStack = emptyList()
                                    redoStack = emptyList()
                                    acroFieldsMap.clear()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("+ New Blank PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { performUndo() }, enabled = undoStack.isNotEmpty(), modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Undo, contentDescription = "Undo", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { performRedo() }, enabled = redoStack.isNotEmpty(), modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Redo, contentDescription = "Redo", modifier = Modifier.size(18.dp))
                        }
                        if (pageSlots.isNotEmpty()) {
                            IconButton(onClick = { showSearchSheet = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Search, contentDescription = "Search", modifier = Modifier.size(18.dp))
                            }
                            IconButton(onClick = { showPageOrganizer = true }, modifier = Modifier.size(34.dp)) {
                                Icon(Icons.Default.Layers, contentDescription = "Organize Pages", modifier = Modifier.size(18.dp))
                            }
                            Button(
                                onClick = { showExportDialog = true },
                                enabled = !isBusy,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Export", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Secondary status strip: Page Nav + AcroForm Pill + Word Editor shortcut + Exported Banner
                if (pageSlots.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { if (currentSlotIdx > 0) currentSlotIdx-- },
                                enabled = currentSlotIdx > 0,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ArrowBackIos, contentDescription = "Prev", modifier = Modifier.size(13.dp))
                            }
                            Text(
                                text = "Page ${currentSlotIdx + 1} / ${pageSlots.size}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                            IconButton(
                                onClick = { if (currentSlotIdx < pageSlots.lastIndex) currentSlotIdx++ },
                                enabled = currentSlotIdx < pageSlots.lastIndex,
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Default.ArrowForwardIos, contentDescription = "Next", modifier = Modifier.size(13.dp))
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (acroFieldsMap.isNotEmpty()) {
                                AssistChip(
                                    onClick = { showAcroFormsSheet = true },
                                    label = { Text("Forms (${acroFieldsMap.size})", fontSize = 10.sp, fontWeight = FontWeight.Bold) },
                                    leadingIcon = { Icon(Icons.Default.CheckBox, contentDescription = null, modifier = Modifier.size(14.dp)) },
                                    modifier = Modifier.height(26.dp)
                                )
                            }
                            if (zoomScale > 1.05f) {
                                AssistChip(
                                    onClick = { zoomScale = 1f; panOffsetX = 0f; panOffsetY = 0f },
                                    label = { Text("${(zoomScale * 100).toInt()}% Reset", fontSize = 10.sp) },
                                    modifier = Modifier.height(26.dp)
                                )
                            }
                            AssistChip(
                                onClick = { viewModel.navigateTo(Screen.PdfToWord) },
                                label = { Text("PDF→Word", fontSize = 10.sp) },
                                modifier = Modifier.height(26.dp)
                            )
                        }
                    }
                }
            }
        }

        // Exported PDF banner
        if (exportedPdfUri != null) {
            Surface(
                color = Color(0xFFECFDF5),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Saved Vector PDF to Downloads!",
                        color = Color(0xFF065F46),
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = {
                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                setDataAndType(exportedPdfUri, "application/pdf")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            try { context.startActivity(intent) } catch (_: Exception) {}
                        }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Open", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        TextButton(onClick = {
                            val share = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, exportedPdfUri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(share, "Share Edited PDF"))
                        }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                            Text("Share", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (isBusy) {
            LinearProgressIndicator(progress = { busyProgress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
            Text(
                text = busyMessage,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }

        // 2. Central Interactive Canvas Area
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFFE2E8F0)),
            contentAlignment = Alignment.Center
        ) {
            if (pageSlots.isEmpty()) {
                // Welcome Empty Studio State
                ElevatedCard(
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .padding(16.dp),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            Icons.Default.EditNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(56.dp)
                        )
                        Text("PDF Editor Pro (Vector & Forms)", fontWeight = FontWeight.Bold, fontSize = 19.sp, textAlign = TextAlign.Center)
                        Text(
                            "Edit text with vector preservation, fill AcroForm inputs, select & highlight words, draw ink, insert signatures/images, white-out & redact, and organize pages.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { pdfPicker.launch(arrayOf("application/pdf")) }) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Open PDF File")
                            }
                            OutlinedButton(onClick = {
                                pageSlots = listOf(EditorPageSlot(sourceType = PageSourceType.BLANK_PAGE, blankStyle = BlankPageStyle.BLANK, label = "Page 1"))
                                docDisplayName = "New_Document.pdf"
                                currentSlotIdx = 0
                            }) {
                                Text("Create Blank")
                            }
                        }
                    }
                }
            } else if (currentBitmap != null) {
                val bmp = currentBitmap!!
                val pageEls = remember(elements, currentSlotIdx) { elements.filter { it.pageIndex == currentSlotIdx } }
                val pageWords = wordsCache[currentSlotIdx].orEmpty()
                val pageAcroFields = remember(acroFieldsMap.toMap(), currentSlot) {
                    if (currentSlot?.sourceType == PageSourceType.PDF_PAGE) {
                        acroFieldsMap.values.filter { it.pageIndex == currentSlot.sourcePageIndex }
                    } else emptyList()
                }
                val searchMatchBoxesForPage = remember(searchMatches, currentSlot) {
                    if (currentSlot?.sourceType == PageSourceType.PDF_PAGE) {
                        searchMatches.filter { it.pageIndex == currentSlot.sourcePageIndex }.flatMap { it.boxes }
                    } else emptyList()
                }

                val latestTool by rememberUpdatedState(activeTool)
                val latestSelectedId by rememberUpdatedState(selectedElementId)
                val latestElements by rememberUpdatedState(elements)
                val latestCanvasSize by rememberUpdatedState(canvasSize)
                val latestZoom by rememberUpdatedState(zoomScale)

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .graphicsLayer {
                            scaleX = zoomScale
                            scaleY = zoomScale
                            translationX = panOffsetX
                            translationY = panOffsetY
                        }
                        // Two-finger pinch-to-resize selected object OR zoom/pan page when nothing selected
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                var prePinchSnapshot: List<PdfEditorElement>? = null
                                var didPinchObject = false
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.size >= 2) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val selId = latestSelectedId
                                        if (selId != null && latestCanvasSize.width > 0 && latestCanvasSize.height > 0) {
                                            if (prePinchSnapshot == null) {
                                                prePinchSnapshot = latestElements
                                            }
                                            didPinchObject = true
                                            val panDx = panChange.x / (latestCanvasSize.width * latestZoom.coerceAtLeast(1f))
                                            val panDy = panChange.y / (latestCanvasSize.height * latestZoom.coerceAtLeast(1f))
                                            elements = latestElements.map { el ->
                                                if (el.id == selId) scaleElementCentered(el, zoomChange, panDx, panDy) else el
                                            }
                                        } else {
                                            val newScale = (zoomScale * zoomChange).coerceIn(1f, 4f)
                                            zoomScale = newScale
                                            if (newScale > 1.02f) {
                                                panOffsetX = (panOffsetX + panChange.x).coerceIn(-900f, 900f)
                                                panOffsetY = (panOffsetY + panChange.y).coerceIn(-1200f, 1200f)
                                            } else {
                                                zoomScale = 1f
                                                panOffsetX = 0f
                                                panOffsetY = 0f
                                            }
                                        }
                                        event.changes.forEach { it.consume() }
                                    } else if (event.changes.size == 1 && latestTool == EditorToolMode.VIEW_PAN && latestZoom > 1.05f && latestSelectedId == null) {
                                        val c = event.changes.first()
                                        val delta = c.position - c.previousPosition
                                        panOffsetX = (panOffsetX + delta.x).coerceIn(-900f, 900f)
                                        panOffsetY = (panOffsetY + delta.y).coerceIn(-1200f, 1200f)
                                    }
                                } while (event.changes.any { it.pressed })

                                if (didPinchObject && prePinchSnapshot != null && prePinchSnapshot != latestElements) {
                                    pushUndoSnapshot(PdfEditorSnapshot(prePinchSnapshot, pageSlots, currentSlotIdx))
                                }
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    val aspect = bmp.width.toFloat() / bmp.height.coerceAtLeast(1).toFloat()
                    Box(
                        modifier = Modifier
                            .aspectRatio(aspect)
                            .fillMaxSize()
                            .background(Color.White)
                            .border(1.dp, Color(0xFF94A3B8))
                            .onSizeChanged { canvasSize = it }
                            // Tap interaction depending on activeTool
                            .pointerInput(activeTool, currentSlotIdx, canvasSize, activeColorInt, pageWords, pageAcroFields, elements) {
                                detectTapGestures { offset ->
                                    if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                                    val xN = (offset.x / canvasSize.width).coerceIn(0f, 1f)
                                    val yN = (offset.y / canvasSize.height).coerceIn(0f, 1f)

                                    when (activeTool) {
                                        EditorToolMode.VIEW_PAN -> {
                                            // 1. Check if tapped an AcroForm widget
                                            val hitField = pageAcroFields.firstOrNull { f ->
                                                xN in f.xNorm..(f.xNorm + f.widthNorm) && yN in f.yNorm..(f.yNorm + f.heightNorm)
                                            }
                                            if (hitField != null) {
                                                editingAcroField = hitField
                                                return@detectTapGestures
                                            }
                                            // 2. Check if tapped an existing overlay element
                                            val hitEl = pageEls.lastOrNull { el ->
                                                val (bx, by, bw, bh) = elementBounds(el)
                                                xN in (bx - 0.02f)..(bx + bw + 0.02f) && yN in (by - 0.02f)..(by + bh + 0.02f)
                                            }
                                            selectedElementId = hitEl?.id
                                        }

                                        EditorToolMode.TEXT_SELECT -> {
                                            val hitWord = pageWords.firstOrNull { w ->
                                                xN in (w.xNorm - 0.01f)..(w.xNorm + w.widthNorm + 0.01f) &&
                                                    yN in (w.yNorm - 0.01f)..(w.yNorm + w.heightNorm + 0.01f)
                                            }
                                            selectedWordBox = hitWord
                                            if (hitWord == null) {
                                                Toast.makeText(context, "No selectable vector word at this spot", Toast.LENGTH_SHORT).show()
                                            }
                                        }

                                        EditorToolMode.ADD_TEXT -> {
                                            showWhiteOutTextMode = false
                                            textInputDraft = ""
                                            showTextDialogAt = xN to yN
                                        }

                                        EditorToolMode.WHITE_OUT_REPLACE -> {
                                            showWhiteOutTextMode = true
                                            textInputDraft = ""
                                            showTextDialogAt = xN to yN
                                        }

                                        EditorToolMode.CHECKMARK, EditorToolMode.CROSSMARK -> {
                                            val st = if (activeTool == EditorToolMode.CHECKMARK) EditorShapeType.CHECKMARK else EditorShapeType.CROSSMARK
                                            val el = PdfEditorElement.ShapeElement(
                                                pageIndex = currentSlotIdx,
                                                shapeType = st,
                                                xNorm = (xN - 0.025f).coerceIn(0f, 0.94f),
                                                yNorm = (yN - 0.025f).coerceIn(0f, 0.94f),
                                                widthNorm = 0.05f,
                                                heightNorm = 0.05f,
                                                colorInt = if (activeColorInt == AndroidColor.WHITE) AndroidColor.parseColor("#059669") else activeColorInt,
                                                strokeWidthPt = activeStrokePt
                                            )
                                            pushElementsMutation(elements + el)
                                            selectedElementId = el.id
                                        }

                                        EditorToolMode.SIGNATURE -> {
                                            if (savedSignatureStrokes.isEmpty()) {
                                                pendingSigPos = xN to yN
                                                showSignaturePad = true
                                            } else {
                                                val sigEl = PdfEditorElement.ImageOrSigElement(
                                                    pageIndex = currentSlotIdx,
                                                    xNorm = (xN - 0.14f).coerceIn(0.02f, 0.70f),
                                                    yNorm = (yN - 0.05f).coerceIn(0.02f, 0.85f),
                                                    widthNorm = 0.28f,
                                                    heightNorm = 0.11f,
                                                    strokes = savedSignatureStrokes,
                                                    inkColorInt = if (activeColorInt == AndroidColor.WHITE) AndroidColor.parseColor("#0F172A") else activeColorInt
                                                )
                                                pushElementsMutation(elements + sigEl)
                                                selectedElementId = sigEl.id
                                            }
                                        }

                                        EditorToolMode.IMAGE_STAMP -> {
                                            insertImageStampPicker.launch("image/*")
                                        }

                                        else -> Unit
                                    }
                                }
                            }
                            // Drag gesture for Ink, Highlighter, Box Shapes, Redaction, corner resize handle, and moving selected element
                            .pointerInput(currentSlotIdx) {
                                var dragStartNorm: Pair<Float, Float>? = null
                                var dragLatestNorm: Pair<Float, Float>? = null
                                var preDragSnapshot: List<PdfEditorElement>? = null
                                var draggingCornerResize = false

                                detectDragGestures(
                                    onDragStart = { startOffset ->
                                        val sz = latestCanvasSize
                                        if (sz.width <= 0 || sz.height <= 0) return@detectDragGestures
                                        val sx = (startOffset.x / sz.width).coerceIn(0f, 1f)
                                        val sy = (startOffset.y / sz.height).coerceIn(0f, 1f)
                                        dragStartNorm = sx to sy
                                        dragLatestNorm = sx to sy
                                        draggingCornerResize = false
                                        preDragSnapshot = null

                                        val selId = latestSelectedId
                                        val selObj = if (selId != null) latestElements.firstOrNull { it.id == selId } else null
                                        if (selObj != null && latestTool == EditorToolMode.VIEW_PAN) {
                                            val b = elementBounds(selObj)
                                            val handleX = b.x + b.w
                                            val handleY = b.y + b.h
                                            if (abs(sx - handleX) <= 0.065f && abs(sy - handleY) <= 0.065f) {
                                                draggingCornerResize = true
                                                preDragSnapshot = latestElements
                                                return@detectDragGestures
                                            }
                                            preDragSnapshot = latestElements
                                            return@detectDragGestures
                                        }

                                        val toolNow = latestTool
                                        val isDrawTool = toolNow in setOf(
                                            EditorToolMode.PEN_INK,
                                            EditorToolMode.HIGHLIGHT,
                                            EditorToolMode.UNDERLINE,
                                            EditorToolMode.STRIKEOUT,
                                            EditorToolMode.SHAPE_RECT,
                                            EditorToolMode.SHAPE_CIRCLE,
                                            EditorToolMode.SHAPE_LINE,
                                            EditorToolMode.SHAPE_ARROW,
                                            EditorToolMode.BLACK_REDACT,
                                            EditorToolMode.WHITE_OUT_REPLACE
                                        )
                                        if (!isDrawTool) return@detectDragGestures

                                        if (toolNow == EditorToolMode.PEN_INK) {
                                            liveInkPoints = listOf(sx to sy)
                                        } else {
                                            liveDragBox = (sx to sy) to (sx to sy)
                                        }
                                    },
                                    onDrag = { change, dragAmount ->
                                        val sz = latestCanvasSize
                                        if (sz.width <= 0 || sz.height <= 0) return@detectDragGestures
                                        val toolNow = latestTool
                                        val selId = latestSelectedId
                                        val isDrawTool = toolNow in setOf(
                                            EditorToolMode.PEN_INK,
                                            EditorToolMode.HIGHLIGHT,
                                            EditorToolMode.UNDERLINE,
                                            EditorToolMode.STRIKEOUT,
                                            EditorToolMode.SHAPE_RECT,
                                            EditorToolMode.SHAPE_CIRCLE,
                                            EditorToolMode.SHAPE_LINE,
                                            EditorToolMode.SHAPE_ARROW,
                                            EditorToolMode.BLACK_REDACT,
                                            EditorToolMode.WHITE_OUT_REPLACE
                                        )
                                        if (!isDrawTool && !(toolNow == EditorToolMode.VIEW_PAN && selId != null)) return@detectDragGestures

                                        change.consume()
                                        val dx = dragAmount.x / sz.width
                                        val dy = dragAmount.y / sz.height
                                        val cx = (change.position.x / sz.width).coerceIn(0f, 1f)
                                        val cy = (change.position.y / sz.height).coerceIn(0f, 1f)
                                        dragLatestNorm = cx to cy

                                        if (toolNow == EditorToolMode.VIEW_PAN && selId != null) {
                                            elements = latestElements.map { el ->
                                                if (el.id == selId) {
                                                    if (draggingCornerResize) resizeElementByCorner(el, cx, cy, dx, dy)
                                                    else moveElementBy(el, dx, dy)
                                                } else el
                                            }
                                        } else if (toolNow == EditorToolMode.PEN_INK) {
                                            liveInkPoints = liveInkPoints + (cx to cy)
                                        } else if (isDrawTool && dragStartNorm != null) {
                                            liveDragBox = dragStartNorm!! to (cx to cy)
                                        }
                                    },
                                    onDragEnd = {
                                        val toolNow = latestTool
                                        val snap = preDragSnapshot
                                        if (toolNow == EditorToolMode.VIEW_PAN && snap != null && snap != latestElements) {
                                            pushUndoSnapshot(PdfEditorSnapshot(snap, pageSlots, currentSlotIdx))
                                        } else if (toolNow == EditorToolMode.PEN_INK && liveInkPoints.size >= 2) {
                                            val el = PdfEditorElement.InkPathElement(
                                                pageIndex = currentSlotIdx,
                                                points = liveInkPoints,
                                                colorInt = activeColorInt,
                                                strokeWidthPt = activeStrokePt,
                                                alpha = 1f
                                            )
                                            pushElementsMutation(latestElements + el)
                                        } else if (dragStartNorm != null && dragLatestNorm != null && liveDragBox != null) {
                                            val (x1, y1) = dragStartNorm!!
                                            val (x2, y2) = dragLatestNorm!!
                                            val nx = min(x1, x2)
                                            val ny = min(y1, y2)
                                            val nw = abs(x2 - x1).coerceAtLeast(0.03f)
                                            val nh = abs(y2 - y1).coerceAtLeast(0.025f)

                                            val newEl: PdfEditorElement? = when (toolNow) {
                                                EditorToolMode.HIGHLIGHT -> PdfEditorElement.MarkRectElement(
                                                    pageIndex = currentSlotIdx, style = MarkStyle.HIGHLIGHT,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, alpha = 0.35f
                                                )
                                                EditorToolMode.UNDERLINE -> PdfEditorElement.MarkRectElement(
                                                    pageIndex = currentSlotIdx, style = MarkStyle.UNDERLINE,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, alpha = 1f
                                                )
                                                EditorToolMode.STRIKEOUT -> PdfEditorElement.MarkRectElement(
                                                    pageIndex = currentSlotIdx, style = MarkStyle.STRIKEOUT,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, alpha = 1f
                                                )
                                                EditorToolMode.BLACK_REDACT -> PdfEditorElement.MarkRectElement(
                                                    pageIndex = currentSlotIdx, style = MarkStyle.BLACK_REDACT,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = AndroidColor.BLACK, alpha = 1f
                                                )
                                                EditorToolMode.WHITE_OUT_REPLACE -> PdfEditorElement.MarkRectElement(
                                                    pageIndex = currentSlotIdx, style = MarkStyle.WHITE_OUT,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = AndroidColor.WHITE, alpha = 1f
                                                )
                                                EditorToolMode.SHAPE_RECT -> PdfEditorElement.ShapeElement(
                                                    pageIndex = currentSlotIdx, shapeType = EditorShapeType.RECT,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, strokeWidthPt = activeStrokePt
                                                )
                                                EditorToolMode.SHAPE_CIRCLE -> PdfEditorElement.ShapeElement(
                                                    pageIndex = currentSlotIdx, shapeType = EditorShapeType.CIRCLE,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, strokeWidthPt = activeStrokePt
                                                )
                                                EditorToolMode.SHAPE_LINE -> PdfEditorElement.ShapeElement(
                                                    pageIndex = currentSlotIdx, shapeType = EditorShapeType.LINE,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, strokeWidthPt = activeStrokePt
                                                )
                                                EditorToolMode.SHAPE_ARROW -> PdfEditorElement.ShapeElement(
                                                    pageIndex = currentSlotIdx, shapeType = EditorShapeType.ARROW,
                                                    xNorm = nx, yNorm = ny, widthNorm = nw, heightNorm = nh,
                                                    colorInt = activeColorInt, strokeWidthPt = activeStrokePt
                                                )
                                                else -> null
                                            }
                                            if (newEl != null) {
                                                pushElementsMutation(latestElements + newEl)
                                                selectedElementId = newEl.id
                                            }
                                        }
                                        liveInkPoints = emptyList()
                                        liveDragBox = null
                                        dragStartNorm = null
                                        dragLatestNorm = null
                                        preDragSnapshot = null
                                        draggingCornerResize = false
                                    },
                                    onDragCancel = {
                                        liveInkPoints = emptyList()
                                        liveDragBox = null
                                        preDragSnapshot = null
                                        draggingCornerResize = false
                                    }
                                )
                            }
                    ) {
                        // Base rendered PDF/Blank/Image page
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "PDF Page",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier.fillMaxSize()
                        )

                        // Vector Overlay Preview Canvas
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height

                            // Search highlights
                            searchMatchBoxesForPage.forEach { box ->
                                drawRect(
                                    color = Color(0x55F97316),
                                    topLeft = Offset(box.xNorm * w, box.yNorm * h),
                                    size = Size(box.widthNorm * w, box.heightNorm * h)
                                )
                            }

                            // Word selection highlight in TEXT_SELECT mode
                            if (activeTool == EditorToolMode.TEXT_SELECT) {
                                pageWords.forEach { wb ->
                                    drawRect(
                                        color = Color(0x142563EB),
                                        topLeft = Offset(wb.xNorm * w, wb.yNorm * h),
                                        size = Size(wb.widthNorm * w, wb.heightNorm * h)
                                    )
                                }
                                selectedWordBox?.let { sw ->
                                    drawRect(
                                        color = Color(0x443B82F6),
                                        topLeft = Offset(sw.xNorm * w, sw.yNorm * h),
                                        size = Size(sw.widthNorm * w, sw.heightNorm * h)
                                    )
                                }
                            }

                            // AcroForm Interactive Field Outlines
                            pageAcroFields.forEach { fld ->
                                val fx = fld.xNorm * w
                                val fy = fld.yNorm * h
                                val fw = fld.widthNorm * w
                                val fh = fld.heightNorm * h
                                drawRect(
                                    color = Color(0x2210B981),
                                    topLeft = Offset(fx, fy),
                                    size = Size(fw, fh)
                                )
                                drawRect(
                                    color = Color(0xFF059669),
                                    topLeft = Offset(fx, fy),
                                    size = Size(fw, fh),
                                    style = Stroke(width = 1.5f)
                                )
                            }

                            // Placed Vector Overlays
                            pageEls.forEach { el ->
                                when (el) {
                                    is PdfEditorElement.MarkRectElement -> {
                                        val rx = el.xNorm * w
                                        val ry = el.yNorm * h
                                        val rw = el.widthNorm * w
                                        val rh = el.heightNorm * h
                                        val col = Color(el.colorInt)
                                        when (el.style) {
                                            MarkStyle.HIGHLIGHT -> drawRect(col.copy(alpha = el.alpha), Offset(rx, ry), Size(rw, rh))
                                            MarkStyle.WHITE_OUT -> drawRect(Color.White, Offset(rx, ry), Size(rw, rh))
                                            MarkStyle.BLACK_REDACT -> drawRect(Color.Black, Offset(rx, ry), Size(rw, rh))
                                            MarkStyle.UNDERLINE -> drawLine(col, Offset(rx, ry + rh), Offset(rx + rw, ry + rh), strokeWidth = 3f)
                                            MarkStyle.STRIKEOUT -> drawLine(col, Offset(rx, ry + rh * 0.5f), Offset(rx + rw, ry + rh * 0.5f), strokeWidth = 3f)
                                        }
                                    }

                                    is PdfEditorElement.ShapeElement -> {
                                        val rx = el.xNorm * w
                                        val ry = el.yNorm * h
                                        val rw = el.widthNorm * w
                                        val rh = el.heightNorm * h
                                        val col = Color(el.colorInt)
                                        val st = el.strokeWidthPt * 1.4f
                                        when (el.shapeType) {
                                            EditorShapeType.RECT -> drawRect(col, Offset(rx, ry), Size(rw, rh), style = Stroke(width = st))
                                            EditorShapeType.CIRCLE -> drawOval(col, Offset(rx, ry), Size(rw, rh), style = Stroke(width = st))
                                            EditorShapeType.LINE -> drawLine(col, Offset(rx, ry), Offset(rx + rw, ry + rh), strokeWidth = st, cap = StrokeCap.Round)
                                            EditorShapeType.ARROW -> {
                                                val p1 = Offset(rx, ry + rh * 0.5f)
                                                val p2 = Offset(rx + rw, ry + rh * 0.5f)
                                                drawLine(col, p1, p2, strokeWidth = st, cap = StrokeCap.Round)
                                                val head = min(22f, max(10f, rw * 0.22f))
                                                val ang = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
                                                val a1 = ang + Math.toRadians(150.0)
                                                val a2 = ang - Math.toRadians(150.0)
                                                drawLine(col, p2, Offset((p2.x + head * cos(a1)).toFloat(), (p2.y + head * sin(a1)).toFloat()), strokeWidth = st, cap = StrokeCap.Round)
                                                drawLine(col, p2, Offset((p2.x + head * cos(a2)).toFloat(), (p2.y + head * sin(a2)).toFloat()), strokeWidth = st, cap = StrokeCap.Round)
                                            }
                                            EditorShapeType.CHECKMARK -> {
                                                val path = Path().apply {
                                                    moveTo(rx + rw * 0.15f, ry + rh * 0.55f)
                                                    lineTo(rx + rw * 0.42f, ry + rh * 0.82f)
                                                    lineTo(rx + rw * 0.88f, ry + rh * 0.15f)
                                                }
                                                drawPath(path, col, style = Stroke(width = st + 1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                            }
                                            EditorShapeType.CROSSMARK -> {
                                                drawLine(col, Offset(rx + rw * 0.18f, ry + rh * 0.18f), Offset(rx + rw * 0.82f, ry + rh * 0.82f), strokeWidth = st + 1.5f, cap = StrokeCap.Round)
                                                drawLine(col, Offset(rx + rw * 0.18f, ry + rh * 0.82f), Offset(rx + rw * 0.82f, ry + rh * 0.18f), strokeWidth = st + 1.5f, cap = StrokeCap.Round)
                                            }
                                        }
                                    }

                                    is PdfEditorElement.InkPathElement -> {
                                        if (el.points.size >= 2) {
                                            val path = Path().apply {
                                                moveTo(el.points[0].first * w, el.points[0].second * h)
                                                for (i in 1 until el.points.size) {
                                                    lineTo(el.points[i].first * w, el.points[i].second * h)
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(el.colorInt).copy(alpha = el.alpha),
                                                style = Stroke(width = el.strokeWidthPt * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                            )
                                        }
                                    }

                                    is PdfEditorElement.ImageOrSigElement -> {
                                        val rx = el.xNorm * w
                                        val ry = el.yNorm * h
                                        val rw = el.widthNorm * w
                                        val rh = el.heightNorm * h
                                        val sBmp = el.bitmap
                                        if (sBmp != null) {
                                            drawImage(
                                                image = sBmp.asImageBitmap(),
                                                dstOffset = IntOffset(rx.roundToInt(), ry.roundToInt()),
                                                dstSize = IntSize(rw.roundToInt().coerceAtLeast(1), rh.roundToInt().coerceAtLeast(1))
                                            )
                                        } else if (!el.strokes.isNullOrEmpty()) {
                                            el.strokes.forEach { stroke ->
                                                if (stroke.size >= 2) {
                                                    val p = Path().apply {
                                                        moveTo(rx + stroke[0].first * rw, ry + stroke[0].second * rh)
                                                        for (i in 1 until stroke.size) {
                                                            lineTo(rx + stroke[i].first * rw, ry + stroke[i].second * rh)
                                                        }
                                                    }
                                                    drawPath(p, Color(el.inkColorInt), style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                                                }
                                            }
                                        }
                                    }

                                    is PdfEditorElement.TextElement -> {
                                        if (el.bgColorInt != null) {
                                            val lineCount = el.text.split("\n").size.coerceAtLeast(1)
                                            val bh = (el.fontSizePt * 1.35f * lineCount / 842f).coerceIn(0.03f, 0.4f) * h
                                            drawRect(
                                                color = Color(el.bgColorInt),
                                                topLeft = Offset(el.xNorm * w, el.yNorm * h),
                                                size = Size(el.widthNorm * w, bh)
                                            )
                                        }
                                    }
                                }

                                // Selection outline + corner resize handles (Pinch 2 fingers or drag bottom-right corner)
                                if (el.id == selectedElementId) {
                                    val (bx, by, bw, bh) = elementBounds(el)
                                    drawRoundRect(
                                        color = Color(0xFF2563EB),
                                        topLeft = Offset(bx * w - 4f, by * h - 4f),
                                        size = Size(bw * w + 8f, bh * h + 8f),
                                        cornerRadius = CornerRadius(6f, 6f),
                                        style = Stroke(width = 2.5f)
                                    )
                                    val handleRadius = 11f
                                    // Corner dots
                                    listOf(
                                        Offset(bx * w - 4f, by * h - 4f),
                                        Offset((bx + bw) * w + 4f, by * h - 4f),
                                        Offset(bx * w - 4f, (by + bh) * h + 4f)
                                    ).forEach { corner ->
                                        drawCircle(color = Color.White, radius = 6f, center = corner)
                                        drawCircle(color = Color(0xFF2563EB), radius = 6f, center = corner, style = Stroke(width = 2f))
                                    }
                                    // Primary Bottom-Right Resize Handle
                                    val br = Offset((bx + bw) * w + 4f, (by + bh) * h + 4f)
                                    drawCircle(color = Color(0xFF2563EB), radius = handleRadius, center = br)
                                    drawCircle(color = Color.White, radius = handleRadius, center = br, style = Stroke(width = 2.5f))
                                }
                            }

                            // Live ink preview during drag
                            if (liveInkPoints.size >= 2) {
                                val p = Path().apply {
                                    moveTo(liveInkPoints[0].first * w, liveInkPoints[0].second * h)
                                    for (i in 1 until liveInkPoints.size) {
                                        lineTo(liveInkPoints[i].first * w, liveInkPoints[i].second * h)
                                    }
                                }
                                drawPath(p, Color(activeColorInt), style = Stroke(width = activeStrokePt * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }

                            // Live drag shape / highlight preview
                            liveDragBox?.let { (sPt, ePt) ->
                                val nx = min(sPt.first, ePt.first) * w
                                val ny = min(sPt.second, ePt.second) * h
                                val nw = abs(ePt.first - sPt.first) * w
                                val nh = abs(ePt.second - sPt.second) * h
                                drawRect(
                                    color = Color(activeColorInt).copy(alpha = 0.25f),
                                    topLeft = Offset(nx, ny),
                                    size = Size(nw, nh)
                                )
                                drawRect(
                                    color = Color(activeColorInt),
                                    topLeft = Offset(nx, ny),
                                    size = Size(nw, nh),
                                    style = Stroke(width = 2f)
                                )
                            }
                        }

                        // Compose Text Overlays positioned accurately in normalized page space
                        if (canvasSize.width > 0 && canvasSize.height > 0) {
                            pageEls.filterIsInstance<PdfEditorElement.TextElement>().forEach { tEl ->
                                val px = (tEl.xNorm * canvasSize.width).roundToInt()
                                val py = (tEl.yNorm * canvasSize.height).roundToInt()
                                val scaledSp = (tEl.fontSizePt * (canvasSize.width / 595f) * 0.72f).coerceIn(7f, 34f).sp
                                Text(
                                    text = tEl.text,
                                    color = Color(tEl.colorInt),
                                    fontSize = scaledSp,
                                    fontWeight = if (tEl.isBold) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier
                                        .offset { IntOffset(px, py) }
                                        .padding(horizontal = 2.dp, vertical = 1.dp)
                                )
                            }

                            // Live AcroForm values overlaid on the form boxes
                            pageAcroFields.filter { it.value.isNotBlank() || it.isChecked }.forEach { fld ->
                                val px = (fld.xNorm * canvasSize.width).roundToInt()
                                val py = (fld.yNorm * canvasSize.height).roundToInt()
                                val disp = if (fld.fieldType == AcroFieldType.CHECKBOX) (if (fld.isChecked) "✓" else "") else fld.value
                                if (disp.isNotEmpty()) {
                                    Text(
                                        text = disp,
                                        color = Color(0xFF0F172A),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.offset { IntOffset(px + 2, py + 1) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Selected Word Action Bar (Text Select Mode)
            if (selectedWordBox != null && activeTool == EditorToolMode.TEXT_SELECT) {
                val sw = selectedWordBox!!
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("\"${sw.text.take(14)}\"", fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 4.dp))
                        TextButton(onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("PDF Text", sw.text))
                            Toast.makeText(context, "Copied: ${sw.text}", Toast.LENGTH_SHORT).show()
                        }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Copy", fontSize = 11.sp) }
                        TextButton(onClick = {
                            val el = PdfEditorElement.MarkRectElement(
                                pageIndex = currentSlotIdx, style = MarkStyle.HIGHLIGHT,
                                xNorm = sw.xNorm, yNorm = sw.yNorm, widthNorm = sw.widthNorm, heightNorm = sw.heightNorm,
                                colorInt = AndroidColor.parseColor("#FACC15"), alpha = 0.38f
                            )
                            pushElementsMutation(elements + el)
                            selectedWordBox = null
                        }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Highlight", fontSize = 11.sp) }
                        TextButton(onClick = {
                            val el = PdfEditorElement.MarkRectElement(
                                pageIndex = currentSlotIdx, style = MarkStyle.UNDERLINE,
                                xNorm = sw.xNorm, yNorm = sw.yNorm, widthNorm = sw.widthNorm, heightNorm = sw.heightNorm,
                                colorInt = activeColorInt, alpha = 1f
                            )
                            pushElementsMutation(elements + el)
                            selectedWordBox = null
                        }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Underline", fontSize = 11.sp) }
                        TextButton(onClick = {
                            val wo = PdfEditorElement.MarkRectElement(
                                pageIndex = currentSlotIdx, style = MarkStyle.WHITE_OUT,
                                xNorm = sw.xNorm, yNorm = sw.yNorm, widthNorm = sw.widthNorm, heightNorm = sw.heightNorm,
                                colorInt = AndroidColor.WHITE, alpha = 1f
                            )
                            pushElementsMutation(elements + wo)
                            showWhiteOutTextMode = false
                            textInputDraft = sw.text
                            showTextDialogAt = sw.xNorm to sw.yNorm
                            selectedWordBox = null
                        }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Replace", fontSize = 11.sp) }
                        TextButton(onClick = {
                            val rd = PdfEditorElement.MarkRectElement(
                                pageIndex = currentSlotIdx, style = MarkStyle.BLACK_REDACT,
                                xNorm = sw.xNorm, yNorm = sw.yNorm, widthNorm = sw.widthNorm, heightNorm = sw.heightNorm,
                                colorInt = AndroidColor.BLACK, alpha = 1f
                            )
                            pushElementsMutation(elements + rd)
                            selectedWordBox = null
                        }, contentPadding = PaddingValues(horizontal = 6.dp)) { Text("Redact", fontSize = 11.sp, color = Color.Red) }
                    }
                }
            }

            // Floating Selected Overlay Inspector Bar (2-finger Pinch / Corner Drag / Size Slider / Fix / Delete)
            val selEl = elements.firstOrNull { it.id == selectedElementId }
            if (selEl != null && pageSlots.isNotEmpty()) {
                val selBounds = elementBounds(selEl)
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 6.dp,
                    tonalElevation = 4.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Size", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Slider(
                                value = when (selEl) {
                                    is PdfEditorElement.TextElement -> ((selEl.fontSizePt - 6f) / 58f).coerceIn(0f, 1f)
                                    is PdfEditorElement.InkPathElement -> ((selBounds.w - 0.03f) / 0.92f).coerceIn(0f, 1f)
                                    else -> ((selBounds.w - 0.03f) / 0.92f).coerceIn(0f, 1f)
                                },
                                onValueChange = { frac ->
                                    if (sliderPreSnapshot == null) {
                                        sliderPreSnapshot = PdfEditorSnapshot(elements, pageSlots, currentSlotIdx)
                                    }
                                    elements = elements.map { el ->
                                        if (el.id == selEl.id) setElementSizeFraction(el, frac) else el
                                    }
                                },
                                onValueChangeFinished = {
                                    sliderPreSnapshot?.let { snap ->
                                        if (snap.elements != elements) pushUndoSnapshot(snap)
                                    }
                                    sliderPreSnapshot = null
                                },
                                modifier = Modifier.width(120.dp).height(26.dp)
                            )
                            Text("${(selBounds.w * 100).roundToInt()}%", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Pinch 2 fingers or drag corner",
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            if (selEl is PdfEditorElement.TextElement) {
                                TextButton(onClick = {
                                    textInputDraft = selEl.text
                                    activeFontSizePt = selEl.fontSizePt
                                    activeBold = selEl.isBold
                                    editingExistingTextEl = selEl
                                }, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(30.dp)) {
                                    Text("Edit", fontSize = 11.sp)
                                }
                            }
                            TextButton(onClick = {
                                pushElementsMutation(elements.map { if (it.id == selEl.id) scaleElementCentered(it, 1.18f, 0f, 0f) else it })
                            }, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(30.dp)) {
                                Text("+ Size", fontSize = 11.sp)
                            }
                            TextButton(onClick = {
                                pushElementsMutation(elements.map { if (it.id == selEl.id) scaleElementCentered(it, 0.84f, 0f, 0f) else it })
                            }, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(30.dp)) {
                                Text("- Size", fontSize = 11.sp)
                            }
                            FilledTonalButton(
                                onClick = {
                                    selectedElementId = null
                                    Toast.makeText(context, "Object fixed in place (tap anytime to resize/move)", Toast.LENGTH_SHORT).show()
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Fix", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = {
                                pushElementsMutation(elements.filterNot { it.id == selEl.id })
                                selectedElementId = null
                            }, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.height(30.dp)) {
                                Text("Delete", fontSize = 11.sp, color = Color.Red)
                            }
                        }
                    }
                }
            }
        }

        // 3. Bottom Color Palette & Tool Dock
        if (pageSlots.isNotEmpty()) {
            Surface(tonalElevation = 4.dp, shadowElevation = 4.dp) {
                Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    // Color Swatches & Brush/Font Size Controls
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(EDITOR_PALETTE) { (name, cInt) ->
                            val isSel = activeColorInt == cInt
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(Color(cInt))
                                    .border(
                                        width = if (isSel) 2.5.dp else 1.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { activeColorInt = cInt }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Stroke ${activeStrokePt.toInt()}pt",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.clickable {
                                    activeStrokePt = if (activeStrokePt >= 7f) 1.8f else activeStrokePt + 1.5f
                                }
                            )
                        }
                        item {
                            TextButton(
                                onClick = { performUndo() },
                                enabled = undoStack.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Icon(Icons.Default.Undo, contentDescription = "Undo", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Undo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        item {
                            TextButton(
                                onClick = { performRedo() },
                                enabled = redoStack.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Icon(Icons.Default.Redo, contentDescription = "Redo", modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("Redo", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                        item {
                            TextButton(
                                onClick = { showPageOrganizer = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Organize Pages", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Scrollable Tool Dock
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(EditorToolMode.entries) { tool ->
                            val selected = activeTool == tool
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    activeTool = tool
                                    if (tool != EditorToolMode.VIEW_PAN) selectedElementId = null
                                    if (tool != EditorToolMode.TEXT_SELECT) selectedWordBox = null
                                    if (tool == EditorToolMode.SIGNATURE && savedSignatureStrokes.isEmpty()) {
                                        showSignaturePad = true
                                    } else if (tool == EditorToolMode.IMAGE_STAMP) {
                                        insertImageStampPicker.launch("image/*")
                                    }
                                },
                                leadingIcon = {
                                    Icon(toolIconFor(tool), contentDescription = null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(tool.label, fontSize = 11.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun newElIdOrNull(el: PdfEditorElement): String = el.id

private fun toolIconFor(tool: EditorToolMode) = when (tool) {
    EditorToolMode.VIEW_PAN -> Icons.Default.OpenWith
    EditorToolMode.TEXT_SELECT -> Icons.Default.TouchApp
    EditorToolMode.ADD_TEXT -> Icons.Default.TextFields
    EditorToolMode.WHITE_OUT_REPLACE -> Icons.Default.Edit
    EditorToolMode.HIGHLIGHT -> Icons.Default.Highlight
    EditorToolMode.UNDERLINE -> Icons.Default.FormatUnderlined
    EditorToolMode.STRIKEOUT -> Icons.Default.StrikethroughS
    EditorToolMode.PEN_INK -> Icons.Default.Gesture
    EditorToolMode.SHAPE_RECT -> Icons.Default.CropSquare
    EditorToolMode.SHAPE_CIRCLE -> Icons.Default.RadioButtonUnchecked
    EditorToolMode.SHAPE_LINE -> Icons.Default.Remove
    EditorToolMode.SHAPE_ARROW -> Icons.Default.ArrowForward
    EditorToolMode.CHECKMARK -> Icons.Default.Check
    EditorToolMode.CROSSMARK -> Icons.Default.Close
    EditorToolMode.SIGNATURE -> Icons.Default.Draw
    EditorToolMode.IMAGE_STAMP -> Icons.Default.AddPhotoAlternate
    EditorToolMode.BLACK_REDACT -> Icons.Default.Visibility
}

private data class ElementBounds(val x: Float, val y: Float, val w: Float, val h: Float)

private fun elementBounds(el: PdfEditorElement): ElementBounds = when (el) {
    is PdfEditorElement.TextElement -> {
        val h = (el.fontSizePt * 1.35f * el.text.split("\n").size.coerceAtLeast(1) / 842f).coerceIn(0.03f, 0.4f)
        ElementBounds(el.xNorm, el.yNorm, el.widthNorm.coerceAtLeast(0.15f), h)
    }
    is PdfEditorElement.MarkRectElement -> ElementBounds(el.xNorm, el.yNorm, el.widthNorm, el.heightNorm)
    is PdfEditorElement.ShapeElement -> ElementBounds(el.xNorm, el.yNorm, el.widthNorm, el.heightNorm)
    is PdfEditorElement.ImageOrSigElement -> ElementBounds(el.xNorm, el.yNorm, el.widthNorm, el.heightNorm)
    is PdfEditorElement.InkPathElement -> {
        val minX = el.points.minOfOrNull { it.first } ?: 0f
        val maxX = el.points.maxOfOrNull { it.first } ?: 0.1f
        val minY = el.points.minOfOrNull { it.second } ?: 0f
        val maxY = el.points.maxOfOrNull { it.second } ?: 0.1f
        ElementBounds(minX, minY, (maxX - minX).coerceAtLeast(0.04f), (maxY - minY).coerceAtLeast(0.04f))
    }
}

private fun moveElementBy(el: PdfEditorElement, dx: Float, dy: Float): PdfEditorElement = when (el) {
    is PdfEditorElement.TextElement -> el.copy(xNorm = (el.xNorm + dx).coerceIn(0f, 0.96f), yNorm = (el.yNorm + dy).coerceIn(0f, 0.96f))
    is PdfEditorElement.MarkRectElement -> el.copy(xNorm = (el.xNorm + dx).coerceIn(0f, (1f - el.widthNorm).coerceAtLeast(0f)), yNorm = (el.yNorm + dy).coerceIn(0f, (1f - el.heightNorm).coerceAtLeast(0f)))
    is PdfEditorElement.ShapeElement -> el.copy(xNorm = (el.xNorm + dx).coerceIn(0f, (1f - el.widthNorm).coerceAtLeast(0f)), yNorm = (el.yNorm + dy).coerceIn(0f, (1f - el.heightNorm).coerceAtLeast(0f)))
    is PdfEditorElement.ImageOrSigElement -> el.copy(xNorm = (el.xNorm + dx).coerceIn(0f, (1f - el.widthNorm).coerceAtLeast(0f)), yNorm = (el.yNorm + dy).coerceIn(0f, (1f - el.heightNorm).coerceAtLeast(0f)))
    is PdfEditorElement.InkPathElement -> el.copy(points = el.points.map { (it.first + dx).coerceIn(0f, 1f) to (it.second + dy).coerceIn(0f, 1f) })
}

private fun scaleElementCentered(el: PdfEditorElement, factor: Float, panDx: Float, panDy: Float): PdfEditorElement = when (el) {
    is PdfEditorElement.TextElement -> {
        val nw = (el.widthNorm * factor).coerceIn(0.08f, 0.96f)
        val cx = el.xNorm + el.widthNorm * 0.5f + panDx
        val cy = el.yNorm + panDy
        el.copy(
            fontSizePt = (el.fontSizePt * factor).coerceIn(6f, 64f),
            widthNorm = nw,
            xNorm = (cx - nw * 0.5f).coerceIn(0f, (1f - nw).coerceAtLeast(0f)),
            yNorm = cy.coerceIn(0f, 0.96f)
        )
    }
    is PdfEditorElement.MarkRectElement -> {
        val nw = (el.widthNorm * factor).coerceIn(0.02f, 0.98f)
        val nh = (el.heightNorm * factor).coerceIn(0.015f, 0.98f)
        val cx = el.xNorm + el.widthNorm * 0.5f + panDx
        val cy = el.yNorm + el.heightNorm * 0.5f + panDy
        el.copy(
            xNorm = (cx - nw * 0.5f).coerceIn(0f, (1f - nw).coerceAtLeast(0f)),
            yNorm = (cy - nh * 0.5f).coerceIn(0f, (1f - nh).coerceAtLeast(0f)),
            widthNorm = nw,
            heightNorm = nh
        )
    }
    is PdfEditorElement.ShapeElement -> {
        val nw = (el.widthNorm * factor).coerceIn(0.02f, 0.98f)
        val nh = (el.heightNorm * factor).coerceIn(0.02f, 0.98f)
        val cx = el.xNorm + el.widthNorm * 0.5f + panDx
        val cy = el.yNorm + el.heightNorm * 0.5f + panDy
        el.copy(
            xNorm = (cx - nw * 0.5f).coerceIn(0f, (1f - nw).coerceAtLeast(0f)),
            yNorm = (cy - nh * 0.5f).coerceIn(0f, (1f - nh).coerceAtLeast(0f)),
            widthNorm = nw,
            heightNorm = nh
        )
    }
    is PdfEditorElement.ImageOrSigElement -> {
        val safeW = el.widthNorm.coerceAtLeast(0.01f)
        val safeH = el.heightNorm.coerceAtLeast(0.01f)
        val maxF = min(0.98f / safeW, 0.98f / safeH)
        val minF = max(0.03f / safeW, 0.02f / safeH)
        val applied = factor.coerceIn(minF, maxF)
        val nw = (safeW * applied).coerceIn(0.03f, 0.98f)
        val nh = (safeH * applied).coerceIn(0.02f, 0.98f)
        val cx = el.xNorm + el.widthNorm * 0.5f + panDx
        val cy = el.yNorm + el.heightNorm * 0.5f + panDy
        el.copy(
            xNorm = (cx - nw * 0.5f).coerceIn(0f, (1f - nw).coerceAtLeast(0f)),
            yNorm = (cy - nh * 0.5f).coerceIn(0f, (1f - nh).coerceAtLeast(0f)),
            widthNorm = nw,
            heightNorm = nh
        )
    }
    is PdfEditorElement.InkPathElement -> {
        val minX = el.points.minOfOrNull { it.first } ?: 0f
        val maxX = el.points.maxOfOrNull { it.first } ?: 0.1f
        val minY = el.points.minOfOrNull { it.second } ?: 0f
        val maxY = el.points.maxOfOrNull { it.second } ?: 0.1f
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        el.copy(
            points = el.points.map { (px, py) ->
                (cx + (px - cx) * factor + panDx).coerceIn(0f, 1f) to (cy + (py - cy) * factor + panDy).coerceIn(0f, 1f)
            },
            strokeWidthPt = (el.strokeWidthPt * factor).coerceIn(1f, 16f)
        )
    }
}

private fun resizeElementByCorner(el: PdfEditorElement, cornerX: Float, cornerY: Float, dx: Float, dy: Float): PdfEditorElement = when (el) {
    is PdfEditorElement.ImageOrSigElement -> {
        val nw = (cornerX - el.xNorm).coerceIn(0.03f, (1f - el.xNorm).coerceAtLeast(0.03f))
        val nh = (cornerY - el.yNorm).coerceIn(0.02f, (1f - el.yNorm).coerceAtLeast(0.02f))
        el.copy(widthNorm = nw, heightNorm = nh)
    }
    is PdfEditorElement.ShapeElement -> {
        val nw = (cornerX - el.xNorm).coerceIn(0.02f, (1f - el.xNorm).coerceAtLeast(0.02f))
        val nh = (cornerY - el.yNorm).coerceIn(0.02f, (1f - el.yNorm).coerceAtLeast(0.02f))
        el.copy(widthNorm = nw, heightNorm = nh)
    }
    is PdfEditorElement.MarkRectElement -> {
        val nw = (cornerX - el.xNorm).coerceIn(0.02f, (1f - el.xNorm).coerceAtLeast(0.02f))
        val nh = (cornerY - el.yNorm).coerceIn(0.015f, (1f - el.yNorm).coerceAtLeast(0.015f))
        el.copy(widthNorm = nw, heightNorm = nh)
    }
    is PdfEditorElement.TextElement -> {
        val nw = (cornerX - el.xNorm).coerceIn(0.08f, (1f - el.xNorm).coerceAtLeast(0.08f))
        val factor = (nw / el.widthNorm.coerceAtLeast(0.08f)).coerceIn(0.85f, 1.18f)
        el.copy(widthNorm = nw, fontSizePt = (el.fontSizePt * factor).coerceIn(6f, 64f))
    }
    is PdfEditorElement.InkPathElement -> {
        val factor = (1f + (dx + dy) * 0.9f).coerceIn(0.85f, 1.18f)
        scaleElementCentered(el, factor, 0f, 0f)
    }
}

private fun setElementSizeFraction(el: PdfEditorElement, frac: Float): PdfEditorElement {
    val f = frac.coerceIn(0f, 1f)
    return when (el) {
        is PdfEditorElement.TextElement -> {
            val newPt = 6f + f * 58f
            val nw = (0.10f + f * 0.84f).coerceIn(0.08f, (1f - el.xNorm).coerceAtLeast(0.08f))
            el.copy(fontSizePt = newPt, widthNorm = nw)
        }
        is PdfEditorElement.ImageOrSigElement -> {
            val ratio = el.heightNorm / el.widthNorm.coerceAtLeast(0.01f)
            val nw = (0.03f + f * 0.92f).coerceIn(0.03f, (1f - el.xNorm).coerceAtLeast(0.03f))
            val nh = (nw * ratio).coerceIn(0.02f, (1f - el.yNorm).coerceAtLeast(0.02f))
            el.copy(widthNorm = nw, heightNorm = nh)
        }
        is PdfEditorElement.ShapeElement -> {
            val ratio = el.heightNorm / el.widthNorm.coerceAtLeast(0.01f)
            val nw = (0.03f + f * 0.92f).coerceIn(0.02f, (1f - el.xNorm).coerceAtLeast(0.02f))
            val nh = (nw * ratio).coerceIn(0.02f, (1f - el.yNorm).coerceAtLeast(0.02f))
            el.copy(widthNorm = nw, heightNorm = nh)
        }
        is PdfEditorElement.MarkRectElement -> {
            val ratio = el.heightNorm / el.widthNorm.coerceAtLeast(0.01f)
            val nw = (0.03f + f * 0.92f).coerceIn(0.02f, (1f - el.xNorm).coerceAtLeast(0.02f))
            val nh = (nw * ratio).coerceIn(0.015f, (1f - el.yNorm).coerceAtLeast(0.015f))
            el.copy(widthNorm = nw, heightNorm = nh)
        }
        is PdfEditorElement.InkPathElement -> {
            val b = elementBounds(el)
            val targetW = 0.03f + f * 0.92f
            val factor = (targetW / b.w.coerceAtLeast(0.03f)).coerceIn(0.25f, 4f)
            scaleElementCentered(el, factor, 0f, 0f)
        }
    }
}

private fun remapElementPage(el: PdfEditorElement, newPageIndex: Int): PdfEditorElement = when (el) {
    is PdfEditorElement.TextElement -> el.copy(pageIndex = newPageIndex)
    is PdfEditorElement.MarkRectElement -> el.copy(pageIndex = newPageIndex)
    is PdfEditorElement.ShapeElement -> el.copy(pageIndex = newPageIndex)
    is PdfEditorElement.ImageOrSigElement -> el.copy(pageIndex = newPageIndex)
    is PdfEditorElement.InkPathElement -> el.copy(pageIndex = newPageIndex)
}

@Composable
private fun PdfEditorSignaturePadDialog(
    inkColorInt: Int,
    onSave: (List<List<Pair<Float, Float>>>) -> Unit,
    onDismiss: () -> Unit
) {
    var strokes by remember { mutableStateOf<List<List<Pair<Float, Float>>>>(emptyList()) }
    var currentStroke by remember { mutableStateOf<List<Pair<Float, Float>>>(emptyList()) }
    var padSize by remember { mutableStateOf(IntSize.Zero) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Draw Signature", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White)
                        .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(12.dp))
                        .onSizeChanged { padSize = it }
                        .pointerInput(padSize) {
                            detectDragGestures(
                                onDragStart = { off ->
                                    if (padSize.width > 0 && padSize.height > 0) {
                                        currentStroke = listOf((off.x / padSize.width).coerceIn(0f, 1f) to (off.y / padSize.height).coerceIn(0f, 1f))
                                    }
                                },
                                onDrag = { ch, _ ->
                                    ch.consume()
                                    if (padSize.width > 0 && padSize.height > 0) {
                                        currentStroke = currentStroke + ((ch.position.x / padSize.width).coerceIn(0f, 1f) to (ch.position.y / padSize.height).coerceIn(0f, 1f))
                                    }
                                },
                                onDragEnd = {
                                    if (currentStroke.size >= 2) strokes = strokes + listOf(currentStroke)
                                    currentStroke = emptyList()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val all = if (currentStroke.size >= 2) strokes + listOf(currentStroke) else strokes
                        all.forEach { s ->
                            if (s.size >= 2) {
                                val p = Path().apply {
                                    moveTo(s[0].first * size.width, s[0].second * size.height)
                                    for (i in 1 until s.size) lineTo(s[i].first * size.width, s[i].second * size.height)
                                }
                                drawPath(p, Color(inkColorInt), style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { strokes = emptyList(); currentStroke = emptyList() }) { Text("Clear") }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        Button(enabled = strokes.isNotEmpty(), onClick = { onSave(strokes) }) { Text("Place Signature") }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfEditorPageOrganizerDialog(
    context: Context,
    pageSlots: List<EditorPageSlot>,
    currentSlotIdx: Int,
    onSelectPage: (Int) -> Unit,
    onMoveSlot: (Int, Int) -> Unit,
    onRotateSlot: (Int) -> Unit,
    onDuplicateSlot: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit,
    onInsertBlank: (BlankPageStyle) -> Unit,
    onImportExternalPdf: () -> Unit,
    onImportImagePage: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Page Organizer (${pageSlots.size} Pages)", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text("Reorder, rotate, duplicate, delete or insert pages", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Close") }
                }

                // Insert Action Bar
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilledTonalButton(onClick = { onInsertBlank(BlankPageStyle.BLANK) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("+ Blank Page", fontSize = 11.sp)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = { onInsertBlank(BlankPageStyle.RULED) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("+ Lined Page", fontSize = 11.sp)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = { onInsertBlank(BlankPageStyle.GRID) }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("+ Grid Page", fontSize = 11.sp)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onImportImagePage, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("+ Image Page", fontSize = 11.sp)
                        }
                    }
                    item {
                        FilledTonalButton(onClick = onImportExternalPdf, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                            Text("+ Merge PDF", fontSize = 11.sp)
                        }
                    }
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(pageSlots, key = { _, it -> it.id }) { idx, slot ->
                        var thumb by remember(slot.id, slot.extraRotationDeg) { mutableStateOf<Bitmap?>(null) }
                        LaunchedEffect(slot.id, slot.extraRotationDeg) {
                            thumb = PdfEditorEngine.renderSlotBitmap(context, slot, maxDim = 280)
                        }
                        val isCurrent = idx == currentSlotIdx
                        OutlinedCard(
                            border = BorderStroke(if (isCurrent) 2.dp else 1.dp, if (isCurrent) MaterialTheme.colorScheme.primary else Color(0xFFCBD5E1)),
                            modifier = Modifier.clickable { onSelectPage(idx) }
                        ) {
                            Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(145.dp)
                                        .background(Color.White, RoundedCornerShape(6.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (thumb != null) {
                                        Image(bitmap = thumb!!.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxSize())
                                    } else {
                                        CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                    }
                                    Surface(
                                        color = Color(0xCC0F172A),
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                    ) {
                                        Text("${idx + 1}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    IconButton(onClick = { onMoveSlot(idx, idx - 1) }, enabled = idx > 0, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.ArrowBackIos, contentDescription = "Move Left", modifier = Modifier.size(14.dp))
                                    }
                                    IconButton(onClick = { onRotateSlot(idx) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.RotateRight, contentDescription = "Rotate", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(onClick = { onDuplicateSlot(idx) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.FileCopy, contentDescription = "Duplicate", modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(onClick = { onDeleteSlot(idx) }, enabled = pageSlots.size > 1, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = if (pageSlots.size > 1) Color.Red else Color.Gray, modifier = Modifier.size(15.dp))
                                    }
                                    IconButton(onClick = { onMoveSlot(idx, idx + 1) }, enabled = idx < pageSlots.lastIndex, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Default.ArrowForwardIos, contentDescription = "Move Right", modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun parsePdfEditorFileName(context: Context, uri: Uri): String {
    var name = "Document.pdf"
    try {
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
            if (c.moveToFirst() && idx != -1) {
                name = c.getString(idx) ?: name
            }
        }
    } catch (_: Exception) {
    }
    return name
}
