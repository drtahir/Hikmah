package com.drtahir.studentkit.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.drtahir.studentkit.BuildConfig
import com.google.ai.client.generativeai.GenerativeModel
import com.google.ai.client.generativeai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun xmlEsc(s: String): String {
    return s.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}

private fun saveBytesToDownloads(
    context: Context,
    fileNameWithExt: String,
    mimeType: String,
    writer: (java.io.OutputStream) -> Unit
): Uri? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, fileNameWithExt)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use(writer)
                return uri
            }
        }
        val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).apply { mkdirs() }
        val file = File(dir, fileNameWithExt)
        FileOutputStream(file).use(writer)
        FileProvider.getUriForFile(context, "com.drtahir.studentkit.fileprovider", file)
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

/**
 * Calls Gemini Vision AI directly for Tier 1 features:
 * - "ocr": Multi-script OCR (Urdu, Arabic, Hindi, CJK, English)
 * - "translate": Instant Document Translation into target language
 * - "summarize": Executive Summary & Ask Document Q&A
 * - "table": Structured JSON table extraction for Excel (.xlsx / .csv)
 * - "slides": Structured JSON slides outline for PowerPoint (.pptx)
 */
suspend fun runScannerGeminiAi(
    bitmap: Bitmap,
    action: String,
    param: String = "",
    extraText: String = ""
): Pair<String?, String?> = withContext(Dispatchers.IO) {
    val apiKey = BuildConfig.GEMINI_API_KEY
    if (apiKey.isBlank() || apiKey == "MY_GEMINI_API_KEY") {
        return@withContext Pair(null, "GEMINI_API_KEY is not configured in local.properties / Secrets.")
    }

    try {
        val model = GenerativeModel(
            modelName = "gemini-3.5-flash",
            apiKey = apiKey
        )
        val prompt = when (action) {
            "ocr" -> """
                Perform high-accuracy multi-script OCR on this scanned document image.
                Script focus: ${param.ifBlank { "Auto-Detect (English, Urdu, Arabic, Hindi, CJK & European)" }}.
                Preserve line breaks, Urdu/Arabic right-to-left text faithfully, headings, and lists.
                Return ONLY the extracted text without markdown fences.
            """.trimIndent()

            "translate" -> """
                Translate this scanned document accurately into ${param.ifBlank { "Urdu" }}.
                ${if (extraText.isNotBlank()) "Extracted text reference:\n$extraText\n" else ""}
                Preserve headings, dates, numbers, and document meaning.
                Return ONLY the translated text.
            """.trimIndent()

            "summarize" -> if (param.isNotBlank()) {
                """
                Answer the user's question accurately based on this scanned document image.
                ${if (extraText.isNotBlank()) "Reference OCR text:\n$extraText\n" else ""}
                Question: $param
                Provide a clear, concise answer citing specific figures or facts from the scan.
                """.trimIndent()
            } else {
                """
                Analyze this scanned document and produce a crisp structured summary:
                1. Document Type & Topic
                2. Key Takeaways (bullets)
                3. Important Names, Dates & Numbers
                4. Next Actions
                ${if (extraText.isNotBlank()) "\nReference OCR text:\n$extraText" else ""}
                """.trimIndent()
            }

            "table" -> """
                Extract all tabular data, receipt items, schedules, or lists from this image into JSON.
                Respond ONLY with JSON matching this structure (no markdown backticks):
                {"rows": [["Header1", "Header2"], ["Val1", "Val2"]]}
                ${if (extraText.isNotBlank()) "OCR reference:\n$extraText" else ""}
            """.trimIndent()

            "slides" -> """
                Convert this scanned document into 1 to 3 PowerPoint slides JSON (no markdown backticks):
                {"slides": [{"title": "Slide Title", "bullets": ["Point 1", "Point 2", "Point 3"]}]}
                ${if (extraText.isNotBlank()) "OCR reference:\n$extraText" else ""}
            """.trimIndent()

            "receipt" -> """
                Extract all financial expense details from this receipt, bill, or invoice into JSON ONLY (no markdown backticks):
                {"merchant": "Store or Vendor Name", "date": "YYYY-MM-DD", "currency": "USD or PKR or EUR", "category": "Groceries/Medical/Travel/Utilities/Dining/Supplies", "subtotal": "0.00", "tax": "0.00", "total": "0.00", "items": [{"name": "Item description", "qty": "1", "price": "0.00"}]}
                ${if (extraText.isNotBlank()) "OCR reference:\n$extraText" else ""}
            """.trimIndent()

            else -> "Summarize this document concisely."
        }

        val scaled = if (maxOf(bitmap.width, bitmap.height) > 1600) {
            val scale = 1600f / maxOf(bitmap.width, bitmap.height)
            Bitmap.createScaledBitmap(bitmap, (bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1), true)
        } else {
            bitmap
        }

        val input = content {
            image(scaled)
            text(prompt)
        }
        val response = model.generateContent(input)
        val raw = response.text?.trim()
        if (raw.isNullOrBlank()) {
            Pair(null, "Empty response returned from Gemini AI.")
        } else {
            Pair(raw, null)
        }
    } catch (e: Exception) {
        Pair(null, e.localizedMessage ?: "Failed to connect to Gemini AI service.")
    }
}

fun parseScannerTableJson(rawJsonOrText: String): List<List<String>> {
    try {
        val cleaned = rawJsonOrText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val arr = obj.optJSONArray("rows") ?: JSONArray()
        val out = mutableListOf<List<String>>()
        for (i in 0 until arr.length()) {
            val rowArr = arr.optJSONArray(i) ?: continue
            val row = mutableListOf<String>()
            for (j in 0 until rowArr.length()) {
                row.add(rowArr.optString(j, ""))
            }
            if (row.isNotEmpty()) out.add(row)
        }
        if (out.isNotEmpty()) return out
    } catch (_: Exception) {
    }
    val lines = rawJsonOrText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    return if (lines.isEmpty()) {
        listOf(listOf("Row", "Extracted Value"), listOf("1", "Scanned Data"))
    } else {
        listOf(listOf("Line #", "Column A", "Column B")) + lines.mapIndexed { idx, line ->
            val parts = line.split("\\s{2,}|\t|\\|".toRegex()).filter { it.isNotBlank() }
            if (parts.size >= 2) listOf("${idx + 1}", parts[0], parts.drop(1).joinToString(" "))
            else listOf("${idx + 1}", line, "")
        }
    }
}

fun parseScannerSlidesJson(rawJsonOrText: String, fallbackTitle: String): List<Pair<String, List<String>>> {
    try {
        val cleaned = rawJsonOrText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = JSONObject(cleaned)
        val arr = obj.optJSONArray("slides") ?: JSONArray()
        val out = mutableListOf<Pair<String, List<String>>>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val title = item.optString("title", "Slide ${i + 1}")
            val bulletsArr = item.optJSONArray("bullets") ?: JSONArray()
            val bullets = mutableListOf<String>()
            for (j in 0 until bulletsArr.length()) {
                val b = bulletsArr.optString(j, "").trim()
                if (b.isNotEmpty()) bullets.add(b)
            }
            out.add(title to (if (bullets.isEmpty()) listOf("Scanned visual highlights") else bullets))
        }
        if (out.isNotEmpty()) return out
    } catch (_: Exception) {
    }
    val lines = rawJsonOrText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }.take(6)
    return listOf(
        fallbackTitle to (if (lines.isEmpty()) listOf("Scanned slide visual attached") else lines)
    )
}

/**
 * Generates an authentic OpenXML PowerPoint (.pptx) presentation saved to Downloads.
 */
fun exportScanToPptx(
    context: Context,
    title: String,
    slides: List<Pair<String, List<String>>>,
    slideBitmaps: List<Bitmap>
): Uri? {
    val cleanName = "${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Slides.pptx"
    val safeSlides = if (slides.isEmpty()) listOf(title to listOf("Scanned with Hikmahscanner HD")) else slides

    return saveBytesToDownloads(
        context,
        cleanName,
        "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    ) { os ->
        val zip = ZipOutputStream(os)

        val slideOverrides = safeSlides.indices.joinToString("\n") { i ->
            """  <Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
        }

        zip.putNextEntry(ZipEntry("[Content_Types].xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/contenttypes">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  <Override PartName="/ppt/slideMasters/slideMaster1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideMaster+xml"/>
  <Override PartName="/ppt/slideLayouts/slideLayout1.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slideLayout+xml"/>
  <Override PartName="/ppt/theme/theme1.xml" ContentType="application/vnd.openxmlformats-officedocument.theme+xml"/>
$slideOverrides
</Types>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("_rels/.rels"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>""".toByteArray()
        )
        zip.closeEntry()

        val presRels = safeSlides.indices.joinToString("\n") { i ->
            """  <Relationship Id="rIdSlide${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>"""
        }
        zip.putNextEntry(ZipEntry("ppt/_rels/presentation.xml.rels"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdMaster1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="slideMasters/slideMaster1.xml"/>
  <Relationship Id="rIdTheme1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="theme/theme1.xml"/>
$presRels
</Relationships>""".toByteArray()
        )
        zip.closeEntry()

        val sldIds = safeSlides.indices.joinToString("\n") { i ->
            """    <p:sldId id="${256 + i}" r:id="rIdSlide${i + 1}"/>"""
        }
        zip.putNextEntry(ZipEntry("ppt/presentation.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldMasterIdLst><p:sldMasterId id="2147483648" r:id="rIdMaster1"/></p:sldMasterIdLst>
  <p:sldIdLst>
$sldIds
  </p:sldIdLst>
  <p:sldSz cx="12192000" cy="6858000"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("ppt/theme/theme1.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" name="HikmahTheme">
  <a:themeElements>
    <a:clrScheme name="Default">
      <a:dk1><a:srgbClr val="0F172A"/></a:dk1><a:lt1><a:srgbClr val="FFFFFF"/></a:lt1>
      <a:dk2><a:srgbClr val="1E293B"/></a:dk2><a:lt2><a:srgbClr val="F8FAFC"/></a:lt2>
      <a:accent1><a:srgbClr val="00CFA3"/></a:accent1><a:accent2><a:srgbClr val="0284C7"/></a:accent2>
      <a:accent3><a:srgbClr val="10B981"/></a:accent3><a:accent4><a:srgbClr val="F59E0B"/></a:accent4>
      <a:accent5><a:srgbClr val="6366F1"/></a:accent5><a:accent6><a:srgbClr val="EC4899"/></a:accent6>
      <a:hlink><a:srgbClr val="0284C7"/></a:hlink><a:folHlink><a:srgbClr val="6366F1"/></a:folHlink>
    </a:clrScheme>
    <a:fontScheme name="Default">
      <a:majorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:majorFont>
      <a:minorFont><a:latin typeface="Calibri"/><a:ea typeface=""/><a:cs typeface=""/></a:minorFont>
    </a:fontScheme>
    <a:fmtScheme name="Default">
      <a:fillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:fillStyleLst>
      <a:lnStyleLst><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln><a:ln w="9525"><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:ln></a:lnStyleLst>
      <a:effectStyleLst><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle><a:effectStyle><a:effectLst/></a:effectStyle></a:effectStyleLst>
      <a:bgFillStyleLst><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill><a:solidFill><a:schemeClr val="phClr"/></a:solidFill></a:bgFillStyleLst>
    </a:fmtScheme>
  </a:themeElements>
</a:theme>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("ppt/slideMasters/slideMaster1.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldMaster xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld>
  <p:clrMap bg1="lt1" tx1="dk1" bg2="lt2" tx2="dk2" accent1="accent1" accent2="accent2" accent3="accent3" accent4="accent4" accent5="accent5" accent6="accent6" hlink="hlink" folHlink="folHlink"/>
  <p:sldLayoutIdLst><p:sldLayoutId id="2147483649" r:id="rId1"/></p:sldLayoutIdLst>
</p:sldMaster>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("ppt/slideMasters/_rels/slideMaster1.xml.rels"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" Target="../theme/theme1.xml"/>
</Relationships>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("ppt/slideLayouts/slideLayout1.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sldLayout xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" type="blank" preserve="1">
  <p:cSld name="Blank"><p:spTree><p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr></p:spTree></p:cSld>
</p:sldLayout>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("ppt/slideLayouts/_rels/slideLayout1.xml.rels"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideMaster" Target="../slideMasters/slideMaster1.xml"/>
</Relationships>""".toByteArray()
        )
        zip.closeEntry()

        for (i in safeSlides.indices) {
            val slideNum = i + 1
            val (sTitle, bullets) = safeSlides[i]
            val bmp = slideBitmaps.getOrNull(i) ?: slideBitmaps.firstOrNull()

            if (bmp != null) {
                zip.putNextEntry(ZipEntry("ppt/media/image$slideNum.jpg"))
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, 88, baos)
                zip.write(baos.toByteArray())
                zip.closeEntry()
            }

            zip.putNextEntry(ZipEntry("ppt/slides/_rels/slide$slideNum.xml.rels"))
            val imgRel = if (bmp != null) """
  <Relationship Id="rIdImg" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image$slideNum.jpg"/>""" else ""
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rIdLayout" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slideLayout" Target="../slideLayouts/slideLayout1.xml"/>$imgRel
</Relationships>""".toByteArray()
            )
            zip.closeEntry()

            val bulletsXml = bullets.joinToString("\n") { b ->
                """        <a:p><a:pPr marL="228600" indent="-228600"><a:buChar char="•"/></a:pPr><a:r><a:rPr lang="en-US" sz="1800"><a:solidFill><a:srgbClr val="1E293B"/></a:solidFill></a:rPr><a:t>${xmlEsc(b)}</a:t></a:r></a:p>"""
            }
            val textCx = if (bmp != null) 6400000 else 10900000
            val picXml = if (bmp != null) """      <p:pic>
        <p:nvPicPr><p:cNvPr id="4" name="ScanVisual"/><p:cNvPicPr><a:picLocks noChangeAspect="1"/></p:cNvPicPr><p:nvPr/></p:nvPicPr>
        <p:blipFill><a:blip r:embed="rIdImg"/><a:stretch><a:fillRect/></a:stretch></p:blipFill>
        <p:spPr><a:xfrm><a:off x="7300000" y="1350000"/><a:ext cx="4200000" cy="4950000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
      </p:pic>""" else ""

            zip.putNextEntry(ZipEntry("ppt/slides/slide$slideNum.xml"))
            zip.write(
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="0" cy="0"/><a:chOff x="0" y="0"/><a:chExt cx="0" cy="0"/></a:xfrm></p:grpSpPr>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="600000" y="420000"/><a:ext cx="10900000" cy="760000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="2800" b="1"><a:solidFill><a:srgbClr val="0F172A"/></a:solidFill></a:rPr><a:t>${xmlEsc(sTitle)}</a:t></a:r></a:p></p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="Bullets"/><p:cNvSpPr><a:spLocks noGrp="1"/></p:cNvSpPr><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="600000" y="1350000"/><a:ext cx="$textCx" cy="4950000"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></p:spPr>
        <p:txBody><a:bodyPr wrap="square"/><a:lstStyle/>
$bulletsXml
        </p:txBody>
      </p:sp>
$picXml
    </p:spTree>
  </p:cSld>
</p:sld>""".toByteArray()
            )
            zip.closeEntry()
        }

        zip.finish()
    }
}

private fun excelColRef(colIdx: Int): String {
    var letter = ""
    var n = colIdx + 1
    while (n > 0) {
        val rem = (n - 1) % 26
        letter = ('A'.code + rem).toChar() + letter
        n = (n - 1) / 26
    }
    return letter
}

/**
 * Generates an authentic OpenXML Excel (.xlsx) workbook in Downloads.
 */
fun exportScanToXlsx(context: Context, title: String, rows: List<List<String>>): Uri? {
    val cleanName = "${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Table.xlsx"
    val safeRows = if (rows.isEmpty()) listOf(listOf("Document", title)) else rows

    return saveBytesToDownloads(
        context,
        cleanName,
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    ) { os ->
        val zip = ZipOutputStream(os)

        zip.putNextEntry(ZipEntry("[Content_Types].xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/contenttypes">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("_rels/.rels"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("xl/_rels/workbook.xml.rels"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("xl/workbook.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets><sheet name="Scanned_Table" sheetId="1" r:id="rId1"/></sheets>
</workbook>""".toByteArray()
        )
        zip.closeEntry()

        zip.putNextEntry(ZipEntry("xl/styles.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><name val="Calibri"/></font></fonts>
  <fills count="2"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFE6F7F3"/></patternFill></fill></fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="1" borderId="0" xfId="0" applyFont="1" applyFill="1"/></cellXfs>
</styleSheet>""".toByteArray()
        )
        zip.closeEntry()

        val rowsXml = safeRows.mapIndexed { rIdx, row ->
            val cellsXml = row.mapIndexed { cIdx, rawVal ->
                val ref = "${excelColRef(cIdx)}${rIdx + 1}"
                val sAttr = if (rIdx == 0) " s=\"1\"" else " s=\"0\""
                val t = rawVal.trim()
                val num = t.toDoubleOrNull()
                if (t.isNotEmpty() && num != null && t.matches("^-?\\d+(\\.\\d+)?$".toRegex())) {
                    "<c r=\"$ref\"$sAttr><v>$t</v></c>"
                } else {
                    "<c r=\"$ref\"$sAttr t=\"inlineStr\"><is><t>${xmlEsc(t)}</t></is></c>"
                }
            }.joinToString("")
            "    <row r=\"${rIdx + 1}\">$cellsXml</row>"
        }.joinToString("\n")

        zip.putNextEntry(ZipEntry("xl/worksheets/sheet1.xml"))
        zip.write(
            """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
$rowsXml
  </sheetData>
</worksheet>""".toByteArray()
        )
        zip.closeEntry()
        zip.finish()
    }
}

fun exportScanToCsv(context: Context, title: String, rows: List<List<String>>): Uri? {
    val cleanName = "${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Table.csv"
    val csv = rows.joinToString("\n") { row ->
        row.joinToString(",") { cell ->
            if (cell.contains(",") || cell.contains("\"") || cell.contains("\n")) {
                "\"${cell.replace("\"", "\"\"")}\""
            } else {
                cell
            }
        }
    }
    return saveBytesToDownloads(context, cleanName, "text/csv") { os ->
        os.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        os.write(csv.toByteArray(Charsets.UTF_8))
    }
}

@Composable
fun ScannerAiTranslateDialog(
    context: Context,
    targetLanguage: String,
    translatedText: String,
    errorMessage: String?,
    isLoading: Boolean,
    onSelectLanguage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val langs = listOf("Urdu", "English", "Arabic", "Pashto", "Hindi", "Spanish", "French", "Chinese")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Translate, null, tint = Color(0xFF00838F))
                Text("AI Document Translator", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.take(4).forEach { lang ->
                        FilterChip(
                            selected = targetLanguage == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang, fontSize = 11.sp) }
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    langs.drop(4).forEach { lang ->
                        FilterChip(
                            selected = targetLanguage == lang,
                            onClick = { onSelectLanguage(lang) },
                            label = { Text(lang, fontSize = 11.sp) }
                        )
                    }
                }

                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                }

                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 16.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Translating document into $targetLanguage...", fontSize = 12.sp)
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Text(
                            text = translatedText.ifBlank { "Select a target language above to translate." },
                            modifier = Modifier.padding(10.dp),
                            fontSize = 12.sp,
                            lineHeight = 17.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && translatedText.isNotBlank(),
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Translated Text", translatedText))
                    Toast.makeText(context, "Translation copied!", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ScannerAiSummaryDialog(
    context: Context,
    summaryText: String,
    answerText: String,
    errorMessage: String?,
    isLoading: Boolean,
    onAskQuestion: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var question by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.AutoAwesome, null, tint = Color(0xFF00C853))
                Text("AI Summary & Ask Document", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (errorMessage != null) {
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, fontSize = 11.sp)
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (isLoading) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(20.dp))
                                Text("Analyzing scan with Gemini AI...", fontSize = 12.sp)
                            }
                        }
                    } else {
                        Text(
                            text = answerText.ifBlank { summaryText }.ifBlank { "Analyzing document..." },
                            modifier = Modifier.padding(10.dp),
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = question,
                        onValueChange = { question = it },
                        placeholder = { Text("Ask any question about scan...", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !isLoading && question.isNotBlank(),
                        onClick = {
                            val q = question.trim()
                            question = ""
                            onAskQuestion(q)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00CFA3))
                    ) {
                        Icon(Icons.Default.Send, null, tint = Color.Black, modifier = Modifier.size(16.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && (answerText.isNotBlank() || summaryText.isNotBlank()),
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("AI Summary", answerText.ifBlank { summaryText }))
                    Toast.makeText(context, "Insights copied!", Toast.LENGTH_SHORT).show()
                }
            ) {
                Icon(Icons.Default.ContentCopy, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun ToPptExportDialog(
    context: Context,
    title: String,
    slides: List<Pair<String, List<String>>>,
    pptxUri: Uri?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Description, null, tint = Color(0xFFE65100))
                Text("PowerPoint (.pptx) Ready", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Building OpenXML PowerPoint (.pptx)...", fontSize = 13.sp)
                    }
                } else {
                    if (errorMessage != null) {
                        Text(errorMessage, color = Color(0xFFE65100), fontSize = 11.sp)
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("File: ${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Slides.pptx", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                            Text("Slides: ${slides.size} · Embedded scan visual + editable bullets", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Text("Saved in Downloads folder", fontSize = 10.sp, color = Color(0xFF2E7D32))
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            slides.forEachIndexed { idx, (sTitle, bullets) ->
                                Text("Slide ${idx + 1}: $sTitle", fontWeight = FontWeight.Bold, fontSize = 11.5.sp)
                                bullets.forEach { b ->
                                    Text("• $b", fontSize = 10.5.sp)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isLoading && pptxUri != null) {
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(pptxUri, "application/vnd.openxmlformats-officedocument.presentationml.presentation")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Saved to Downloads!", Toast.LENGTH_LONG).show()
                    }
                }) {
                    Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open PPTX")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isLoading && pptxUri != null) {
                    OutlinedButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                            putExtra(Intent.EXTRA_STREAM, pptxUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share PowerPoint"))
                    }) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}

@Composable
fun ToExcelExportDialog(
    context: Context,
    title: String,
    rows: List<List<String>>,
    xlsxUri: Uri?,
    csvUri: Uri?,
    isLoading: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.TableChart, null, tint = Color(0xFF00C853))
                Text("Excel (.xlsx / .csv) Ready", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isLoading) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp))
                        Text("Extracting table & building Excel (.xlsx)...", fontSize = 13.sp)
                    }
                } else {
                    if (errorMessage != null) {
                        Text(errorMessage, color = Color(0xFFE65100), fontSize = 11.sp)
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("File: ${title.replace("[^a-zA-Z0-9._-]".toRegex(), "_")}_Table.xlsx", fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp)
                            Text("Extracted ${rows.size} row(s) saved to Downloads", fontSize = 11.sp, color = Color(0xFF2E7D32))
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
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            rows.take(12).forEachIndexed { idx, row ->
                                Text(
                                    text = row.joinToString("  |  "),
                                    fontSize = 11.sp,
                                    fontWeight = if (idx == 0) FontWeight.Bold else FontWeight.Normal,
                                    color = if (idx == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!isLoading && xlsxUri != null) {
                Button(onClick = {
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(xlsxUri, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: Exception) {
                        Toast.makeText(context, "Saved to Downloads!", Toast.LENGTH_LONG).show()
                    }
                }) {
                    Icon(Icons.Default.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Open XLSX")
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val shareTarget = xlsxUri ?: csvUri
                if (!isLoading && shareTarget != null) {
                    OutlinedButton(onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = if (xlsxUri != null) "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" else "text/csv"
                            putExtra(Intent.EXTRA_STREAM, shareTarget)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Spreadsheet"))
                    }) {
                        Icon(Icons.Default.Share, null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Share")
                    }
                }
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        }
    )
}
