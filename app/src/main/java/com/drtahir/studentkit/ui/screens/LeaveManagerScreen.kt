package com.drtahir.studentkit.ui.screens

import android.app.DatePickerDialog
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.drtahir.studentkit.data.*
import com.drtahir.studentkit.viewmodel.StudentKitViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

private enum class LeaveTab(val title: String) {
    DAILY("Daily Log"),
    EMPLOYEE("Employee"),
    ORG_MONTH("Monthly"),
    STAFF_ORG("Staff & Org")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeaveManagerScreen(viewModel: StudentKitViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var store by remember { mutableStateOf(LeaveManagerRepository.load(context)) }
    var activeTab by remember { mutableStateOf(LeaveTab.DAILY) }

    fun updateStore(next: LeaveStoreState) {
        store = next
        LeaveManagerRepository.save(context, next)
    }

    val calNow = remember { Calendar.getInstance() }
    var selectedYear by remember { mutableStateOf(calNow.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableStateOf(calNow.get(Calendar.MONTH) + 1) }

    var selectedEmployeeId by remember {
        mutableStateOf(store.employees.firstOrNull()?.id ?: "")
    }
    LaunchedEffect(store.employees) {
        if (selectedEmployeeId.isBlank() || store.employees.none { it.id == selectedEmployeeId }) {
            selectedEmployeeId = store.employees.firstOrNull()?.id ?: ""
        }
    }

    // Daily filters
    var dailySearch by remember { mutableStateOf("") }
    var dailyTypeFilter by remember { mutableStateOf<LeaveTypeKey?>(null) }
    var dailyStatusFilter by remember { mutableStateOf<LeaveStatus?>(null) }
    var dailyDateFilter by remember { mutableStateOf("") }

    // Dialog states
    var showLeaveDialog by remember { mutableStateOf(false) }
    var editingLeave by remember { mutableStateOf<LeaveRecord?>(null) }
    var presetEmpForLeave by remember { mutableStateOf<String?>(null) }

    var showEmployeeDialog by remember { mutableStateOf(false) }
    var editingEmployee by remember { mutableStateOf<LeaveEmployee?>(null) }

    var pendingShareReport by remember { mutableStateOf<Pair<LeaveManagerRepository.GeneratedReport, String>?>(null) }

    fun shiftMonth(delta: Int) {
        var m = selectedMonth + delta
        var y = selectedYear
        if (m < 1) { m = 12; y -= 1 }
        if (m > 12) { m = 1; y += 1 }
        selectedMonth = m
        selectedYear = y
    }

    fun pickDate(currentIso: String, onPicked: (String) -> Unit) {
        val c = Calendar.getInstance()
        val parts = currentIso.split("-")
        if (parts.size == 3) {
            parts[0].toIntOrNull()?.let { c.set(Calendar.YEAR, it) }
            parts[1].toIntOrNull()?.let { c.set(Calendar.MONTH, it - 1) }
            parts[2].toIntOrNull()?.let { c.set(Calendar.DAY_OF_MONTH, it) }
        }
        DatePickerDialog(
            context,
            { _, y, m, d ->
                onPicked(String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d))
            },
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH),
            c.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun exportPdfToDownloads(report: LeaveManagerRepository.GeneratedReport) {
        scope.launch {
            PhoneStorageSaver.savePdfToPhoneMemory(context, report.pdfFile, report.displayFileName)
        }
    }

    val todayIso = remember { LeaveManagerRepository.todayIso() }
    val onLeaveTodayCount = remember(store.leaves, todayIso) {
        store.leaves.count {
            it.status != LeaveStatus.REJECTED &&
                it.status != LeaveStatus.CANCELLED &&
                it.fromDate <= todayIso &&
                it.toDate >= todayIso
        }
    }
    val pendingCount = remember(store.leaves) {
        store.leaves.count { it.status == LeaveStatus.PENDING }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Leave Manager Pro",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${store.org.name} • ${store.org.category.label}",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { viewModel.navigateBack() }) {
                        Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = Color.White)
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = {
                            editingLeave = null
                            presetEmpForLeave = selectedEmployeeId.ifBlank { null }
                            showLeaveDialog = true
                        },
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color(0xFFFBBF24),
                            contentColor = Color(0xFF1E1B4B)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Leave", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF4C1D95),
                    titleContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Live KPI Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(Color(0xFF4C1D95), Color(0xFF6D28D9), Color(0xFF4338CA))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LeaveStatChip("Staff", "${store.employees.size}", Color(0xFFDDD6FE), Modifier.weight(1f))
                    LeaveStatChip("Today Off", "$onLeaveTodayCount", Color(0xFF6EE7B7), Modifier.weight(1f))
                    LeaveStatChip("Pending", "$pendingCount", Color(0xFFFDE68A), Modifier.weight(1f))
                }
            }

            // Onboarding Banner when Empty
            if (store.employees.isEmpty()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF3C7)),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Setup Your Organization Staff",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF78350F)
                        )
                        Text(
                            "Works for Hospitals, Schools, Offices, Shops & Govt Depts.",
                            fontSize = 11.sp,
                            color = Color(0xFF92400E)
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val sample = LeaveManagerRepository.buildSampleStore()
                                    updateStore(sample)
                                    selectedEmployeeId = sample.employees.first().id
                                    Toast.makeText(context, "Loaded sample organization & leave records", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD97706)),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Load Sample Org", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    editingEmployee = null
                                    showEmployeeDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Add Staff", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF4C1D95))
                            }
                        }
                    }
                }
            }

            // Tab Bar
            TabRow(
                selectedTabIndex = activeTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = Color(0xFF6D28D9)
            ) {
                LeaveTab.values().forEach { tab ->
                    Tab(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        text = {
                            Text(
                                tab.title,
                                fontSize = 11.5.sp,
                                fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    )
                }
            }

            // Tab Content
            when (activeTab) {
                LeaveTab.DAILY -> {
                    val filteredLeaves = remember(store.leaves, dailySearch, dailyTypeFilter, dailyStatusFilter, dailyDateFilter) {
                        val q = dailySearch.trim().lowercase()
                        store.leaves.filter { rec ->
                            (dailyTypeFilter == null || rec.leaveType == dailyTypeFilter) &&
                                (dailyStatusFilter == null || rec.status == dailyStatusFilter) &&
                                (dailyDateFilter.isBlank() || (rec.fromDate <= dailyDateFilter && rec.toDate >= dailyDateFilter)) &&
                                (q.isBlank() ||
                                    rec.employeeName.lowercase().contains(q) ||
                                    rec.designation.lowercase().contains(q) ||
                                    rec.department.lowercase().contains(q) ||
                                    rec.reason.lowercase().contains(q) ||
                                    rec.displayTypeLabel().lowercase().contains(q))
                        }.sortedWith(compareByDescending<LeaveRecord> { it.fromDate }.thenByDescending { it.createdAt })
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = dailySearch,
                                    onValueChange = { dailySearch = it },
                                    placeholder = { Text("Search name, designation, dept, reason...", fontSize = 12.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                    trailingIcon = {
                                        if (dailySearch.isNotEmpty()) {
                                            IconButton(onClick = { dailySearch = "" }) {
                                                Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(
                                        selected = dailyDateFilter.isNotBlank(),
                                        onClick = {
                                            if (dailyDateFilter.isNotBlank()) dailyDateFilter = ""
                                            else pickDate(todayIso) { dailyDateFilter = it }
                                        },
                                        label = {
                                            Text(
                                                if (dailyDateFilter.isBlank()) "Filter Date" else "Date: $dailyDateFilter ×",
                                                fontSize = 11.sp
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.DateRange, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                    FilterChip(
                                        selected = dailyStatusFilter == LeaveStatus.PENDING,
                                        onClick = {
                                            dailyStatusFilter = if (dailyStatusFilter == LeaveStatus.PENDING) null else LeaveStatus.PENDING
                                        },
                                        label = { Text("Pending ($pendingCount)", fontSize = 11.sp) }
                                    )
                                    LeaveTypeKey.values().forEach { lt ->
                                        FilterChip(
                                            selected = dailyTypeFilter == lt,
                                            onClick = { dailyTypeFilter = if (dailyTypeFilter == lt) null else lt },
                                            label = { Text(lt.shortCode, fontSize = 11.sp) }
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredLeaves.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Default.EventNote, contentDescription = null, tint = Color(0xFF7C3AED), modifier = Modifier.size(40.dp))
                                        Spacer(Modifier.height(8.dp))
                                        Text("No leave applications recorded", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                        Text("Tap '+ Leave' in the top bar to record a leave entry.", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        } else {
                            items(filteredLeaves, key = { it.id }) { rec ->
                                val empPhone = store.employees.find { it.id == rec.employeeId }?.phone ?: ""
                                LeaveEntryCard(
                                    rec = rec,
                                    onInspectEmployee = {
                                        selectedEmployeeId = rec.employeeId
                                        val parts = rec.fromDate.split("-")
                                        if (parts.size == 3) {
                                            parts[0].toIntOrNull()?.let { selectedYear = it }
                                            parts[1].toIntOrNull()?.let { selectedMonth = it }
                                        }
                                        activeTab = LeaveTab.EMPLOYEE
                                    },
                                    onApprove = {
                                        updateStore(store.copy(leaves = store.leaves.map { if (it.id == rec.id) it.copy(status = LeaveStatus.APPROVED) else it }))
                                    },
                                    onReject = {
                                        updateStore(store.copy(leaves = store.leaves.map { if (it.id == rec.id) it.copy(status = LeaveStatus.REJECTED) else it }))
                                    },
                                    onEdit = {
                                        editingLeave = rec
                                        presetEmpForLeave = null
                                        showLeaveDialog = true
                                    },
                                    onDelete = {
                                        updateStore(store.copy(leaves = store.leaves.filterNot { it.id == rec.id }))
                                    },
                                    onDownloadPdf = {
                                        scope.launch {
                                            val rep = withContext(Dispatchers.IO) {
                                                LeaveManagerRepository.generateSingleSlipPdf(context, store, rec)
                                            }
                                            exportPdfToDownloads(rep)
                                        }
                                    },
                                    onShareWhatsApp = {
                                        scope.launch {
                                            val rep = withContext(Dispatchers.IO) {
                                                LeaveManagerRepository.generateSingleSlipPdf(context, store, rec)
                                            }
                                            pendingShareReport = rep to empPhone
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                LeaveTab.EMPLOYEE -> {
                    val emp = store.employees.find { it.id == selectedEmployeeId }
                    val monthRecords = remember(store.leaves, emp, selectedYear, selectedMonth) {
                        if (emp == null) emptyList()
                        else store.leaves
                            .mapNotNull { rec ->
                                if (rec.employeeId != emp.id) null
                                else {
                                    val md = LeaveManagerRepository.getDaysInMonthForLeave(rec, selectedYear, selectedMonth)
                                    if (md > 0.0) rec to md else null
                                }
                            }
                            .sortedBy { it.first.fromDate }
                    }

                    val byType = remember(monthRecords) {
                        val map = mutableMapOf<LeaveTypeKey, Double>().withDefault { 0.0 }
                        monthRecords.forEach { (rec, md) ->
                            if (rec.status == LeaveStatus.APPROVED) {
                                map[rec.leaveType] = map.getValue(rec.leaveType) + md
                            }
                        }
                        map
                    }
                    val totalApprovedMonth = byType.values.sum()

                    val (ytdCl, ytdSl, ytdEl) = remember(store.leaves, emp, selectedYear) {
                        var cl = 0.0; var sl = 0.0; var el = 0.0
                        if (emp != null) {
                            store.leaves.filter { it.employeeId == emp.id && it.status == LeaveStatus.APPROVED }.forEach { l ->
                                for (m in 1..12) {
                                    val d = LeaveManagerRepository.getDaysInMonthForLeave(l, selectedYear, m)
                                    if (d > 0.0) {
                                        when (l.leaveType) {
                                            LeaveTypeKey.CASUAL -> cl += d
                                            LeaveTypeKey.SICK -> sl += d
                                            LeaveTypeKey.EARNED -> el += d
                                            else -> {}
                                        }
                                    }
                                }
                            }
                        }
                        Triple(cl, sl, el)
                    }

                    var empDropdownExpanded by remember { mutableStateOf(false) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(shape = RoundedCornerShape(14.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ExposedDropdownMenuBox(
                                        expanded = empDropdownExpanded,
                                        onExpandedChange = { empDropdownExpanded = it }
                                    ) {
                                        OutlinedTextField(
                                            value = emp?.let { "${it.name} — ${it.designation}" } ?: "No employees yet",
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Select Employee", fontSize = 11.sp) },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = empDropdownExpanded) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .menuAnchor()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = empDropdownExpanded,
                                            onDismissRequest = { empDropdownExpanded = false }
                                        ) {
                                            store.employees.forEach { e ->
                                                DropdownMenuItem(
                                                    text = { Text("${e.name} (${e.designation} • ${e.department})", fontSize = 12.sp) },
                                                    onClick = {
                                                        selectedEmployeeId = e.id
                                                        empDropdownExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    MonthSelectorRow(
                                        monthIndex1To12 = selectedMonth,
                                        year = selectedYear,
                                        onPrev = { shiftMonth(-1) },
                                        onNext = { shiftMonth(1) }
                                    )
                                }
                            }
                        }

                        if (emp != null) {
                            item {
                                Card(shape = RoundedCornerShape(14.dp)) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(emp.name, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                                                Text("${emp.designation} • ${emp.department} (${emp.empCode})", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text("${LeaveManagerRepository.formatDays(totalApprovedMonth)}d", fontWeight = FontWeight.Black, fontSize = 20.sp, color = Color(0xFF6D28D9))
                                                Text("${LeaveManagerRepository.MONTH_NAMES[selectedMonth - 1]} Total", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            QuotaMiniBox(
                                                "Casual",
                                                "${LeaveManagerRepository.formatDays(byType.getValue(LeaveTypeKey.CASUAL))}d",
                                                "YTD ${LeaveManagerRepository.formatDays(ytdCl)}/${emp.casualQuota}",
                                                Color(0xFF4F46E5),
                                                Modifier.weight(1f)
                                            )
                                            QuotaMiniBox(
                                                "Sick",
                                                "${LeaveManagerRepository.formatDays(byType.getValue(LeaveTypeKey.SICK))}d",
                                                "YTD ${LeaveManagerRepository.formatDays(ytdSl)}/${emp.sickQuota}",
                                                Color(0xFFE11D48),
                                                Modifier.weight(1f)
                                            )
                                            QuotaMiniBox(
                                                "Earned",
                                                "${LeaveManagerRepository.formatDays(byType.getValue(LeaveTypeKey.EARNED))}d",
                                                "YTD ${LeaveManagerRepository.formatDays(ytdEl)}/${emp.earnedQuota}",
                                                Color(0xFF059669),
                                                Modifier.weight(1f)
                                            )
                                        }

                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val rep = withContext(Dispatchers.IO) {
                                                            LeaveManagerRepository.generateEmployeeMonthlyPdf(context, store, emp, selectedYear, selectedMonth)
                                                        }
                                                        exportPdfToDownloads(rep)
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Download PDF", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            Button(
                                                onClick = {
                                                    scope.launch {
                                                        val rep = withContext(Dispatchers.IO) {
                                                            LeaveManagerRepository.generateEmployeeMonthlyPdf(context, store, emp, selectedYear, selectedMonth)
                                                        }
                                                        pendingShareReport = rep to emp.phone
                                                    }
                                                },
                                                modifier = Modifier.weight(1f),
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("WhatsApp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            if (monthRecords.isEmpty()) {
                                item {
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = "No leaves recorded for ${emp.name} in ${LeaveManagerRepository.MONTH_NAMES[selectedMonth - 1]} $selectedYear.",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(18.dp)
                                        )
                                    }
                                }
                            } else {
                                items(monthRecords, key = { it.first.id }) { (rec, md) ->
                                    Card(shape = RoundedCornerShape(12.dp)) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "${rec.leaveType.shortCode} • ${rec.displayTypeLabel()} [${rec.status.label}]",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(rec.leaveType.colorHex)
                                                )
                                                Text(
                                                    if (rec.fromDate == rec.toDate) rec.fromDate else "${rec.fromDate} → ${rec.toDate}",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                Text(rec.reason, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            Text(
                                                "${LeaveManagerRepository.formatDays(md)}d",
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Black,
                                                color = Color(0xFF6D28D9)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                LeaveTab.ORG_MONTH -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Card(shape = RoundedCornerShape(14.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    MonthSelectorRow(
                                        monthIndex1To12 = selectedMonth,
                                        year = selectedYear,
                                        onPrev = { shiftMonth(-1) },
                                        onNext = { shiftMonth(1) }
                                    )
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val rep = withContext(Dispatchers.IO) {
                                                        LeaveManagerRepository.generateOrgMonthlyPdf(context, store, selectedYear, selectedMonth)
                                                    }
                                                    exportPdfToDownloads(rep)
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Org PDF", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    val rep = withContext(Dispatchers.IO) {
                                                        LeaveManagerRepository.generateOrgMonthlyPdf(context, store, selectedYear, selectedMonth)
                                                    }
                                                    pendingShareReport = rep to ""
                                                }
                                            },
                                            modifier = Modifier.weight(1f),
                                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("WhatsApp", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        items(store.employees, key = { it.id }) { emp ->
                            var cl = 0.0; var sl = 0.0; var el = 0.0; var other = 0.0; var total = 0.0
                            store.leaves.filter { it.employeeId == emp.id && it.status == LeaveStatus.APPROVED }.forEach { l ->
                                val d = LeaveManagerRepository.getDaysInMonthForLeave(l, selectedYear, selectedMonth)
                                if (d > 0.0) {
                                    total += d
                                    when (l.leaveType) {
                                        LeaveTypeKey.CASUAL -> cl += d
                                        LeaveTypeKey.SICK -> sl += d
                                        LeaveTypeKey.EARNED -> el += d
                                        else -> other += d
                                    }
                                }
                            }
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedEmployeeId = emp.id
                                        activeTab = LeaveTab.EMPLOYEE
                                    },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(emp.name, fontWeight = FontWeight.Bold, fontSize = 13.5.sp)
                                        Text("${emp.designation} • ${emp.department}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            "CL: ${LeaveManagerRepository.formatDays(cl)}  •  SL: ${LeaveManagerRepository.formatDays(sl)}  •  EL: ${LeaveManagerRepository.formatDays(el)}  •  Other: ${LeaveManagerRepository.formatDays(other)}",
                                            fontSize = 10.5.sp,
                                            color = Color(0xFF6D28D9),
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        "${LeaveManagerRepository.formatDays(total)}d",
                                        fontSize = 16.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color(0xFF6D28D9)
                                    )
                                }
                            }
                        }
                    }
                }

                LeaveTab.STAFF_ORG -> {
                    var orgTypeMenu by remember { mutableStateOf(false) }
                    var weekendMenu by remember { mutableStateOf(false) }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Card(shape = RoundedCornerShape(14.dp)) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Organization Settings", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                        TextButton(onClick = {
                                            val sample = LeaveManagerRepository.buildSampleStore()
                                            updateStore(sample)
                                            selectedEmployeeId = sample.employees.first().id
                                            Toast.makeText(context, "Loaded sample data", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Text("Load Sample", fontSize = 11.5.sp)
                                        }
                                    }

                                    OutlinedTextField(
                                        value = store.org.name,
                                        onValueChange = { updateStore(store.copy(org = store.org.copy(name = it))) },
                                        label = { Text("Organization Name", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    ExposedDropdownMenuBox(
                                        expanded = orgTypeMenu,
                                        onExpandedChange = { orgTypeMenu = it }
                                    ) {
                                        OutlinedTextField(
                                            value = store.org.category.label,
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Organization Type", fontSize = 11.sp) },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = orgTypeMenu) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .menuAnchor()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = orgTypeMenu,
                                            onDismissRequest = { orgTypeMenu = false }
                                        ) {
                                            LeaveOrgCategory.values().forEach { cat ->
                                                DropdownMenuItem(
                                                    text = { Text(cat.label) },
                                                    onClick = {
                                                        updateStore(store.copy(org = store.org.copy(category = cat)))
                                                        orgTypeMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = store.org.address,
                                        onValueChange = { updateStore(store.copy(org = store.org.copy(address = it))) },
                                        label = { Text("Address / Branch", fontSize = 11.sp) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = store.org.signatoryName,
                                            onValueChange = { updateStore(store.copy(org = store.org.copy(signatoryName = it))) },
                                            label = { Text("Signatory Name", fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = store.org.signatoryTitle,
                                            onValueChange = { updateStore(store.copy(org = store.org.copy(signatoryTitle = it))) },
                                            label = { Text("Title / Rank", fontSize = 11.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    ExposedDropdownMenuBox(
                                        expanded = weekendMenu,
                                        onExpandedChange = { weekendMenu = it }
                                    ) {
                                        OutlinedTextField(
                                            value = store.org.weekendRule.label,
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text("Weekend / Off-Day Rule", fontSize = 11.sp) },
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = weekendMenu) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .menuAnchor()
                                        )
                                        ExposedDropdownMenu(
                                            expanded = weekendMenu,
                                            onDismissRequest = { weekendMenu = false }
                                        ) {
                                            LeaveWeekendRule.values().forEach { wr ->
                                                DropdownMenuItem(
                                                    text = { Text(wr.label) },
                                                    onClick = {
                                                        updateStore(store.copy(org = store.org.copy(weekendRule = wr)))
                                                        weekendMenu = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Employee Directory (${store.employees.size})", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                                Button(
                                    onClick = {
                                        editingEmployee = null
                                        showEmployeeDialog = true
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9)),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Add Staff", fontSize = 12.sp)
                                }
                            }
                        }

                        items(store.employees, key = { it.id }) { emp ->
                            Card(shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${emp.empCode} • ${emp.name}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        Text("${emp.designation} • ${emp.department}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("Quotas/yr: CL ${emp.casualQuota} • SL ${emp.sickQuota} • EL ${emp.earnedQuota}", fontSize = 10.sp, color = Color(0xFF6D28D9))
                                    }
                                    Row {
                                        IconButton(onClick = {
                                            editingEmployee = emp
                                            showEmployeeDialog = true
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                                        }
                                        IconButton(onClick = {
                                            updateStore(
                                                store.copy(
                                                    employees = store.employees.filterNot { it.id == emp.id },
                                                    leaves = store.leaves.filterNot { it.employeeId == emp.id }
                                                )
                                            )
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFE11D48), modifier = Modifier.size(18.dp))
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

    // -------------------------------------------------------------------------
    // DIALOG: RECORD / EDIT LEAVE APPLICATION
    // -------------------------------------------------------------------------
    if (showLeaveDialog) {
        LeaveEntryDialog(
            store = store,
            editingRecord = editingLeave,
            presetEmployeeId = presetEmpForLeave,
            onDismiss = { showLeaveDialog = false },
            onPickDate = { cur, cb -> pickDate(cur, cb) },
            onSave = { newEmpOrNull, savedRecord ->
                val updatedEmps = if (newEmpOrNull != null) store.employees + newEmpOrNull else store.employees
                val updatedLeaves = if (editingLeave != null) {
                    store.leaves.map { if (it.id == savedRecord.id) savedRecord else it }
                } else {
                    listOf(savedRecord) + store.leaves
                }
                updateStore(store.copy(employees = updatedEmps, leaves = updatedLeaves))
                selectedEmployeeId = savedRecord.employeeId
                showLeaveDialog = false
                Toast.makeText(context, "Saved leave record for ${savedRecord.employeeName}", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // -------------------------------------------------------------------------
    // DIALOG: ADD / EDIT EMPLOYEE
    // -------------------------------------------------------------------------
    if (showEmployeeDialog) {
        EmployeeEditDialog(
            store = store,
            editingEmployee = editingEmployee,
            onDismiss = { showEmployeeDialog = false },
            onSave = { savedEmp ->
                val updatedEmps = if (editingEmployee != null) {
                    store.employees.map { if (it.id == savedEmp.id) savedEmp else it }
                } else {
                    store.employees + savedEmp
                }
                val updatedLeaves = if (editingEmployee != null) {
                    store.leaves.map {
                        if (it.employeeId == savedEmp.id) {
                            it.copy(
                                employeeName = savedEmp.name,
                                designation = savedEmp.designation,
                                department = savedEmp.department
                            )
                        } else it
                    }
                } else store.leaves
                updateStore(store.copy(employees = updatedEmps, leaves = updatedLeaves))
                selectedEmployeeId = savedEmp.id
                showEmployeeDialog = false
            }
        )
    }

    // -------------------------------------------------------------------------
    // DIALOG: WHATSAPP SHARE SHEET (PDF ATTACHMENT + SUMMARY OR DIRECT CHAT)
    // -------------------------------------------------------------------------
    pendingShareReport?.let { (report, defaultPhone) ->
        var phoneInput by remember(report) { mutableStateOf(defaultPhone) }
        AlertDialog(
            onDismissRequest = { pendingShareReport = null },
            title = { Text("Share Leave Report on WhatsApp", fontWeight = FontWeight.Bold, fontSize = 15.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Attach the generated PDF document and send via WhatsApp to anyone, or save a copy to Downloads.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            LeaveManagerRepository.sharePdfToWhatsApp(context, report.pdfFile, report.whatsappSummary)
                            pendingShareReport = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Send PDF + Summary on WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text("Optional Direct WhatsApp Number", fontSize = 11.sp) },
                        placeholder = { Text("e.g. 923001234567", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedButton(
                        onClick = {
                            LeaveManagerRepository.openWhatsAppDirectText(context, phoneInput, report.whatsappSummary)
                            pendingShareReport = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Send Formatted Text to Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    exportPdfToDownloads(report)
                    pendingShareReport = null
                }) {
                    Text("Save to Downloads Only")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingShareReport = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun LeaveStatChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.13f)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label.uppercase(), fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.8f))
            Text(value, fontSize = 16.sp, fontWeight = FontWeight.Black, color = accent)
        }
    }
}

@Composable
private fun QuotaMiniBox(title: String, monthVal: String, ytdSub: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.10f)
    ) {
        Column(modifier = Modifier.padding(8.dp)) {
            Text(title.uppercase(), fontSize = 9.5.sp, fontWeight = FontWeight.Bold, color = color)
            Text(monthVal, fontSize = 14.sp, fontWeight = FontWeight.Black)
            Text(ytdSub, fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun MonthSelectorRow(
    monthIndex1To12: Int,
    year: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF6D28D9).copy(alpha = 0.1f),
        border = BorderStroke(1.dp, Color(0xFF6D28D9).copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onPrev) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Month", tint = Color(0xFF6D28D9))
            }
            Text(
                text = "${LeaveManagerRepository.MONTH_NAMES[monthIndex1To12 - 1]} $year",
                fontSize = 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color(0xFF4C1D95)
            )
            IconButton(onClick = onNext) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next Month", tint = Color(0xFF6D28D9))
            }
        }
    }
}

@Composable
private fun LeaveEntryCard(
    rec: LeaveRecord,
    onInspectEmployee: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDownloadPdf: () -> Unit,
    onShareWhatsApp: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Surface(
                            color = Color(rec.leaveType.colorHex).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "${rec.leaveType.shortCode} • ${rec.displayTypeLabel()}",
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(rec.leaveType.colorHex),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(
                            color = Color(rec.status.colorHex).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = rec.status.label.uppercase(),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(rec.status.colorHex),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(4.dp))
                    Column(modifier = Modifier.clickable(onClick = onInspectEmployee)) {
                        Text(rec.employeeName, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp)
                        Text(
                            "${rec.designation} • ${rec.department}",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "${LeaveManagerRepository.formatDays(rec.days)}d",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black,
                        color = Color(0xFF6D28D9)
                    )
                    Text(
                        if (rec.fromDate == rec.toDate) rec.fromDate else "${rec.fromDate} → ${rec.toDate}",
                        fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(8.dp)) {
                    Text("Reason: ${rec.reason}", fontSize = 11.5.sp)
                    if (rec.relieverName.isNotBlank()) {
                        Text(
                            "Reliever: ${rec.relieverName} • By: ${rec.approvedBy}",
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rec.status != LeaveStatus.APPROVED) {
                        FilledTonalButton(
                            onClick = onApprove,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Approve", fontSize = 10.5.sp)
                        }
                    }
                    if (rec.status == LeaveStatus.PENDING) {
                        OutlinedButton(
                            onClick = onReject,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("Reject", fontSize = 10.5.sp, color = Color(0xFFE11D48))
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(
                        onClick = onDownloadPdf,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("PDF", fontSize = 10.5.sp)
                    }
                    Button(
                        onClick = onShareWhatsApp,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF059669)),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(13.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("WhatsApp", fontSize = 10.5.sp)
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFE11D48), modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeaveEntryDialog(
    store: LeaveStoreState,
    editingRecord: LeaveRecord?,
    presetEmployeeId: String?,
    onDismiss: () -> Unit,
    onPickDate: (String, (String) -> Unit) -> Unit,
    onSave: (LeaveEmployee?, LeaveRecord) -> Unit
) {
    val context = LocalContext.current
    var empId by remember {
        mutableStateOf(editingRecord?.employeeId ?: presetEmployeeId ?: store.employees.firstOrNull()?.id ?: "")
    }
    var quickName by remember { mutableStateOf("") }
    var quickDesig by remember { mutableStateOf("") }
    var quickDept by remember { mutableStateOf("") }

    var leaveType by remember { mutableStateOf(editingRecord?.leaveType ?: LeaveTypeKey.CASUAL) }
    var customTypeLabel by remember { mutableStateOf(editingRecord?.customTypeLabel ?: "") }
    var status by remember { mutableStateOf(editingRecord?.status ?: LeaveStatus.APPROVED) }
    var fromDate by remember { mutableStateOf(editingRecord?.fromDate ?: LeaveManagerRepository.todayIso()) }
    var toDate by remember { mutableStateOf(editingRecord?.toDate ?: LeaveManagerRepository.todayIso()) }
    var excludeWeekends by remember { mutableStateOf(editingRecord?.excludeWeekends ?: (store.org.weekendRule != LeaveWeekendRule.NONE)) }
    var manualDays by remember { mutableStateOf(editingRecord?.days?.let { LeaveManagerRepository.formatDays(it) } ?: "") }
    var reason by remember { mutableStateOf(editingRecord?.reason ?: "") }
    var reliever by remember { mutableStateOf(editingRecord?.relieverName ?: "") }
    var approver by remember { mutableStateOf(editingRecord?.approvedBy ?: store.org.signatoryName) }

    var empMenu by remember { mutableStateOf(false) }
    var typeMenu by remember { mutableStateOf(false) }
    var statusMenu by remember { mutableStateOf(false) }

    val autoDays = remember(fromDate, toDate, leaveType, excludeWeekends, store.org.weekendRule) {
        LeaveManagerRepository.computeLeaveDays(fromDate, toDate, leaveType, excludeWeekends, store.org.weekendRule)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (editingRecord != null) "Edit Leave Application" else "Record Daily Leave Application",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )

                // Employee Picker
                val selectedEmp = store.employees.find { it.id == empId }
                ExposedDropdownMenuBox(expanded = empMenu, onExpandedChange = { empMenu = it }) {
                    OutlinedTextField(
                        value = selectedEmp?.let { "${it.name} — ${it.designation}" } ?: "+ Quick Add New Employee",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Employee (Name & Designation)", fontSize = 11.sp) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = empMenu) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor()
                    )
                    ExposedDropdownMenu(expanded = empMenu, onDismissRequest = { empMenu = false }) {
                        DropdownMenuItem(
                            text = { Text("+ Quick Add New Employee", fontWeight = FontWeight.Bold, color = Color(0xFF6D28D9)) },
                            onClick = { empId = ""; empMenu = false }
                        )
                        store.employees.forEach { e ->
                            DropdownMenuItem(
                                text = { Text("${e.name} — ${e.designation} (${e.department})", fontSize = 12.sp) },
                                onClick = { empId = e.id; empMenu = false }
                            )
                        }
                    }
                }

                if (empId.isBlank()) {
                    OutlinedTextField(
                        value = quickName,
                        onValueChange = { quickName = it },
                        label = { Text("Employee Full Name *", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = quickDesig,
                            onValueChange = { quickDesig = it },
                            label = { Text("Designation *", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = quickDept,
                            onValueChange = { quickDept = it },
                            label = { Text("Department", fontSize = 11.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Type & Status
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = typeMenu,
                        onExpandedChange = { typeMenu = it },
                        modifier = Modifier.weight(1.2f)
                    ) {
                        OutlinedTextField(
                            value = "${leaveType.shortCode} — ${leaveType.label}",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Leave Type", fontSize = 10.sp) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = typeMenu) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = typeMenu, onDismissRequest = { typeMenu = false }) {
                            LeaveTypeKey.values().forEach { lt ->
                                DropdownMenuItem(
                                    text = { Text("${lt.shortCode} — ${lt.label}", fontSize = 12.sp) },
                                    onClick = {
                                        leaveType = lt
                                        manualDays = ""
                                        typeMenu = false
                                    }
                                )
                            }
                        }
                    }

                    ExposedDropdownMenuBox(
                        expanded = statusMenu,
                        onExpandedChange = { statusMenu = it },
                        modifier = Modifier.weight(0.9f)
                    ) {
                        OutlinedTextField(
                            value = status.label,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Status", fontSize = 10.sp) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusMenu) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        ExposedDropdownMenu(expanded = statusMenu, onDismissRequest = { statusMenu = false }) {
                            LeaveStatus.values().forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st.label, fontSize = 12.sp) },
                                    onClick = { status = st; statusMenu = false }
                                )
                            }
                        }
                    }
                }

                if (leaveType == LeaveTypeKey.CUSTOM) {
                    OutlinedTextField(
                        value = customTypeLabel,
                        onValueChange = { customTypeLabel = it },
                        label = { Text("Custom Leave Name (e.g. Study / Hajj Leave)", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // From / To Dates
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onPickDate(fromDate) { d ->
                                fromDate = d
                                if (toDate < d || leaveType == LeaveTypeKey.HALF_DAY || leaveType == LeaveTypeKey.SHORT) toDate = d
                                manualDays = ""
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("From: $fromDate", fontSize = 11.5.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onPickDate(toDate) { d ->
                                toDate = d
                                manualDays = ""
                            }
                        },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("To: $toDate", fontSize = 11.5.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = excludeWeekends,
                            onCheckedChange = {
                                excludeWeekends = it
                                manualDays = ""
                            }
                        )
                        Text("Exclude off days", fontSize = 11.5.sp)
                    }
                    OutlinedTextField(
                        value = manualDays.ifBlank { LeaveManagerRepository.formatDays(autoDays) },
                        onValueChange = { manualDays = it },
                        label = { Text("Days", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.width(82.dp)
                    )
                }

                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Reason / Remarks", fontSize = 11.sp) },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reliever,
                        onValueChange = { reliever = it },
                        label = { Text("Reliever Staff", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = approver,
                        onValueChange = { approver = it },
                        label = { Text("Approved By", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            var newEmp: LeaveEmployee? = null
                            val resolvedEmp = selectedEmp ?: run {
                                if (quickName.isBlank() || quickDesig.isBlank()) {
                                    Toast.makeText(context, "Enter Name & Designation", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                LeaveEmployee(
                                    id = "emp_${System.currentTimeMillis()}",
                                    empCode = "EMP-${101 + store.employees.size}",
                                    name = quickName.trim(),
                                    designation = quickDesig.trim(),
                                    department = quickDept.trim().ifBlank { "General" },
                                    casualQuota = store.org.defaultCasualQuota,
                                    sickQuota = store.org.defaultSickQuota,
                                    earnedQuota = store.org.defaultEarnedQuota
                                ).also { newEmp = it }
                            }
                            if (toDate < fromDate) {
                                Toast.makeText(context, "To Date cannot be before From Date", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val finalDays = manualDays.toDoubleOrNull()?.coerceAtLeast(0.25) ?: autoDays
                            val rec = LeaveRecord(
                                id = editingRecord?.id ?: "lv_${System.currentTimeMillis()}",
                                employeeId = resolvedEmp.id,
                                employeeName = resolvedEmp.name,
                                designation = resolvedEmp.designation,
                                department = resolvedEmp.department,
                                leaveType = leaveType,
                                customTypeLabel = if (leaveType == LeaveTypeKey.CUSTOM) customTypeLabel.trim().ifBlank { "Special Leave" } else "",
                                fromDate = fromDate,
                                toDate = toDate,
                                appliedDate = editingRecord?.appliedDate ?: LeaveManagerRepository.todayIso(),
                                days = finalDays,
                                excludeWeekends = excludeWeekends,
                                reason = reason.trim().ifBlank { "Personal / Official" },
                                relieverName = reliever.trim(),
                                status = status,
                                approvedBy = approver.trim().ifBlank { store.org.signatoryName }
                            )
                            onSave(newEmp, rec)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9))
                    ) {
                        Text(if (editingRecord != null) "Update" else "Save Leave")
                    }
                }
            }
        }
    }
}

@Composable
private fun EmployeeEditDialog(
    store: LeaveStoreState,
    editingEmployee: LeaveEmployee?,
    onDismiss: () -> Unit,
    onSave: (LeaveEmployee) -> Unit
) {
    val context = LocalContext.current
    var empCode by remember { mutableStateOf(editingEmployee?.empCode ?: "EMP-${101 + store.employees.size}") }
    var name by remember { mutableStateOf(editingEmployee?.name ?: "") }
    var designation by remember { mutableStateOf(editingEmployee?.designation ?: "") }
    var department by remember { mutableStateOf(editingEmployee?.department ?: "") }
    var phone by remember { mutableStateOf(editingEmployee?.phone ?: "") }
    var clQuota by remember { mutableStateOf((editingEmployee?.casualQuota ?: store.org.defaultCasualQuota).toString()) }
    var slQuota by remember { mutableStateOf((editingEmployee?.sickQuota ?: store.org.defaultSickQuota).toString()) }
    var elQuota by remember { mutableStateOf((editingEmployee?.earnedQuota ?: store.org.defaultEarnedQuota).toString()) }

    Dialog(onDismissRequest = onDismiss) {
        Card(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    if (editingEmployee != null) "Edit Employee Profile" else "Add Organization Employee",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = empCode,
                        onValueChange = { empCode = it },
                        label = { Text("Emp Code", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f)
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("WhatsApp No.", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Full Name *", fontSize = 11.sp) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = designation,
                        onValueChange = { designation = it },
                        label = { Text("Designation *", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("Department", fontSize = 11.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = clQuota,
                        onValueChange = { clQuota = it },
                        label = { Text("CL/yr", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = slQuota,
                        onValueChange = { slQuota = it },
                        label = { Text("SL/yr", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = elQuota,
                        onValueChange = { elQuota = it },
                        label = { Text("EL/yr", fontSize = 10.sp) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (name.isBlank() || designation.isBlank()) {
                                Toast.makeText(context, "Name & Designation are required", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            onSave(
                                LeaveEmployee(
                                    id = editingEmployee?.id ?: "emp_${System.currentTimeMillis()}",
                                    empCode = empCode.trim().ifBlank { "EMP-${101 + store.employees.size}" },
                                    name = name.trim(),
                                    designation = designation.trim(),
                                    department = department.trim().ifBlank { "General" },
                                    phone = phone.trim(),
                                    casualQuota = clQuota.toIntOrNull() ?: store.org.defaultCasualQuota,
                                    sickQuota = slQuota.toIntOrNull() ?: store.org.defaultSickQuota,
                                    earnedQuota = elQuota.toIntOrNull() ?: store.org.defaultEarnedQuota
                                )
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6D28D9))
                    ) {
                        Text("Save Employee")
                    }
                }
            }
        }
    }
}
