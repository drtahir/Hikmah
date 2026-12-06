package com.drtahir.studentkit.data

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class LeaveOrgCategory(val label: String) {
    HOSPITAL("Hospital / Clinic"),
    SCHOOL("School / College"),
    CORPORATE("Corporate / Office"),
    GOVT("Govt Department"),
    SHOP("Shop / Retail"),
    FACTORY("Factory / Workshop"),
    NGO("NGO / Trust"),
    OTHER("Other Organization")
}

enum class LeaveTypeKey(
    val label: String,
    val shortCode: String,
    val colorHex: Long
) {
    CASUAL("Casual Leave", "CL", 0xFF4F46E5),
    SICK("Sick / Medical Leave", "SL", 0xFFE11D48),
    EARNED("Earned / Annual Leave", "EL", 0xFF059669),
    DUTY("Official / Duty Leave", "OD", 0xFF0284C7),
    HALF_DAY("Half-Day Leave", "HD", 0xFFD97706),
    SHORT("Short Leave (Hours)", "SH", 0xFFEA580C),
    UNPAID("Leave Without Pay", "LWP", 0xFF475569),
    PARENTAL("Maternity / Paternity", "ML", 0xFFC026D3),
    CUSTOM("Other / Custom Leave", "OT", 0xFF7C3AED)
}

enum class LeaveStatus(val label: String, val colorHex: Long) {
    APPROVED("Approved", 0xFF059669),
    PENDING("Pending", 0xFFD97706),
    REJECTED("Rejected", 0xFFE11D48),
    CANCELLED("Cancelled", 0xFF64748B)
}

enum class LeaveWeekendRule(val label: String) {
    SUNDAY_ONLY("Sunday Only (6-day week)"),
    SAT_SUN("Saturday & Sunday (5-day week)"),
    NONE("No Weekly Off (24/7 Shifts)")
}

data class LeaveOrgProfile(
    val name: String = "My Organization",
    val category: LeaveOrgCategory = LeaveOrgCategory.HOSPITAL,
    val address: String = "Main Campus / Office Block",
    val signatoryName: String = "HR / Admin Officer",
    val signatoryTitle: String = "Authorized Signatory",
    val defaultCasualQuota: Int = 15,
    val defaultSickQuota: Int = 12,
    val defaultEarnedQuota: Int = 20,
    val weekendRule: LeaveWeekendRule = LeaveWeekendRule.SUNDAY_ONLY
)

data class LeaveEmployee(
    val id: String,
    val empCode: String,
    val name: String,
    val designation: String,
    val department: String,
    val phone: String = "",
    val casualQuota: Int = 15,
    val sickQuota: Int = 12,
    val earnedQuota: Int = 20
)

data class LeaveRecord(
    val id: String,
    val employeeId: String,
    val employeeName: String,
    val designation: String,
    val department: String,
    val leaveType: LeaveTypeKey,
    val customTypeLabel: String = "",
    val fromDate: String,
    val toDate: String,
    val appliedDate: String,
    val days: Double,
    val excludeWeekends: Boolean,
    val reason: String,
    val relieverName: String = "",
    val status: LeaveStatus = LeaveStatus.APPROVED,
    val approvedBy: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    fun displayTypeLabel(): String =
        if (leaveType == LeaveTypeKey.CUSTOM && customTypeLabel.isNotBlank()) customTypeLabel.trim()
        else leaveType.label
}

data class LeaveStoreState(
    val org: LeaveOrgProfile = LeaveOrgProfile(),
    val employees: List<LeaveEmployee> = emptyList(),
    val leaves: List<LeaveRecord> = emptyList()
)

object LeaveManagerRepository {
    private const val FILE_NAME = "leave_manager_v1.json"
    private val DATE_FMT = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    fun todayIso(): String = DATE_FMT.format(Calendar.getInstance().time)

    fun formatDays(d: Double): String {
        return if (d % 1.0 == 0.0) d.toInt().toString()
        else String.format(Locale.US, "%.1f", d).removeSuffix(".0")
    }

    fun load(context: Context): LeaveStoreState {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return LeaveStoreState()
        return try {
            val root = JSONObject(file.readText())
            val orgObj = root.optJSONObject("org")
            val org = if (orgObj != null) {
                LeaveOrgProfile(
                    name = orgObj.optString("name", "My Organization"),
                    category = LeaveOrgCategory.values().firstOrNull { it.name == orgObj.optString("category") } ?: LeaveOrgCategory.HOSPITAL,
                    address = orgObj.optString("address", "Main Campus / Office Block"),
                    signatoryName = orgObj.optString("signatoryName", "HR / Admin Officer"),
                    signatoryTitle = orgObj.optString("signatoryTitle", "Authorized Signatory"),
                    defaultCasualQuota = orgObj.optInt("defaultCasualQuota", 15),
                    defaultSickQuota = orgObj.optInt("defaultSickQuota", 12),
                    defaultEarnedQuota = orgObj.optInt("defaultEarnedQuota", 20),
                    weekendRule = LeaveWeekendRule.values().firstOrNull { it.name == orgObj.optString("weekendRule") } ?: LeaveWeekendRule.SUNDAY_ONLY
                )
            } else LeaveOrgProfile()

            val empArr = root.optJSONArray("employees") ?: JSONArray()
            val emps = buildList {
                for (i in 0 until empArr.length()) {
                    val o = empArr.getJSONObject(i)
                    add(
                        LeaveEmployee(
                            id = o.getString("id"),
                            empCode = o.optString("empCode", "EMP-${101 + i}"),
                            name = o.getString("name"),
                            designation = o.optString("designation", "Staff"),
                            department = o.optString("department", "General"),
                            phone = o.optString("phone", ""),
                            casualQuota = o.optInt("casualQuota", org.defaultCasualQuota),
                            sickQuota = o.optInt("sickQuota", org.defaultSickQuota),
                            earnedQuota = o.optInt("earnedQuota", org.defaultEarnedQuota)
                        )
                    )
                }
            }

            val lvArr = root.optJSONArray("leaves") ?: JSONArray()
            val leaves = buildList {
                for (i in 0 until lvArr.length()) {
                    val o = lvArr.getJSONObject(i)
                    add(
                        LeaveRecord(
                            id = o.getString("id"),
                            employeeId = o.getString("employeeId"),
                            employeeName = o.getString("employeeName"),
                            designation = o.optString("designation", ""),
                            department = o.optString("department", "General"),
                            leaveType = LeaveTypeKey.values().firstOrNull { it.name == o.optString("leaveType") } ?: LeaveTypeKey.CASUAL,
                            customTypeLabel = o.optString("customTypeLabel", ""),
                            fromDate = o.getString("fromDate"),
                            toDate = o.getString("toDate"),
                            appliedDate = o.optString("appliedDate", o.getString("fromDate")),
                            days = o.optDouble("days", 1.0),
                            excludeWeekends = o.optBoolean("excludeWeekends", true),
                            reason = o.optString("reason", ""),
                            relieverName = o.optString("relieverName", ""),
                            status = LeaveStatus.values().firstOrNull { it.name == o.optString("status") } ?: LeaveStatus.APPROVED,
                            approvedBy = o.optString("approvedBy", org.signatoryName),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            LeaveStoreState(org = org, employees = emps, leaves = leaves)
        } catch (_: Exception) {
            LeaveStoreState()
        }
    }

    fun save(context: Context, state: LeaveStoreState) {
        try {
            val root = JSONObject()
            val orgObj = JSONObject().apply {
                put("name", state.org.name)
                put("category", state.org.category.name)
                put("address", state.org.address)
                put("signatoryName", state.org.signatoryName)
                put("signatoryTitle", state.org.signatoryTitle)
                put("defaultCasualQuota", state.org.defaultCasualQuota)
                put("defaultSickQuota", state.org.defaultSickQuota)
                put("defaultEarnedQuota", state.org.defaultEarnedQuota)
                put("weekendRule", state.org.weekendRule.name)
            }
            root.put("org", orgObj)

            val empArr = JSONArray()
            state.employees.forEach { e ->
                empArr.put(
                    JSONObject().apply {
                        put("id", e.id)
                        put("empCode", e.empCode)
                        put("name", e.name)
                        put("designation", e.designation)
                        put("department", e.department)
                        put("phone", e.phone)
                        put("casualQuota", e.casualQuota)
                        put("sickQuota", e.sickQuota)
                        put("earnedQuota", e.earnedQuota)
                    }
                )
            }
            root.put("employees", empArr)

            val lvArr = JSONArray()
            state.leaves.forEach { l ->
                lvArr.put(
                    JSONObject().apply {
                        put("id", l.id)
                        put("employeeId", l.employeeId)
                        put("employeeName", l.employeeName)
                        put("designation", l.designation)
                        put("department", l.department)
                        put("leaveType", l.leaveType.name)
                        put("customTypeLabel", l.customTypeLabel)
                        put("fromDate", l.fromDate)
                        put("toDate", l.toDate)
                        put("appliedDate", l.appliedDate)
                        put("days", l.days)
                        put("excludeWeekends", l.excludeWeekends)
                        put("reason", l.reason)
                        put("relieverName", l.relieverName)
                        put("status", l.status.name)
                        put("approvedBy", l.approvedBy)
                        put("createdAt", l.createdAt)
                    }
                )
            }
            root.put("leaves", lvArr)

            val tmpFile = File(context.filesDir, "$FILE_NAME.tmp")
            val destFile = File(context.filesDir, FILE_NAME)
            tmpFile.writeText(root.toString())
            if (destFile.exists()) destFile.delete()
            tmpFile.renameTo(destFile)
        } catch (_: Exception) {
        }
    }

    fun buildSampleStore(): LeaveStoreState {
        val cal = Calendar.getInstance()
        val ym = String.format(Locale.US, "%04d-%02d", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
        val org = LeaveOrgProfile(
            name = "Al-Shifa Medical & Academic Center",
            category = LeaveOrgCategory.HOSPITAL,
            address = "Main University Road, Suite 04",
            signatoryName = "Dr. Tahir Khan",
            signatoryTitle = "Medical Superintendent"
        )
        val emps = listOf(
            LeaveEmployee("emp_1", "EMP-101", "Dr. Ayesha Siddiqa", "Senior Medical Officer", "Emergency Ward", "923001234567"),
            LeaveEmployee("emp_2", "EMP-102", "Imran Ullah", "Head Clerk / HR", "Administration", "923459876543"),
            LeaveEmployee("emp_3", "EMP-103", "Sana Mir", "Charge Nurse", "ICU Unit", "923127654321"),
            LeaveEmployee("emp_4", "EMP-104", "Bilal Ahmed", "Pharmacy Dispenser", "Pharmacy", "923335554443")
        )
        val leaves = listOf(
            LeaveRecord("lv_1", "emp_1", "Dr. Ayesha Siddiqa", "Senior Medical Officer", "Emergency Ward", LeaveTypeKey.CASUAL, "", "$ym-03", "$ym-04", "$ym-02", 2.0, true, "Urgent family commitment out of station", "Dr. Kamran", LeaveStatus.APPROVED, org.signatoryName),
            LeaveRecord("lv_2", "emp_1", "Dr. Ayesha Siddiqa", "Senior Medical Officer", "Emergency Ward", LeaveTypeKey.SICK, "", "$ym-12", "$ym-12", "$ym-12", 1.0, false, "Acute fever & viral flu", "Dr. Nadia", LeaveStatus.APPROVED, org.signatoryName),
            LeaveRecord("lv_3", "emp_2", "Imran Ullah", "Head Clerk / HR", "Administration", LeaveTypeKey.DUTY, "", "$ym-08", "$ym-09", "$ym-07", 2.0, false, "Directorate audit & treasury verification duty", "Usman Ali", LeaveStatus.APPROVED, org.signatoryName),
            LeaveRecord("lv_4", "emp_3", "Sana Mir", "Charge Nurse", "ICU Unit", LeaveTypeKey.HALF_DAY, "", "$ym-15", "$ym-15", "$ym-15", 0.5, false, "Morning medical appointment (half shift)", "Nurse Hina", LeaveStatus.APPROVED, org.signatoryName),
            LeaveRecord("lv_5", "emp_4", "Bilal Ahmed", "Pharmacy Dispenser", "Pharmacy", LeaveTypeKey.SICK, "", "$ym-18", "$ym-19", "$ym-18", 2.0, true, "Dental extraction & rest advised", "Tariq Shah", LeaveStatus.PENDING, org.signatoryName)
        )
        return LeaveStoreState(org = org, employees = emps, leaves = leaves)
    }

    private fun parseIso(iso: String): Calendar? {
        return try {
            val parts = iso.split("-")
            if (parts.size != 3) return null
            Calendar.getInstance().apply {
                clear()
                set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
            }
        } catch (_: Exception) {
            null
        }
    }

    fun computeLeaveDays(
        fromDate: String,
        toDate: String,
        leaveType: LeaveTypeKey,
        excludeWeekends: Boolean,
        weekendRule: LeaveWeekendRule
    ): Double {
        if (leaveType == LeaveTypeKey.HALF_DAY) return 0.5
        if (leaveType == LeaveTypeKey.SHORT) return 0.25
        val start = parseIso(fromDate) ?: return 1.0
        val end = parseIso(toDate) ?: return 1.0
        if (end.before(start)) return 1.0

        var count = 0
        val cursor = start.clone() as Calendar
        var safety = 0
        while (!cursor.after(end) && safety < 400) {
            val dow = cursor.get(Calendar.DAY_OF_WEEK)
            val isWeekend = when (weekendRule) {
                LeaveWeekendRule.SUNDAY_ONLY -> dow == Calendar.SUNDAY
                LeaveWeekendRule.SAT_SUN -> dow == Calendar.SUNDAY || dow == Calendar.SATURDAY
                LeaveWeekendRule.NONE -> false
            }
            if (!excludeWeekends || !isWeekend) count++
            cursor.add(Calendar.DAY_OF_MONTH, 1)
            safety++
        }
        return max(0.5, count.toDouble())
    }

    fun getDaysInMonthForLeave(leave: LeaveRecord, year: Int, month1To12: Int): Double {
        val mStart = Calendar.getInstance().apply { clear(); set(year, month1To12 - 1, 1) }
        val mEnd = Calendar.getInstance().apply {
            clear()
            set(year, month1To12 - 1, 1)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
        }
        val lStart = parseIso(leave.fromDate) ?: return 0.0
        val lEnd = parseIso(leave.toDate) ?: return 0.0
        if (lEnd.before(mStart) || lStart.after(mEnd)) return 0.0
        if (!lStart.before(mStart) && !lEnd.after(mEnd)) return leave.days

        val overlapStart = if (lStart.after(mStart)) lStart else mStart
        val overlapEnd = if (lEnd.before(mEnd)) lEnd else mEnd
        val overlapCalDays = ((overlapEnd.timeInMillis - overlapStart.timeInMillis) / 86400000L).toInt() + 1
        val totalCalDays = max(1, ((lEnd.timeInMillis - lStart.timeInMillis) / 86400000L).toInt() + 1)
        val raw = (overlapCalDays.toDouble() / totalCalDays.toDouble()) * leave.days
        return (raw * 10.0).roundToInt() / 10.0
    }

    // -------------------------------------------------------------------------
    // NATIVE ANDROID PDF GENERATORS (A4 595x842 pt)
    // -------------------------------------------------------------------------
    data class GeneratedReport(
        val pdfFile: File,
        val displayFileName: String,
        val whatsappSummary: String
    )

    private fun prepareCacheFile(context: Context, name: String): File {
        val dir = File(context.cacheDir, "leave_reports")
        if (!dir.exists()) dir.mkdirs()
        return File(dir, name)
    }

    fun generateEmployeeMonthlyPdf(
        context: Context,
        store: LeaveStoreState,
        emp: LeaveEmployee,
        year: Int,
        month1To12: Int
    ): GeneratedReport {
        val monthLabel = "${MONTH_NAMES[month1To12 - 1]} $year"
        val records = store.leaves
            .mapNotNull { rec ->
                if (rec.employeeId != emp.id) null
                else {
                    val md = getDaysInMonthForLeave(rec, year, month1To12)
                    if (md > 0.0) rec to md else null
                }
            }
            .sortedBy { it.first.fromDate }

        val byType = mutableMapOf<LeaveTypeKey, Double>().withDefault { 0.0 }
        var approvedTotal = 0.0
        records.forEach { (rec, md) ->
            if (rec.status == LeaveStatus.APPROVED) {
                byType[rec.leaveType] = byType.getValue(rec.leaveType) + md
                approvedTotal += md
            }
        }
        var ytdCasual = 0.0
        var ytdSick = 0.0
        var ytdEarned = 0.0
        store.leaves.filter { it.employeeId == emp.id && it.status == LeaveStatus.APPROVED }.forEach { rec ->
            for (m in 1..12) {
                val d = getDaysInMonthForLeave(rec, year, m)
                if (d > 0.0) {
                    when (rec.leaveType) {
                        LeaveTypeKey.CASUAL -> ytdCasual += d
                        LeaveTypeKey.SICK -> ytdSick += d
                        LeaveTypeKey.EARNED -> ytdEarned += d
                        else -> {}
                    }
                }
            }
        }

        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas

        val headerBg = Paint().apply { color = Color.rgb(76, 29, 149) }
        val softVioletBg = Paint().apply { color = Color.rgb(245, 243, 255) }
        val cardBg = Paint().apply { color = Color.rgb(248, 250, 252) }
        val borderPaint = Paint().apply {
            color = Color.rgb(203, 213, 225)
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
        }
        val subWhitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(221, 214, 254)
            textSize = 9.5f
        }
        val boldDark = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
        }
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(51, 65, 85)
            textSize = 9f
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(100, 116, 139)
            textSize = 8f
        }

        // Top Banner
        canvas.drawRect(0f, 0f, pageW.toFloat(), 84f, headerBg)
        canvas.drawText(store.org.name.uppercase(), 32f, 30f, titlePaint)
        canvas.drawText("${store.org.category.label}  •  ${store.org.address}", 32f, 47f, subWhitePaint)
        canvas.drawText("EMPLOYEE MONTHLY LEAVE STATEMENT — ${monthLabel.uppercase()}", 32f, 67f, titlePaint.apply { textSize = 11f })

        // Employee Profile Box
        val profileRect = RectF(32f, 98f, (pageW - 32).toFloat(), 160f)
        canvas.drawRoundRect(profileRect, 6f, 6f, softVioletBg)
        canvas.drawRoundRect(profileRect, 6f, 6f, borderPaint)
        canvas.drawText(emp.name, 44f, 118f, boldDark.apply { textSize = 12f })
        canvas.drawText("Designation: ${emp.designation}   |   Department: ${emp.department}", 44f, 134f, textPaint)
        canvas.drawText("Employee ID: ${emp.empCode}   |   Contact: ${emp.phone.ifBlank { "N/A" }}   |   Issued: ${todayIso()}", 44f, 149f, mutedPaint)

        var y = 182f
        canvas.drawText("Monthly Breakdown ($monthLabel)", 32f, y, boldDark.apply { textSize = 11f })
        y += 10f

        val boxes = listOf(
            Triple("TOTAL MONTH", "${formatDays(approvedTotal)} d", "${records.size} entries"),
            Triple("CASUAL (CL)", "${formatDays(byType.getValue(LeaveTypeKey.CASUAL))} d", "YTD ${formatDays(ytdCasual)}/${emp.casualQuota}"),
            Triple("SICK (SL)", "${formatDays(byType.getValue(LeaveTypeKey.SICK))} d", "YTD ${formatDays(ytdSick)}/${emp.sickQuota}"),
            Triple("EARNED (EL)", "${formatDays(byType.getValue(LeaveTypeKey.EARNED))} d", "YTD ${formatDays(ytdEarned)}/${emp.earnedQuota}"),
            Triple("DUTY / HALF", "${formatDays(byType.getValue(LeaveTypeKey.DUTY) + byType.getValue(LeaveTypeKey.HALF_DAY) + byType.getValue(LeaveTypeKey.SHORT))} d", "OD/HD/SH"),
            Triple("LWP / OTHER", "${formatDays(byType.getValue(LeaveTypeKey.UNPAID) + byType.getValue(LeaveTypeKey.PARENTAL) + byType.getValue(LeaveTypeKey.CUSTOM))} d", "Unpaid & Other")
        )
        val boxW = (pageW - 64f - 20f) / 3f
        boxes.forEachIndexed { idx, (lbl, valStr, subStr) ->
            val col = idx % 3
            val row = idx / 3
            val bx = 32f + col * (boxW + 10f)
            val by = y + row * 46f
            val r = RectF(bx, by, bx + boxW, by + 38f)
            canvas.drawRoundRect(r, 4f, 4f, cardBg)
            canvas.drawRoundRect(r, 4f, 4f, borderPaint)
            canvas.drawText(lbl, bx + 8f, by + 13f, mutedPaint.apply { textSize = 7.5f; typeface = Typeface.DEFAULT_BOLD })
            canvas.drawText(valStr, bx + 8f, by + 29f, boldDark.apply { textSize = 11f })
            canvas.drawText(subStr, bx + boxW - 8f - mutedPaint.measureText(subStr), by + 29f, mutedPaint.apply { typeface = Typeface.DEFAULT })
        }

        y += 108f
        canvas.drawText("Chronological Leave Applications", 32f, y, boldDark.apply { textSize = 11f })
        y += 10f

        fun drawTableHeader(c: Canvas, topY: Float) {
            c.drawRect(32f, topY, (pageW - 32).toFloat(), topY + 22f, Paint().apply { color = Color.rgb(30, 27, 75) })
            val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD }
            c.drawText("#", 40f, topY + 14f, thPaint)
            c.drawText("Dates", 62f, topY + 14f, thPaint)
            c.drawText("Leave Type", 172f, topY + 14f, thPaint)
            c.drawText("Days", 285f, topY + 14f, thPaint)
            c.drawText("Reason / Covering", 325f, topY + 14f, thPaint)
            c.drawText("Status", (pageW - 84).toFloat(), topY + 14f, thPaint)
        }

        drawTableHeader(canvas, y)
        y += 22f

        if (records.isEmpty()) {
            canvas.drawText("No leave applications recorded in $monthLabel (100% Attendance).", 40f, y + 18f, mutedPaint.apply { textSize = 9.5f })
            y += 28f
        } else {
            records.forEachIndexed { idx, (rec, md) ->
                if (y > pageH - 90f) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                    canvas = page.canvas
                    y = 32f
                    drawTableHeader(canvas, y)
                    y += 22f
                }
                if (idx % 2 == 0) {
                    canvas.drawRect(32f, y, (pageW - 32).toFloat(), y + 26f, cardBg)
                }
                canvas.drawLine(32f, y + 26f, (pageW - 32).toFloat(), y + 26f, borderPaint)
                canvas.drawText("${idx + 1}", 40f, y + 16f, textPaint)
                val dateLabel = if (rec.fromDate == rec.toDate) rec.fromDate else "${rec.fromDate}→${rec.toDate.takeLast(5)}"
                canvas.drawText(dateLabel, 62f, y + 16f, textPaint)
                canvas.drawText("${rec.leaveType.shortCode} - ${rec.displayTypeLabel().take(18)}", 172f, y + 16f, boldDark.apply { textSize = 8.5f })
                canvas.drawText(formatDays(md), 287f, y + 16f, textPaint)
                val reasonSnippet = (rec.reason + if (rec.relieverName.isNotBlank()) " (${rec.relieverName})" else "").take(32)
                canvas.drawText(reasonSnippet, 325f, y + 16f, mutedPaint.apply { textSize = 8f })
                canvas.drawText(rec.status.name, (pageW - 84).toFloat(), y + 16f, boldDark.apply { textSize = 8f })
                y += 26f
            }
        }

        val sigY = max(y + 42f, pageH - 72f)
        canvas.drawLine(32f, sigY, 175f, sigY, borderPaint)
        canvas.drawLine((pageW - 195).toFloat(), sigY, (pageW - 32).toFloat(), sigY, borderPaint)
        canvas.drawText("Employee Signature", 32f, sigY + 13f, mutedPaint)
        canvas.drawText("${store.org.signatoryName} (${store.org.signatoryTitle})", (pageW - 195).toFloat(), sigY + 13f, boldDark.apply { textSize = 8.5f })

        doc.finishPage(page)

        val safeEmp = emp.name.replace(Regex("[^a-zA-Z0-9]+"), "_")
        val fileName = "Leave_Report_${safeEmp}_${MONTH_NAMES[month1To12 - 1]}_${year}.pdf"
        val outFile = prepareCacheFile(context, fileName)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()

        val lines = records.mapIndexed { i, (r, md) ->
            val dt = if (r.fromDate == r.toDate) r.fromDate else "${r.fromDate} to ${r.toDate}"
            "${i + 1}. $dt | ${r.displayTypeLabel()} (${formatDays(md)}d) [${r.status.label}] - ${r.reason}"
        }
        val summary = buildString {
            appendLine("*${store.org.name}*")
            appendLine("📄 *Leave Record — $monthLabel*")
            appendLine("👤 *${emp.name}* (${emp.designation}, ${emp.department})")
            appendLine("📊 Total Approved: *${formatDays(approvedTotal)} days*")
            appendLine("• Casual: ${formatDays(byType.getValue(LeaveTypeKey.CASUAL))}d (YTD ${formatDays(ytdCasual)}/${emp.casualQuota})")
            appendLine("• Sick: ${formatDays(byType.getValue(LeaveTypeKey.SICK))}d (YTD ${formatDays(ytdSick)}/${emp.sickQuota})")
            appendLine("• Earned: ${formatDays(byType.getValue(LeaveTypeKey.EARNED))}d (YTD ${formatDays(ytdEarned)}/${emp.earnedQuota})")
            val otherSum = approvedTotal - byType.getValue(LeaveTypeKey.CASUAL) - byType.getValue(LeaveTypeKey.SICK) - byType.getValue(LeaveTypeKey.EARNED)
            if (otherSum > 0) appendLine("• Duty/Half/LWP/Other: ${formatDays(otherSum)}d")
            appendLine()
            if (lines.isNotEmpty()) {
                appendLine("*Details:*")
                lines.forEach { appendLine(it) }
            } else {
                appendLine("✅ Full attendance (0 leaves recorded this month).")
            }
            appendLine()
            append("_Issued by ${store.org.signatoryName} (${store.org.signatoryTitle})_")
        }
        return GeneratedReport(outFile, fileName, summary)
    }

    fun generateOrgMonthlyPdf(
        context: Context,
        store: LeaveStoreState,
        year: Int,
        month1To12: Int
    ): GeneratedReport {
        val monthLabel = "${MONTH_NAMES[month1To12 - 1]} $year"
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
        var canvas = page.canvas

        val headerBg = Paint().apply { color = Color.rgb(30, 27, 75) }
        val rowBg = Paint().apply { color = Color.rgb(248, 250, 252) }
        val borderPaint = Paint().apply { color = Color.rgb(203, 213, 225); strokeWidth = 1f }
        val whiteBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14f; typeface = Typeface.DEFAULT_BOLD }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(221, 214, 254); textSize = 9f }
        val boldDark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 9f; typeface = Typeface.DEFAULT_BOLD }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(100, 116, 139); textSize = 7.5f }

        canvas.drawRect(0f, 0f, pageW.toFloat(), 78f, headerBg)
        canvas.drawText(store.org.name.uppercase(), 32f, 28f, whiteBold)
        canvas.drawText("${store.org.category.label}  •  ${store.org.address}", 32f, 44f, whiteSub)
        canvas.drawText("ORGANIZATION MONTHLY LEAVE REGISTER — ${monthLabel.uppercase()}", 32f, 62f, whiteBold.apply { textSize = 10.5f })

        var y = 96f
        fun drawHeader(c: Canvas, topY: Float) {
            c.drawRect(32f, topY, (pageW - 32).toFloat(), topY + 22f, Paint().apply { color = Color.rgb(76, 29, 149) })
            val th = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 8.5f; typeface = Typeface.DEFAULT_BOLD }
            c.drawText("Employee & Designation", 40f, topY + 14f, th)
            c.drawText("CL", 295f, topY + 14f, th)
            c.drawText("SL", 338f, topY + 14f, th)
            c.drawText("EL", 381f, topY + 14f, th)
            c.drawText("OD/HD", 424f, topY + 14f, th)
            c.drawText("LWP/Ot", 476f, topY + 14f, th)
            c.drawText("Total", 530f, topY + 14f, th)
        }
        drawHeader(canvas, y)
        y += 22f

        var grandTotal = 0.0
        val summaryLines = mutableListOf<String>()

        store.employees.forEachIndexed { idx, emp ->
            if (y > pageH - 70f) {
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                canvas = page.canvas
                y = 32f
                drawHeader(canvas, y)
                y += 22f
            }
            var cl = 0.0; var sl = 0.0; var el = 0.0; var odhd = 0.0; var lwp = 0.0; var tot = 0.0
            store.leaves.filter { it.employeeId == emp.id && it.status == LeaveStatus.APPROVED }.forEach { l ->
                val d = getDaysInMonthForLeave(l, year, month1To12)
                if (d > 0.0) {
                    tot += d
                    when (l.leaveType) {
                        LeaveTypeKey.CASUAL -> cl += d
                        LeaveTypeKey.SICK -> sl += d
                        LeaveTypeKey.EARNED -> el += d
                        LeaveTypeKey.DUTY, LeaveTypeKey.HALF_DAY, LeaveTypeKey.SHORT -> odhd += d
                        else -> lwp += d
                    }
                }
            }
            grandTotal += tot
            if (tot > 0.0) {
                summaryLines.add("• *${emp.name}* (${emp.designation}): ${formatDays(tot)}d [CL:${formatDays(cl)} SL:${formatDays(sl)} EL:${formatDays(el)}]")
            }

            if (idx % 2 == 0) canvas.drawRect(32f, y, (pageW - 32).toFloat(), y + 28f, rowBg)
            canvas.drawLine(32f, y + 28f, (pageW - 32).toFloat(), y + 28f, borderPaint)
            canvas.drawText("${emp.name} (${emp.empCode})".take(36), 40f, y + 12f, boldDark)
            canvas.drawText("${emp.designation} • ${emp.department}".take(42), 40f, y + 23f, mutedPaint)
            canvas.drawText(formatDays(cl), 295f, y + 17f, boldDark)
            canvas.drawText(formatDays(sl), 338f, y + 17f, boldDark)
            canvas.drawText(formatDays(el), 381f, y + 17f, boldDark)
            canvas.drawText(formatDays(odhd), 428f, y + 17f, boldDark)
            canvas.drawText(formatDays(lwp), 482f, y + 17f, boldDark)
            canvas.drawText("${formatDays(tot)}d", 530f, y + 17f, boldDark)
            y += 28f
        }

        y += 22f
        canvas.drawText("Total Staff: ${store.employees.size}   |   Grand Total Approved Leave Days ($monthLabel): ${formatDays(grandTotal)} days", 32f, y, boldDark.apply { textSize = 10f })
        doc.finishPage(page)

        val fileName = "Org_Leave_Register_${MONTH_NAMES[month1To12 - 1]}_${year}.pdf"
        val outFile = prepareCacheFile(context, fileName)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()

        val summary = buildString {
            appendLine("*${store.org.name}*")
            appendLine("📋 *Organization Leave Register — $monthLabel*")
            appendLine("👥 Total Staff: ${store.employees.size} | Approved Leave Days: *${formatDays(grandTotal)}d*")
            appendLine()
            if (summaryLines.isNotEmpty()) summaryLines.forEach { appendLine(it) }
            else appendLine("✅ Zero approved leaves in this month.")
            appendLine()
            append("_Generated by ${store.org.signatoryName}_")
        }
        return GeneratedReport(outFile, fileName, summary)
    }

    fun generateSingleSlipPdf(
        context: Context,
        store: LeaveStoreState,
        rec: LeaveRecord
    ): GeneratedReport {
        val doc = PdfDocument()
        val pageW = 595
        val pageH = 842
        val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, 1).create())
        val canvas = page.canvas

        val headerBg = Paint().apply { color = Color.rgb(76, 29, 149) }
        val rowBg = Paint().apply { color = Color.rgb(248, 250, 252) }
        val borderPaint = Paint().apply { color = Color.rgb(203, 213, 225); style = Paint.Style.STROKE; strokeWidth = 1f }
        val whiteBold = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 14f; typeface = Typeface.DEFAULT_BOLD }
        val whiteSub = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(221, 214, 254); textSize = 9f }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(71, 85, 105); textSize = 9.5f; typeface = Typeface.DEFAULT_BOLD }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(15, 23, 42); textSize = 9.5f }

        canvas.drawRect(0f, 0f, pageW.toFloat(), 78f, headerBg)
        canvas.drawText(store.org.name.uppercase(), 32f, 28f, whiteBold)
        canvas.drawText("${store.org.category.label}  •  ${store.org.address}", 32f, 44f, whiteSub)
        canvas.drawText("EMPLOYEE LEAVE APPLICATION SLIP", 32f, 62f, whiteBold.apply { textSize = 11f })

        val rows = listOf(
            "Employee Name" to rec.employeeName,
            "Designation" to rec.designation,
            "Department" to rec.department,
            "Leave Type" to "${rec.displayTypeLabel()} (${rec.leaveType.shortCode})",
            "Dates" to (if (rec.fromDate == rec.toDate) rec.fromDate else "${rec.fromDate} to ${rec.toDate}"),
            "Total Leave Days" to "${formatDays(rec.days)} Day(s)",
            "Applied Date" to rec.appliedDate,
            "Reason / Remarks" to rec.reason.ifBlank { "Personal / Official" },
            "Reliever / Covering" to rec.relieverName.ifBlank { "None assigned" },
            "Approval Status" to rec.status.label,
            "Sanctioned By" to rec.approvedBy.ifBlank { store.org.signatoryName }
        )

        var y = 104f
        rows.forEachIndexed { idx, (k, v) ->
            if (idx % 2 == 0) canvas.drawRect(32f, y, (pageW - 32).toFloat(), y + 28f, rowBg)
            canvas.drawRect(32f, y, (pageW - 32).toFloat(), y + 28f, borderPaint)
            canvas.drawText(k, 42f, y + 18f, labelPaint)
            canvas.drawText(v.take(52), 185f, y + 18f, valuePaint)
            y += 28f
        }

        val sigY = y + 60f
        canvas.drawLine(32f, sigY, 180f, sigY, borderPaint)
        canvas.drawLine((pageW - 210).toFloat(), sigY, (pageW - 32).toFloat(), sigY, borderPaint)
        canvas.drawText("Applicant Signature", 32f, sigY + 14f, labelPaint)
        canvas.drawText("${store.org.signatoryName} (${store.org.signatoryTitle})", (pageW - 210).toFloat(), sigY + 14f, labelPaint)

        doc.finishPage(page)

        val safeName = rec.employeeName.replace(Regex("[^a-zA-Z0-9]+"), "_")
        val fileName = "Leave_Slip_${safeName}_${rec.fromDate}.pdf"
        val outFile = prepareCacheFile(context, fileName)
        FileOutputStream(outFile).use { doc.writeTo(it) }
        doc.close()

        val summary = buildString {
            appendLine("*${store.org.name} — Leave Slip*")
            appendLine("👤 *${rec.employeeName}* (${rec.designation})")
            appendLine("🏷 Type: *${rec.displayTypeLabel()}*")
            appendLine("📅 Dates: ${if (rec.fromDate == rec.toDate) rec.fromDate else "${rec.fromDate} → ${rec.toDate}"} (*${formatDays(rec.days)}d*)")
            appendLine("📝 Reason: ${rec.reason}")
            append("✅ Status: *${rec.status.label}* (${rec.approvedBy.ifBlank { store.org.signatoryName }})")
        }
        return GeneratedReport(outFile, fileName, summary)
    }

    fun sharePdfToWhatsApp(context: Context, pdfFile: File, summaryText: String) {
        try {
            val uri = FileProvider.getUriForFile(context, "com.drtahir.studentkit.fileprovider", pdfFile)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_TEXT, summaryText)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                setPackage("com.whatsapp")
            }
            try {
                context.startActivity(sendIntent)
            } catch (_: ActivityNotFoundException) {
                try {
                    sendIntent.setPackage("com.whatsapp.w4b")
                    context.startActivity(sendIntent)
                } catch (_: ActivityNotFoundException) {
                    sendIntent.setPackage(null)
                    context.startActivity(Intent.createChooser(sendIntent, "Share Leave Report PDF"))
                }
            }
        } catch (e: Exception) {
            Toast.makeText(context, "Share error: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    fun openWhatsAppDirectText(context: Context, phone: String, message: String) {
        val cleanPhone = phone.replace(Regex("[^\\d]"), "")
        val encoded = Uri.encode(message)
        val url = if (cleanPhone.isNotBlank()) "https://wa.me/$cleanPhone?text=$encoded" else "https://wa.me/?text=$encoded"
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Exception) {
            Toast.makeText(context, "WhatsApp is not installed on this device", Toast.LENGTH_SHORT).show()
        }
    }
}
