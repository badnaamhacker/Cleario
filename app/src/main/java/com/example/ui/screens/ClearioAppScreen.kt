@file:OptIn(ExperimentalLayoutApi::class)
package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.Date
import java.util.Calendar
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.*
import com.example.ui.ClearioViewModel
import com.example.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ClearioAppScreen(viewModel: ClearioViewModel) {
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current

    // State Variables
    val allRooms by viewModel.allRooms.collectAsStateWithLifecycle()
    val activeRoom by viewModel.activeRoom.collectAsStateWithLifecycle()
    val rawExpenses by viewModel.activeRoomExpensesRaw.collectAsStateWithLifecycle()
    val activeExpenses by viewModel.activeRoomExpenses.collectAsStateWithLifecycle()
    val activeMembers by viewModel.activeRoomMembers.collectAsStateWithLifecycle()
    val categories by viewModel.activeRoomCategories.collectAsStateWithLifecycle()
    val activityLogs by viewModel.activeRoomActivityLogs.collectAsStateWithLifecycle()
    val filteredExpenses by viewModel.filteredExpenses.collectAsStateWithLifecycle()
    val pendingSettlement by viewModel.pendingSettlement.collectAsStateWithLifecycle()
    val settlementState by viewModel.settlementEngineState.collectAsStateWithLifecycle()
    val isSolo by viewModel.isSoloMode.collectAsStateWithLifecycle()
    val analytics by viewModel.analyticsResultState.collectAsStateWithLifecycle()

    var activeTab by remember { mutableStateOf("dashboard") } // "dashboard", "members", "settlements", "settings"
    var dashSubTab by remember { mutableStateOf("expenses") } // "expenses", "analytics", "activity_logs"

    // Dialog Toggles
    var showRoomSelector by remember { mutableStateOf(false) }
    var showAddRoomDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<Expense?>(null) }
    var showFiltersDialog by remember { mutableStateOf(false) }
    var showTrashDialog by remember { mutableStateOf(false) }
    var selectedExpenseForHistory by remember { mutableStateOf<Expense?>(null) }
    var hasExpensesWarningMember by remember { mutableStateOf<Member?>(null) }
    var dupeCheckCallback by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Toast and Banner Helper State
    var showBanner by remember { mutableStateOf(false) }
    var bannerCountdown by remember { mutableIntStateOf(5) }

    // Settle-up undo countdown timer
    LaunchedEffect(pendingSettlement) {
        if (pendingSettlement != null) {
            showBanner = true
            bannerCountdown = 5
            while (bannerCountdown > 0 && pendingSettlement != null) {
                delay(1000L)
                bannerCountdown--
            }
            if (pendingSettlement != null) {
                viewModel.commitPendingSettlementNow()
                showBanner = false
            }
        } else {
            showBanner = false
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = SophisticatedBg,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x0EFFFFFF))
                            .clickable { showRoomSelector = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = activeRoom?.name ?: "No Select Room",
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = SophisticatedAccent,
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            modifier = Modifier.widthIn(max = 140.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            Icons.Default.KeyboardArrowDown,
                            contentDescription = "Switch Room",
                            tint = SophisticatedAccent.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                },
                actions = {
                    if (activeTab == "dashboard" && dashSubTab == "expenses") {
                        IconButton(onClick = { showFiltersDialog = true }) {
                            Icon(Icons.Default.Search, contentDescription = "Search & Filter", tint = SophisticatedText)
                        }
                        IconButton(onClick = { showTrashDialog = true }) {
                            val trashCount = rawExpenses.count { it.isDeleted }
                            BadgedBox(
                                badge = {
                                    if (trashCount > 0) {
                                        Badge(containerColor = ErrorRose) {
                                            Text(trashCount.toString(), color = Color.White)
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Trash Bin", tint = SophisticatedText.copy(alpha = 0.7f))
                            }
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = SophisticatedBg)
            )
        },
        bottomBar = {
            CustomBottomBar(
                activeTab = activeTab,
                onTabSelected = { activeTab = it }
            )
        },
        floatingActionButton = {
            if (activeTab == "dashboard" && dashSubTab == "expenses" && activeRoom != null) {
                FloatingActionButton(
                    onClick = { showAddExpenseDialog = true },
                    containerColor = SophisticatedAccent,
                    contentColor = SophisticatedOnAccent,
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Expense", modifier = Modifier.size(28.dp))
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (activeRoom == null) {
                    EmptyRoomState(onAddRoomClick = { showAddRoomDialog = true })
                } else {
                    when (activeTab) {
                        "dashboard" -> {
                            DashboardSection(
                                activeRoom = activeRoom!!,
                                activeExpenses = activeExpenses,
                                filteredExpenses = filteredExpenses,
                                searchResults = emptyList(), // we rely on live filter
                                dashSubTab = dashSubTab,
                                onDashSubTabChanged = { dashSubTab = it },
                                onExpenseClick = { editingExpense = it },
                                onExpenseDelete = { viewModel.deleteExpenseToTrash(it) },
                                onExpenseHistory = { selectedExpenseForHistory = it },
                                analytics = analytics,
                                timeframe = viewModel.analyticsTimeframe.collectAsStateWithLifecycle().value,
                                onTimeframeChanged = { viewModel.analyticsTimeframe.value = it },
                                logs = activityLogs,
                                viewModel = viewModel
                            )
                        }
                        "members" -> {
                            MembersSection(
                                members = activeMembers,
                                categories = categories,
                                onAddMember = { name ->
                                    viewModel.addMember(name) { err ->
                                        // Simple alert
                                    }
                                },
                                onDeleteMember = { member ->
                                    viewModel.deleteMember(
                                        member = member,
                                        onHasExpensesWarning = { hasExpensesWarningMember = member },
                                        onConfirmedAction = {}
                                    )
                                },
                                onAddCategory = { viewModel.addCustomCategory(it) },
                                onDeleteCategory = { viewModel.deleteCustomCategory(it) }
                            )
                        }
                        "settlements" -> {
                            SettlementsSection(
                                resultState = settlementState,
                                members = activeMembers,
                                historicalSettlements = viewModel.activeRoomSettlementPaymentsFiltered.collectAsStateWithLifecycle().value,
                                carryForward = viewModel.isCarryForwardEnabled.collectAsStateWithLifecycle().value,
                                onCarryForwardToggled = { viewModel.toggleCarryForward(it) },
                                viewModel = viewModel
                            )
                        }
                        "settings" -> {
                            SettingsSection(
                                isCarryForward = viewModel.isCarryForwardEnabled.collectAsStateWithLifecycle().value,
                                isMonthlyReset = viewModel.isMonthlyAutoResetEnabled.collectAsStateWithLifecycle().value,
                                isMarkAsPaid = viewModel.isMarkAsPaidEnabled.collectAsStateWithLifecycle().value,
                                onCarryForwardToggled = { viewModel.toggleCarryForward(it) },
                                onMonthlyResetToggled = { viewModel.toggleMonthlyAutoReset(it) },
                                onMarkAsPaidToggled = { viewModel.toggleMarkAsPaid(it) },
                                onBackupCopy = {
                                    // Serialize everything in lists and produce json
                                    val backup = viewModel.exportBackupString(allRooms, activeMembers, rawExpenses, viewModel.activeRoomSettlementPayments.value, categories, activityLogs)
                                    clipboardManager.setText(AnnotatedString(backup))
                                },
                                onBackupRestore = { json ->
                                    viewModel.restoreBackupImport(json, {}, {})
                                },
                                onCSVExport = {
                                    val csv = viewModel.exportActiveRoomToCSV()
                                    clipboardManager.setText(AnnotatedString(csv))
                                },
                                onCSVImport = { csv ->
                                    val res = viewModel.importActiveRoomFromCSV(csv)
                                    viewModel.executeCSVImport(res)
                                },
                                onFullReset = {
                                    viewModel.clearAllDataAndRestart {}
                                },
                                roomBudget = activeRoom?.budget ?: 0.0,
                                onRoomBudgetChanged = { viewModel.updateRoomBudget(it) },
                                isDarkMode = viewModel.isDarkMode.collectAsStateWithLifecycle().value,
                                onDarkModeToggled = { viewModel.toggleDarkMode(it) }
                            )
                        }
                    }
                }
            }

            // Undo Toast Banner Overlay
            AnimatedVisibility(
                visible = showBanner,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                pendingSettlement?.let { pending ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SophisticatedNavActivePill),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color(0x1BFFFFFF))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Marked Settlement as Paid",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = Color.White
                                )
                                Text(
                                    text = "₹${String.format("%.2f", pending.amount)} • ${pending.fromName} → ${pending.toName}",
                                    fontSize = 12.sp,
                                    color = SophisticatedAccent
                                )
                            }
                            // Text countdown
                            Text(
                                text = "${bannerCountdown}s",
                                fontSize = 13.sp,
                                color = SophisticatedText.copy(alpha = 0.6f),
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                            TextButton(
                                onClick = {
                                    viewModel.undoPendingSettlement()
                                    showBanner = false
                                }
                            ) {
                                Text("UNDO", color = ErrorRose, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    // --- DIALOGS CONTROLLERS ---

    if (showRoomSelector) {
        RoomSelectorDialog(
            rooms = allRooms,
            activeRoomId = activeRoom?.id,
            onClose = { showRoomSelector = false },
            onSelect = {
                viewModel.selectRoom(it)
                showRoomSelector = false
            },
            onAddRoomClick = {
                showAddRoomDialog = true
                showRoomSelector = false
            },
            onDeleteRoom = {
                viewModel.deleteRoom(it) {}
            }
        )
    }

    if (showAddRoomDialog) {
        AddRoomDialog(
            onClose = { showAddRoomDialog = false },
            onSave = { name, budget ->
                viewModel.createRoom(name, budget) {
                    showAddRoomDialog = false
                }
            }
        )
    }

    if (showAddExpenseDialog) {
        AddEditExpenseDialog(
            expense = null,
            members = activeMembers,
            customCategories = categories,
            onClose = { showAddExpenseDialog = false },
            onSave = { title, amt, cat, date, payer, splits, notes ->
                viewModel.addExpense(
                    title = title,
                    amount = amt,
                    category = cat,
                    date = date,
                    payerId = payer,
                    splitMemberIds = splits,
                    notes = notes,
                    onDuplicateDetected = { bypass ->
                        dupeCheckCallback = bypass
                    },
                    onSuccess = {
                        showAddExpenseDialog = false
                    }
                )
            }
        )
    }

    if (editingExpense != null) {
        AddEditExpenseDialog(
            expense = editingExpense,
            members = activeMembers,
            customCategories = categories,
            onClose = { editingExpense = null },
            onSave = { title, amt, cat, date, payer, splits, notes ->
                viewModel.updateExpense(
                    id = editingExpense!!.id,
                    title = title,
                    amount = amt,
                    category = cat,
                    date = date,
                    payerId = payer,
                    splitMemberIds = splits,
                    notes = notes,
                    onSuccess = {
                        editingExpense = null
                    }
                )
            }
        )
    }

    dupeCheckCallback?.let { callback ->
        AlertDialog(
            onDismissRequest = { dupeCheckCallback = null },
            title = { Text("Duplicate Transaction?", fontFamily = FontFamily.Serif, color = SophisticatedAccent) },
            text = { Text("An identical expense with this title, amount and date exists in this Room. Keep anyway?", color = SophisticatedText) },
            confirmButton = {
                TextButton(onClick = {
                    callback()
                    dupeCheckCallback = null
                    showAddExpenseDialog = false
                }) {
                    Text("YES, CONFIRM", color = SophisticatedAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { dupeCheckCallback = null }) {
                    Text("CANCEL", color = ErrorRose)
                }
            },
            containerColor = SophisticatedCardStart
        )
    }

    if (showFiltersDialog) {
        FiltersDialog(
            viewModel = viewModel,
            members = activeMembers,
            categories = categories,
            onClose = { showFiltersDialog = false }
        )
    }

    if (showTrashDialog) {
        TrashBinDialog(
            expenses = rawExpenses.filter { it.isDeleted },
            onClose = { showTrashDialog = false },
            onRestore = { viewModel.restoreExpenseFromTrash(it) },
            onPurge = { viewModel.purgeExpensePermanently(it) }
        )
    }

    selectedExpenseForHistory?.let { exp ->
        AuditHistoryDialog(
            expense = exp,
            historiesFlow = viewModel.getExpenseEditHistory(exp.id),
            onClose = { selectedExpenseForHistory = null }
        )
    }

    hasExpensesWarningMember?.let { member ->
        AlertDialog(
            onDismissRequest = { hasExpensesWarningMember = null },
            title = { Text("Dynamic Spender Alert", fontFamily = FontFamily.Serif, color = ErrorRose) },
            text = { Text("This member has dynamic spending or shares tied to their records. Deleting this member will permanently delete all associated expenses. Settle up first, or confirm force delete.", color = SophisticatedText) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.forceDeleteMember(member)
                        hasExpensesWarningMember = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRose)
                ) {
                    Text("FORCE DELETE ALL ENTRIES")
                }
            },
            dismissButton = {
                TextButton(onClick = { hasExpensesWarningMember = null }) {
                    Text("CANCEL")
                }
            },
            containerColor = SophisticatedCardStart
        )
    }
}

// --- COMPOSE WIDGETS ---

@Composable
fun CustomBottomBar(activeTab: String, onTabSelected: (String) -> Unit) {
    val items = listOf(
        Triple("dashboard", "Dashboard", Icons.Default.Menu),
        Triple("members", "Groups", Icons.Default.Person),
        Triple("settlements", "Settle Up", Icons.Default.Refresh),
        Triple("settings", "Preferences", Icons.Default.Settings)
    )

    NavigationBar(
        containerColor = SophisticatedNavBarBg,
        tonalElevation = 8.dp,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        items.forEach { (tab, label, icon) ->
            val selected = activeTab == tab
            NavigationBarItem(
                selected = selected,
                onClick = { onTabSelected(tab) },
                icon = { Icon(icon, contentDescription = label) },
                label = { Text(label, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = SophisticatedAccent,
                    unselectedIconColor = SophisticatedText.copy(alpha = 0.4f),
                    selectedTextColor = SophisticatedAccent,
                    unselectedTextColor = SophisticatedText.copy(alpha = 0.4f),
                    indicatorColor = SophisticatedNavActivePill
                )
            )
        }
    }
}

@Composable
fun EmptyRoomState(onAddRoomClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = SophisticatedAccent.copy(alpha = 0.4f),
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Welcome to Cleario",
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = SophisticatedText
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "Create a trip or monthly utility group room to start recording, tracking, and optimizing budgets with your smart ledger.",
                color = SophisticatedText.copy(alpha = 0.5f),
                textAlign = TextAlign.Center,
                fontSize = 14.sp
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onAddRoomClick,
                colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text("CREATE FIRST ROOM & LEDGER", fontWeight = FontWeight.Bold)
            }
        }
    }
}

// --- DASHBOARD SECTION ---

@Composable
fun DashboardSection(
    activeRoom: RoomGroup,
    activeExpenses: List<Expense>,
    filteredExpenses: List<Expense>,
    searchResults: List<Expense>,
    dashSubTab: String,
    onDashSubTabChanged: (String) -> Unit,
    onExpenseClick: (Expense) -> Unit,
    onExpenseDelete: (Expense) -> Unit,
    onExpenseHistory: (Expense) -> Unit,
    analytics: ClearioViewModel.AnalyticsResult,
    timeframe: String,
    onTimeframeChanged: (String) -> Unit,
    logs: List<ActivityLog>,
    viewModel: ClearioViewModel
) {
    val members by viewModel.activeRoomMembers.collectAsStateWithLifecycle()

    Column(modifier = Modifier.fillMaxSize()) {
        // gradient premium budget card
        Spacer(modifier = Modifier.height(4.dp))
        BudgetCard(activeRoom = activeRoom, expenses = activeExpenses)

        Spacer(modifier = Modifier.height(12.dp))

        // sub tab selection pill styled exactly like the design spec
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(Color(0x0EFFFFFF), RoundedCornerShape(16.dp))
                .padding(4.dp)
        ) {
            listOf(
                "expenses" to "Expenses",
                "analytics" to "Analytics",
                "activity_logs" to "Activities"
            ).forEach { (tabId, label) ->
                val selected = dashSubTab == tabId
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) SophisticatedAccent else Color.Transparent)
                        .clickable { onDashSubTabChanged(tabId) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (selected) SophisticatedOnAccent else SophisticatedText.copy(alpha = 0.6f),
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 12.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // dynamic child layout rendering
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            when (dashSubTab) {
                "expenses" -> {
                    ExpensesListView(
                        filteredExpenses = filteredExpenses,
                        members = members,
                        onExpenseClick = onExpenseClick,
                        onExpenseDelete = onExpenseDelete,
                        onExpenseHistory = onExpenseHistory,
                        viewModel = viewModel
                    )
                }
                "analytics" -> {
                    AnalyticsView(
                        analytics = analytics,
                        timeframe = timeframe,
                        onTimeframeChanged = onTimeframeChanged,
                        members = members
                    )
                }
                "activity_logs" -> {
                    ActivityLogsView(logs = logs, viewModel = viewModel)
                }
            }
        }
    }
}

@Composable
fun BudgetCard(activeRoom: RoomGroup, expenses: List<Expense>) {
    val totalSpent = expenses.sumOf { it.amount }
    val budget = activeRoom.budget
    val budgetLeft = budget - totalSpent
    val pct = if (budget > 0) (totalSpent / budget).coerceIn(0.0, 1.0).toFloat() else 0f

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        border = BorderStroke(1.dp, Color(0x0CFFFFFF)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .height(145.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(SophisticatedCardStart, SophisticatedCardEnd)
                    )
                )
                .padding(18.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            "TOTAL SPENDING",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = SophisticatedText.copy(alpha = 0.4f),
                            letterSpacing = 1.sp
                        )
                        Text(
                            text = "₹${String.format("%,.2f", totalSpent)}",
                            fontFamily = FontFamily.Serif,
                            fontWeight = FontWeight.Light,
                            fontSize = 28.sp,
                            color = SophisticatedAccent,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                    if (budget > 0) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "BUDGET LEFT",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = SophisticatedText.copy(alpha = 0.4f),
                                letterSpacing = 1.sp
                            )
                            Text(
                                text = "₹${String.format("%,.0f", budgetLeft)}",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                color = if (budgetLeft >= 0) SuccessEmerald else ErrorRose,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }

                Column {
                    if (budget > 0) {
                        LinearProgressIndicator(
                            progress = { pct },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = SophisticatedAccent,
                            trackColor = Color(0x1BFFFFFF)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Limit: ₹${String.format("%,.0f", budget)}",
                                fontSize = 10.sp,
                                color = SophisticatedText.copy(alpha = 0.35f)
                            )
                            Text(
                                "${(pct * 100).toInt()}% Used",
                                fontSize = 10.sp,
                                color = SophisticatedText.copy(alpha = 0.35f)
                            )
                        }
                    } else {
                        // Helpful nudge
                        Text(
                            text = "Setup a Monthly Budget inside Preferences to monitor limits actively.",
                            color = SophisticatedText.copy(alpha = 0.35f),
                            fontSize = 11.sp,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpensesListView(
    filteredExpenses: List<Expense>,
    members: List<Member>,
    onExpenseClick: (Expense) -> Unit,
    onExpenseDelete: (Expense) -> Unit,
    onExpenseHistory: (Expense) -> Unit,
    viewModel: ClearioViewModel
) {
    if (filteredExpenses.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    Icons.Outlined.Info,
                    contentDescription = null,
                    tint = SophisticatedText.copy(alpha = 0.2f),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "No Expenses Recorded",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = SophisticatedText.copy(alpha = 0.6f)
                )
                Text(
                    "Adjust query filters or tap the action circle below to record splits.",
                    fontSize = 12.sp,
                    color = SophisticatedText.copy(alpha = 0.4f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, start = 16.dp, end = 16.dp)
                )
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filteredExpenses, key = { it.id }) { expense ->
                ExpenseItemRow(
                    expense = expense,
                    members = members,
                    onClick = { onExpenseClick(expense) },
                    onDelete = { onExpenseDelete(expense) },
                    onHistory = { onExpenseHistory(expense) },
                    viewModel = viewModel
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExpenseItemRow(
    expense: Expense,
    members: List<Member>,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    onHistory: () -> Unit,
    viewModel: ClearioViewModel
) {
    val payerName = members.find { it.id == expense.payerId }?.name ?: "Unknown"
    val splitCount = expense.splitMemberIds.split(",").filter { it.isNotBlank() }.size

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onDelete
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // category visual circle avatar
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x13FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                val icon = when (expense.category.lowercase().trim()) {
                    "meals", "food", "restaurant" -> "🍔"
                    "commute", "taxi", "cab" -> "🚗"
                    "market", "grocery" -> "🛍️"
                    "stay", "hotels" -> "🏨"
                    "events", "tickets" -> "🎟️"
                    else -> "💸"
                }
                Text(icon, fontSize = 18.sp)
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = SophisticatedText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Paid by $payerName • $splitCount partners",
                    fontSize = 11.sp,
                    color = SophisticatedText.copy(alpha = 0.4f),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "₹${String.format("%.2f", expense.amount)}",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = SophisticatedText
                )
                Text(
                    text = viewModel.formatDate(expense.date),
                    fontSize = 9.sp,
                    color = SophisticatedText.copy(alpha = 0.3f),
                    modifier = Modifier.padding(top = 2.dp)
                )
                IconButton(
                    onClick = onHistory,
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        Icons.Default.Info,
                        contentDescription = "Audit History",
                        tint = SophisticatedAccent.copy(alpha = 0.4f),
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}

// --- ANALYTICS VIEW ---

@Composable
fun AnalyticsView(
    analytics: ClearioViewModel.AnalyticsResult,
    timeframe: String,
    onTimeframeChanged: (String) -> Unit,
    members: List<Member>
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // timeframe selection filter row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf("Daily", "Weekly", "Monthly", "Custom").forEach { range ->
                val active = timeframe == range
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) SophisticatedNavActivePill else SophisticatedItemBg)
                        .clickable { onTimeframeChanged(range) }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        range,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (active) SophisticatedAccent else SophisticatedText.copy(alpha = 0.5f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // summary details breakdown grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnalyticsSummaryWidget(
                label = "MOST SPENT CATEGORY",
                value = analytics.mostUsedCategory,
                color = SophisticatedAccent,
                modifier = Modifier.weight(1f)
            )
            AnalyticsSummaryWidget(
                label = "AVG PER MEMBER",
                value = "₹${String.format("%.0f", analytics.avgExpensePerMember)}",
                color = SuccessEmerald,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnalyticsSummaryWidget(
                label = "HIGHEST SPENDER",
                value = analytics.highestSpender,
                desc = "₹${String.format("%.0f", analytics.highestSpenderAmount)} paid",
                color = SophisticatedAccent,
                modifier = Modifier.weight(1f)
            )
            AnalyticsSummaryWidget(
                label = "TOTAL COST ENTRIES",
                value = "${analytics.totalExpenseCount} items",
                desc = "₹${String.format("%.0f", analytics.avgExpensePerDay)}/day avg",
                color = SophisticatedAccent,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Categories visual charts bar lists
        Text(
            "SPENDING DISTRIBUTION BY CATEGORY",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (analytics.categoryTotals.isEmpty()) {
            Text(
                "No categorical expenses in this period.",
                color = SophisticatedText.copy(alpha = 0.4f),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            val maxCatValue = analytics.categoryTotals.values.maxOrNull() ?: 1.0
            analytics.categoryTotals.entries.sortedByDescending { it.value }.forEach { (category, value) ->
                val ratio = (value / maxCatValue).toFloat()
                Column(modifier = Modifier.padding(vertical = 6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(category, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = SophisticatedText)
                        Text("₹${String.format("%.2f", value)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SophisticatedAccent)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(Color(0x0EFFFFFF))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(ratio)
                                .clip(CircleShape)
                                .background(SophisticatedAccent)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Groups Member dynamic share status
        Text(
            "MEMBER BALANCES REPORT",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        analytics.memberReports.forEach { report ->
            Card(
                colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(SophisticatedNavActivePill),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            report.name.take(2).uppercase(),
                            color = SophisticatedAccent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(report.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = SophisticatedText)
                        Text(
                            "Paid ₹${String.format("%.0f", report.totalPaid)} • Share ₹${String.format("%.0f", report.totalShared)}",
                            fontSize = 10.sp,
                            color = SophisticatedText.copy(alpha = 0.4f)
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val isCreditor = report.netBalance >= 0.01
                        val isNearZero = Math.abs(report.netBalance) < 0.05
                        val labelColor = when {
                            isNearZero -> SophisticatedText.copy(alpha = 0.4f)
                            isCreditor -> SuccessEmerald
                            else -> ErrorRose
                        }
                        val prefix = when {
                            isNearZero -> ""
                            isCreditor -> "+"
                            else -> ""
                        }
                        Text(
                            text = "$prefix₹${String.format("%.2f", report.netBalance)}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = labelColor
                        )
                        Text(
                            text = if (isNearZero) "Settled" else if (isCreditor) "Receives" else "Owes",
                            fontSize = 9.sp,
                            color = labelColor.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun AnalyticsSummaryWidget(
    label: String,
    value: String,
    desc: String? = null,
    color: Color = SophisticatedAccent,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                label,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                color = SophisticatedText.copy(alpha = 0.4f),
                letterSpacing = 0.5.sp
            )
            Text(
                value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.padding(top = 4.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            desc?.let {
                Text(
                    it,
                    fontSize = 10.sp,
                    color = SophisticatedText.copy(alpha = 0.4f),
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
    }
}

// --- ACTIVITIES ACTIONS LOGS VIEWS ---

@Composable
fun ActivityLogsView(logs: List<ActivityLog>, viewModel: ClearioViewModel) {
    if (logs.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("No operations logged.", color = SophisticatedText.copy(alpha = 0.4f), fontSize = 13.sp)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(logs, key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(log.action, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = SophisticatedAccent)
                            Text(
                                viewModel.formatDate(log.timestamp),
                                fontSize = 9.sp,
                                color = SophisticatedText.copy(alpha = 0.3f)
                            )
                        }
                        Text(
                            log.details,
                            fontSize = 11.sp,
                            color = SophisticatedText.copy(alpha = 0.7f),
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

// --- MEMBERS SECTION ---

@Composable
fun MembersSection(
    members: List<Member>,
    categories: List<CustomCategory>,
    onAddMember: (String) -> Unit,
    onDeleteMember: (Member) -> Unit,
    onAddCategory: (String) -> Unit,
    onDeleteCategory: (Long) -> Unit
) {
    var newMemberName by remember { mutableStateOf("") }
    var newCategoryName by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Group Members Setup
        Text(
            "MANAGE MEMBERS",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Inline form to add member
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newMemberName,
                onValueChange = { newMemberName = it },
                label = { Text("New Member Name", color = SophisticatedText.copy(alpha = 0.5f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SophisticatedAccent,
                    unfocusedBorderColor = Color(0x1BFFFFFF),
                    focusedLabelColor = SophisticatedAccent,
                    unfocusedLabelColor = SophisticatedText,
                    focusedTextColor = SophisticatedText,
                    unfocusedTextColor = SophisticatedText
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    if (newMemberName.isNotBlank()) {
                        onAddMember(newMemberName)
                        newMemberName = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(56.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (members.isEmpty()) {
            Text(
                "No members are added to this group yet.",
                color = SophisticatedText.copy(alpha = 0.4f),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                members.forEach { member ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(SophisticatedNavActivePill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        member.name.take(2).uppercase(),
                                        color = SophisticatedAccent,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(member.name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = SophisticatedText)
                            }
                            IconButton(onClick = { onDeleteMember(member) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove Member", tint = ErrorRose.copy(alpha = 0.8f))
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Custom Categories Setup
        Text(
            "CUSTOM LEDGER CATEGORIES",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = newCategoryName,
                onValueChange = { newCategoryName = it },
                label = { Text("Category Name", color = SophisticatedText.copy(alpha = 0.5f)) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SophisticatedAccent,
                    unfocusedBorderColor = Color(0x1BFFFFFF),
                    focusedLabelColor = SophisticatedAccent,
                    unfocusedLabelColor = SophisticatedText,
                    focusedTextColor = SophisticatedText,
                    unfocusedTextColor = SophisticatedText
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    if (newCategoryName.isNotBlank()) {
                        onAddCategory(newCategoryName)
                        newCategoryName = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(56.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val staticCats = listOf("Meals", "Commute", "Market", "Stay", "Events", "General")
        val combinedDetails = staticCats.map { it to false } + categories.map { it.name to true }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            combinedDetails.forEach { (catName, isCustom) ->
                val matchingCustomId = categories.find { it.name == catName }?.id
                Card(
                    colors = CardDefaults.cardColors(containerColor = if (isCustom) SophisticatedNavActivePill else SophisticatedItemBg),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(catName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (isCustom) SophisticatedAccent else SophisticatedText.copy(alpha = 0.7f))
                        if (isCustom && matchingCustomId != null) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Delete",
                                tint = ErrorRose,
                                modifier = Modifier
                                    .size(14.dp)
                                    .clickable { onDeleteCategory(matchingCustomId) }
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }
}

// --- SETTLEMENTS OPTIMIZER SECTION ---

@Composable
fun SettlementsSection(
    resultState: ClearioViewModel.SettlementEngineResult,
    members: List<Member>,
    historicalSettlements: List<SettlementPayment>,
    carryForward: Boolean,
    onCarryForwardToggled: (Boolean) -> Unit,
    viewModel: ClearioViewModel
) {
    var selectedSettlePayType by remember { mutableStateOf("UPI") }
    var userNoteInput by remember { mutableStateOf("") }
    var paymentDetailsToRecord by remember { mutableStateOf<ClearioViewModel.SettlementLine?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Optimal Minimized Debts List header
        Text(
            "OPTIMAL DEBT SETTLEMENTS",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (resultState.settlements.isEmpty()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🎉 All accounts settled!", fontWeight = FontWeight.Bold, color = SuccessEmerald, fontSize = 14.sp)
                    Text("Every member's expense ledger balances strictly evaluate to zero net debts.", color = SophisticatedText.copy(alpha = 0.5f), fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                resultState.settlements.forEach { item ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${item.fromMemberName} owes ${item.toMemberName}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = SophisticatedText
                                )
                                Text(
                                    text = "Split optimizes minimal transfers.",
                                    fontSize = 10.sp,
                                    color = SophisticatedText.copy(alpha = 0.4f),
                                    modifier = Modifier.padding(top = 1.dp)
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "₹${String.format("%.2f", item.amount)}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = SophisticatedAccent,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                                Button(
                                    onClick = { paymentDetailsToRecord = item },
                                    colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.height(30.dp),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("SETTLE", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // History list of payments
        Text(
            "SETTLEMENT LOGS HISTORY",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (historicalSettlements.isEmpty()) {
            Text(
                "No payments recorded yet.",
                color = SophisticatedText.copy(alpha = 0.4f),
                fontSize = 12.sp,
                modifier = Modifier.padding(vertical = 4.dp)
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                historicalSettlements.forEach { sPay ->
                    val fromName = members.find { it.id == sPay.paidByMemberId }?.name ?: "Unknown"
                    val toName = members.find { it.id == sPay.paidToMemberId }?.name ?: "Unknown"

                    Card(
                        colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "$fromName Paid $toName",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = SophisticatedText
                                )
                                Text(
                                    text = "Amt: ₹${String.format("%.2f", sPay.amount)} • Tech: ${sPay.paymentType} ${sPay.notes?.let { "• $it" } ?: ""}",
                                    fontSize = 10.sp,
                                    color = SophisticatedAccent
                                )
                            }
                            Text(
                                text = viewModel.formatDate(sPay.date),
                                fontSize = 9.sp,
                                color = SophisticatedText.copy(alpha = 0.3f)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(32.dp))
    }

    // Modal dialog to settle up recorded options
    paymentDetailsToRecord?.let { details ->
        Dialog(onDismissRequest = { paymentDetailsToRecord = null }) {
            Card(
                colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                border = BorderStroke(1.dp, Color(0x0EFFFFFF))
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Settle Up optimal debit", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedAccent)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "${details.fromMemberName} is playing out cash of ₹${String.format("%.2f", details.amount)} directly to ${details.toMemberName}. Record this transfer?",
                        color = SophisticatedText.copy(alpha = 0.7f),
                        fontSize = 12.sp
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Text("PAYMENT METHOD", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf("UPI", "Cash", "Bank", "Other").forEach { method ->
                            val active = selectedSettlePayType == method
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (active) SophisticatedAccent else SophisticatedItemBg)
                                    .clickable { selectedSettlePayType = method }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(method, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) SophisticatedOnAccent else SophisticatedText)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = userNoteInput,
                        onValueChange = { userNoteInput = it },
                        label = { Text("Notes", color = SophisticatedText.copy(alpha = 0.5f)) },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SophisticatedAccent,
                            unfocusedBorderColor = Color(0x1BFFFFFF),
                            focusedTextColor = SophisticatedText,
                            unfocusedTextColor = SophisticatedText
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = { paymentDetailsToRecord = null }) {
                            Text("CANCEL", color = ErrorRose)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                viewModel.markSettlementAsPaid(
                                    fromId = details.fromMemberId,
                                    fromName = details.fromMemberName,
                                    toId = details.toMemberId,
                                    toName = details.toMemberName,
                                    amount = details.amount,
                                    noteType = selectedSettlePayType,
                                    noteText = userNoteInput.takeIf { it.isNotBlank() }
                                )
                                paymentDetailsToRecord = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("RECORD STATUS")
                        }
                    }
                }
            }
        }
    }
}

// --- SETTINGS PREFERENCES SECTION ---

@Composable
fun SettingsSection(
    isCarryForward: Boolean,
    isMonthlyReset: Boolean,
    isMarkAsPaid: Boolean,
    onCarryForwardToggled: (Boolean) -> Unit,
    onMonthlyResetToggled: (Boolean) -> Unit,
    onMarkAsPaidToggled: (Boolean) -> Unit,
    onBackupCopy: () -> Unit,
    onBackupRestore: (String) -> Unit,
    onCSVExport: () -> Unit,
    onCSVImport: (String) -> Unit,
    onFullReset: () -> Unit,
    roomBudget: Double,
    onRoomBudgetChanged: (Double) -> Unit,
    isDarkMode: Boolean,
    onDarkModeToggled: (Boolean) -> Unit
) {
    var rawBudgetInput by remember(roomBudget) { mutableStateOf(if (roomBudget > 0) roomBudget.toInt().toString() else "") }
    var rawRestoreInput by remember { mutableStateOf("") }
    var csvImportInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        // Budgeting
        Text(
            "BUDGET CAP LIMITS",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = rawBudgetInput,
                onValueChange = { rawBudgetInput = it },
                label = { Text("Monthly Target Budget", color = SophisticatedText.copy(alpha = 0.5f)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SophisticatedAccent,
                    unfocusedBorderColor = Color(0x1BFFFFFF),
                    focusedLabelColor = SophisticatedAccent,
                    unfocusedTextColor = SophisticatedText,
                    unfocusedLabelColor = SophisticatedText,
                    focusedTextColor = SophisticatedText
                ),
                shape = RoundedCornerShape(12.dp),
                prefix = { Text("₹") },
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    val amt = rawBudgetInput.toDoubleOrNull() ?: 0.0
                    onRoomBudgetChanged(amt)
                },
                colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(56.dp)
            ) {
                Text("SAVE")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Switches
        Text(
            "PREFERENCES & RULES",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Card(colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg), shape = RoundedCornerShape(16.dp)) {
            Column {
                SettingsSwitchRow(
                    tag = "Carry Forward Prior Balances",
                    sub = "Enables cumulative starting debts calculated from prior months if monthly reset is toggled.",
                    checked = isCarryForward,
                    onCheckedChange = onCarryForwardToggled
                )
                HorizontalDivider(color = Color(0x0EFFFFFF))
                SettingsSwitchRow(
                    tag = "Auto Monthly Reset",
                    sub = "Automatically resets the ledger display to only current calendar month expenses.",
                    checked = isMonthlyReset,
                    onCheckedChange = onMonthlyResetToggled
                )
                HorizontalDivider(color = Color(0x0EFFFFFF))
                SettingsSwitchRow(
                    tag = "Settle Settle-Up Fast-Action",
                    sub = "Allows immediate virtual checkout marking Optimal debts as paid with undo features.",
                    checked = isMarkAsPaid,
                    onCheckedChange = onMarkAsPaidToggled
                )
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Backup
        Text(
            "SYSTEM BACKUPS & INTEROPERABILITY",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = SophisticatedText.copy(alpha = 0.4f),
            letterSpacing = 1.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("EXPORT / IMPORT FULL COMPOSITE BACKUP", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = SophisticatedAccent)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onBackupCopy,
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy Full JSON", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = onCSVExport,
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Copy Room CSV", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = rawRestoreInput,
                    onValueChange = { rawRestoreInput = it },
                    label = { Text("Paste JSON Backup String to Restore", color = SophisticatedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (rawRestoreInput.isNotBlank()) {
                            onBackupRestore(rawRestoreInput)
                            rawRestoreInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessEmerald, contentColor = SophisticatedOnAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("RESTORE DATABASE BACKUP", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))

                OutlinedTextField(
                    value = csvImportInput,
                    onValueChange = { csvImportInput = it },
                    label = { Text("Paste CSV String to Import Room", color = SophisticatedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (csvImportInput.isNotBlank()) {
                            onCSVImport(csvImportInput)
                            csvImportInput = ""
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = SuccessEmerald, contentColor = SophisticatedOnAccent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("IMPORT CSV DATA", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(26.dp))

        // Factory reset
        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0x0FFF3E3E)),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("DANGER FACTORY OPTIONS", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = ErrorRose)
                Text("This permanently deletes all rooms, members, ledgers, and transactions. Action is irreversible.", color = SophisticatedText.copy(alpha = 0.5f), fontSize = 10.sp, modifier = Modifier.padding(vertical = 4.dp))
                Button(
                    onClick = onFullReset,
                    colors = ButtonDefaults.buttonColors(containerColor = ErrorRose),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("WIPE DATABASE & REBOOT LEDGER", fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(modifier = Modifier.height(30.dp))
    }
}

@Composable
fun SettingsSwitchRow(
    tag: String,
    sub: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(tag, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = SophisticatedText)
            Text(sub, fontSize = 10.sp, color = SophisticatedText.copy(alpha = 0.4f), modifier = Modifier.padding(top = 2.dp))
        }
        Spacer(modifier = Modifier.width(16.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SophisticatedOnAccent,
                checkedTrackColor = SophisticatedAccent,
                uncheckedThumbColor = SophisticatedText.copy(alpha = 0.6f),
                uncheckedTrackColor = Color(0x1BFFFFFF)
            )
        )
    }
}

// --- FULL MASTER SHEET REWRITTEN DIALOGS ---

@Composable
fun RoomSelectorDialog(
    rooms: List<RoomGroup>,
    activeRoomId: Long?,
    onClose: () -> Unit,
    onSelect: (Long) -> Unit,
    onAddRoomClick: () -> Unit,
    onDeleteRoom: (Long) -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0x0EFFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Select Ledger Room", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedAccent)
                    IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = SophisticatedText)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                    items(rooms) { room ->
                        val selected = room.id == activeRoomId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (selected) SophisticatedItemBgActive else Color.Transparent)
                                .clickable { onSelect(room.id) }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                room.name,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) SophisticatedAccent else SophisticatedText
                            )
                            IconButton(
                                onClick = { onDeleteRoom(room.id) },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = ErrorRose.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onAddRoomClick,
                    colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("CREAET NEW GROUP ROOM", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
fun AddRoomDialog(
    onClose: () -> Unit,
    onSave: (String, Double) -> Unit
) {
    var nameInput by remember { mutableStateOf("") }
    var budgetInput by remember { mutableStateOf("") }

    Dialog(onDismissRequest = onClose) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0x0EFFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text("Create Ledger Room", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedAccent)
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    label = { Text("Trip or Room Name (e.g. Goa Trip)", color = SophisticatedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = budgetInput,
                    onValueChange = { budgetInput = it },
                    label = { Text("Budget Limit (Optional)", color = SophisticatedText.copy(alpha = 0.5f)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(12.dp),
                    prefix = { Text("₹") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) {
                        Text("CANCEL", color = ErrorRose)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (nameInput.isNotBlank()) {
                                onSave(nameInput.trim(), budgetInput.toDoubleOrNull() ?: 0.0)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("PROCEED", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun AddEditExpenseDialog(
    expense: Expense?,
    members: List<Member>,
    customCategories: List<CustomCategory>,
    onClose: () -> Unit,
    onSave: (String, Double, String, Long, Long, List<Long>, String?) -> Unit
) {
    var title by remember { mutableStateOf(expense?.title ?: "") }
    var amount by remember { mutableStateOf(expense?.amount?.let { if (it == 0.0) "" else it.toString() } ?: "") }
    var selectedCategory by remember { mutableStateOf(expense?.category ?: "Meals") }
    var dateTimestamp by remember { mutableLongStateOf(expense?.date ?: System.currentTimeMillis()) }
    var payerId by remember { mutableLongStateOf(expense?.payerId ?: members.firstOrNull()?.id ?: -1L) }
    var checkSplitPartnerIds = remember {
        val initiallySplits = expense?.splitMemberIds?.split(",")?.mapNotNull { it.toLongOrNull() }
            ?: members.map { it.id }
        mutableStateListOf<Long>().apply { addAll(initiallySplits) }
    }
    var notes by remember { mutableStateOf(expense?.notes ?: "") }

    Dialog(onDismissRequest = onClose) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, Color(0x0EFFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = if (expense == null) "Log Expense Ticket" else "Edit Expense Ticket",
                    fontFamily = FontFamily.Serif,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    color = SophisticatedAccent
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("What did you buy?", color = SophisticatedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text("Ticket Amount", color = SophisticatedText.copy(alpha = 0.5f)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    prefix = { Text("₹") },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Category Options selector
                Text("CATEGORY", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                val defaultCats = listOf("Meals", "Commute", "Market", "Stay", "Events")
                val allCombinedCats = defaultCats + customCategories.map { it.name }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    allCombinedCats.forEach { cat ->
                        val active = selectedCategory == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) SophisticatedAccent else SophisticatedItemBg)
                                .clickable { selectedCategory = cat }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(cat, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) SophisticatedOnAccent else SophisticatedText)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Payer selection dropdown
                Text("WHO PAID?", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(members) { item ->
                        val active = item.id == payerId
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SophisticatedNavActivePill else SophisticatedItemBg)
                                .clickable { payerId = item.id }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(item.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) SophisticatedAccent else SophisticatedText)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Splits checklist with multi selection
                Text("SPLIT WITH WHOM?", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = {
                        checkSplitPartnerIds.clear()
                        checkSplitPartnerIds.addAll(members.map { it.id })
                    }) {
                        Text("Split All", fontSize = 11.sp, color = SophisticatedAccent)
                    }
                    TextButton(onClick = {
                        checkSplitPartnerIds.clear()
                    }) {
                        Text("Reset Selects", fontSize = 11.sp, color = ErrorRose)
                    }
                }

                members.forEach { m ->
                    val checked = checkSplitPartnerIds.contains(m.id)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) checkSplitPartnerIds.remove(m.id) else checkSplitPartnerIds.add(m.id)
                            }
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = {
                                if (checked) checkSplitPartnerIds.remove(m.id) else checkSplitPartnerIds.add(m.id)
                            },
                            colors = CheckboxDefaults.colors(
                                checkedColor = SophisticatedAccent,
                                uncheckedColor = Color(0x1BFFFFFF),
                                checkmarkColor = SophisticatedOnAccent
                            )
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(m.name, fontSize = 12.sp, color = SophisticatedText)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Private ledger notes or detail descriptions", color = SophisticatedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(18.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onClose) {
                        Text("CANCEL", color = ErrorRose)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val amt = amount.toDoubleOrNull() ?: 0.0
                            if (title.isNotBlank() && amt > 0.0 && payerId != -1L && checkSplitPartnerIds.isNotEmpty()) {
                                onSave(title.trim(), amt, selectedCategory, dateTimestamp, payerId, checkSplitPartnerIds.toList(), notes.takeIf { it.isNotBlank() })
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("RECORD TICKET", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun FiltersDialog(
    viewModel: ClearioViewModel,
    members: List<Member>,
    categories: List<CustomCategory>,
    onClose: () -> Unit
) {
    val q by viewModel.filterQuery.collectAsStateWithLifecycle()
    val preset by viewModel.filterDatePreset.collectAsStateWithLifecycle()
    val payerId by viewModel.filterPayerId.collectAsStateWithLifecycle()
    val catFilter by viewModel.filterCategory.collectAsStateWithLifecycle()

    Dialog(onDismissRequest = onClose) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0x0EFFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text("Search & Dynamic Filters", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedAccent)
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = q,
                    onValueChange = { viewModel.filterQuery.value = it },
                    label = { Text("Search by title, category, logs", color = SophisticatedText.copy(alpha = 0.5f)) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SophisticatedAccent,
                        unfocusedBorderColor = Color(0x1BFFFFFF),
                        focusedTextColor = SophisticatedText,
                        unfocusedTextColor = SophisticatedText
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text("TIMEFRAME PRESET", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("All", "Today", "This Week", "This Month").forEach { p ->
                        val active = preset == p
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) SophisticatedAccent else SophisticatedItemBg)
                                .clickable { viewModel.filterDatePreset.value = p }
                                .padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(p, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = if (active) SophisticatedOnAccent else SophisticatedText)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text("FILTER BY PAYER", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    item {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (payerId == null) SophisticatedNavActivePill else SophisticatedItemBg)
                                .clickable { viewModel.filterPayerId.value = null }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("All Players", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (payerId == null) SophisticatedAccent else SophisticatedText)
                        }
                    }
                    items(members) { m ->
                        val active = payerId == m.id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) SophisticatedNavActivePill else SophisticatedItemBg)
                                .clickable { viewModel.filterPayerId.value = m.id }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(m.name, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) SophisticatedAccent else SophisticatedText)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text("FILTER BY CATEGORY", fontSize = 8.sp, fontWeight = FontWeight.Bold, color = SophisticatedText.copy(alpha = 0.4f))
                val defaults = listOf("Meals", "Commute", "Market", "Stay", "Events")
                val combined = defaults + categories.map { it.name }

                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (catFilter == null) SophisticatedAccent else SophisticatedItemBg)
                            .clickable { viewModel.filterCategory.value = null }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text("All Categories", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (catFilter == null) SophisticatedOnAccent else SophisticatedText)
                    }

                    combined.forEach { cat ->
                        val active = catFilter == cat
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (active) SophisticatedAccent else SophisticatedItemBg)
                                .clickable { viewModel.filterCategory.value = cat }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(cat, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (active) SophisticatedOnAccent else SophisticatedText)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = { viewModel.clearAllFilters() }) {
                        Text("Reset Filters", color = ErrorRose)
                    }
                    Button(
                        onClick = onClose,
                        colors = ButtonDefaults.buttonColors(containerColor = SophisticatedAccent, contentColor = SophisticatedOnAccent),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("DONE")
                    }
                }
            }
        }
    }
}

@Composable
fun TrashBinDialog(
    expenses: List<Expense>,
    onClose: () -> Unit,
    onRestore: (Expense) -> Unit,
    onPurge: (Expense) -> Unit
) {
    Dialog(onDismissRequest = onClose) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0x0EFFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Trash bin sweeps", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedAccent)
                    IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = SophisticatedText)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (expenses.isEmpty()) {
                    Text("Deleted expenses older than 30 days are automatically auto clean-swept. Trash is empty.", color = SophisticatedText.copy(alpha = 0.5f), fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 240.dp)) {
                        items(expenses) { exp ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = SophisticatedItemBg),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(exp.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = SophisticatedText)
                                        Text("₹${String.format("%.2f", exp.amount)}", fontSize = 10.sp, color = SophisticatedAccent)
                                    }
                                    Row {
                                        IconButton(onClick = { onRestore(exp) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Refresh, contentDescription = "Restore", tint = SuccessEmerald)
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        IconButton(onClick = { onPurge(exp) }, modifier = Modifier.size(24.dp)) {
                                            Icon(Icons.Default.Delete, contentDescription = "Purge Permanently", tint = ErrorRose)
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
}

@Composable
fun AuditHistoryDialog(
    expense: Expense,
    historiesFlow: kotlinx.coroutines.flow.Flow<List<ExpenseEditHistory>>,
    onClose: () -> Unit
) {
    val histories by historiesFlow.collectAsStateWithLifecycle(initialValue = emptyList())

    Dialog(onDismissRequest = onClose) {
        Card(
            colors = CardDefaults.cardColors(containerColor = SophisticatedCardStart),
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, Color(0x0EFFFFFF)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audit Edit History", fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = SophisticatedAccent)
                    IconButton(onClick = onClose, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = SophisticatedText)
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Expense: ${expense.title} (₹${String.format("%.2f", expense.amount)})",
                    fontSize = 11.sp,
                    color = SophisticatedText.copy(alpha = 0.5f)
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (histories.isEmpty()) {
                    Text(
                        "This expense hasn't been edited. No previous versions recorded.",
                        color = SophisticatedText.copy(alpha = 0.4f),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 200.dp)) {
                        items(histories) { h ->
                            Column(modifier = Modifier.padding(vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Version updated by ${h.editedBy}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = SophisticatedAccent)
                                    val dateStr = SimpleDateFormat("dd MMM hh:mm a", Locale.getDefault()).format(Date(h.editedTime))
                                    Text(dateStr, fontSize = 9.sp, color = SophisticatedText.copy(alpha = 0.3f))
                                }
                                Text(
                                    text = "Was: ${h.originalValue}\nBecome: ${h.updatedValue}",
                                    fontSize = 10.sp,
                                    color = SophisticatedText.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                HorizontalDivider(color = Color(0x0CFFFFFF), modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
