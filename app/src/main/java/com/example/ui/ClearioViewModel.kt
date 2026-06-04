package com.example.ui

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.model.*
import com.example.data.repository.ClearioRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.text.SimpleDateFormat
import java.util.*

class ClearioViewModel(
    application: Application,
    private val repository: ClearioRepository
) : AndroidViewModel(application) {

    private val sharedPrefs: SharedPreferences =
        application.getSharedPreferences("cleario_settings", Context.MODE_PRIVATE)

    // --- Active Room Selection ---
    private val _activeRoomId = MutableStateFlow<Long?>(null)
    val activeRoomId: StateFlow<Long?> = _activeRoomId.asStateFlow()

    init {
        // Load saved roomId if it exists
        val savedRoomId = sharedPrefs.getLong("last_selected_room_id", -1L)
        if (savedRoomId != -1L) {
            _activeRoomId.value = savedRoomId
        }
        
        // Auto clean sweep for aged trash across all startup rooms
        viewModelScope.launch {
            cleanAgedTrash()
        }
    }

    fun selectRoom(roomId: Long) {
        _activeRoomId.value = roomId
        sharedPrefs.edit().putLong("last_selected_room_id", roomId).apply()
        // Run clean up when selection changes
        viewModelScope.launch {
            cleanAgedTrash()
        }
    }

    private suspend fun cleanAgedTrash() {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        // Sweep old deleted expenses
        _activeRoomId.value?.let { rId ->
            repository.getExpensesFlow(rId).firstOrNull()?.forEach { expense ->
                if (expense.isDeleted && expense.deletedAt != null && expense.deletedAt < thirtyDaysAgo) {
                    repository.permanentlyDeleteExpense(expense.id, rId, expense.title)
                }
            }
        }
    }

    // --- Persisted Settings ---
    val isDarkMode = MutableStateFlow(sharedPrefs.getBoolean("dark_mode", false))
    val isCarryForwardEnabled = MutableStateFlow(sharedPrefs.getBoolean("carry_forward", false))
    val isMonthlyAutoResetEnabled = MutableStateFlow(sharedPrefs.getBoolean("monthly_auto_reset", false))
    val isMarkAsPaidEnabled = MutableStateFlow(sharedPrefs.getBoolean("mark_as_paid_enabled", true))

    fun toggleDarkMode(enabled: Boolean) {
        isDarkMode.value = enabled
        sharedPrefs.edit().putBoolean("dark_mode", enabled).apply()
    }

    fun toggleCarryForward(enabled: Boolean) {
        isCarryForwardEnabled.value = enabled
        sharedPrefs.edit().putBoolean("carry_forward", enabled).apply()
    }

    fun toggleMonthlyAutoReset(enabled: Boolean) {
        isMonthlyAutoResetEnabled.value = enabled
        sharedPrefs.edit().putBoolean("monthly_auto_reset", enabled).apply()
    }

    fun toggleMarkAsPaid(enabled: Boolean) {
        isMarkAsPaidEnabled.value = enabled
        sharedPrefs.edit().putBoolean("mark_as_paid_enabled", enabled).apply()
    }

    // --- Core Master Data Flow ---
    val allRooms: StateFlow<List<RoomGroup>> = repository.allRoomsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeRoom: StateFlow<RoomGroup?> = combine(_activeRoomId, allRooms) { activeId, rooms ->
        rooms.find { it.id == activeId }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeRoomMembers: StateFlow<List<Member>> = _activeRoomId.flatMapLatest { roomId ->
        if (roomId != null) repository.getMembersFlow(roomId) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeRoomExpensesRaw: StateFlow<List<Expense>> = _activeRoomId.flatMapLatest { roomId ->
        if (roomId != null) repository.getExpensesFlow(roomId) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeRoomSettlementPayments: StateFlow<List<SettlementPayment>> = _activeRoomId.flatMapLatest { roomId ->
        if (roomId != null) repository.getSettlementPaymentsFlow(roomId) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeRoomCategories: StateFlow<List<CustomCategory>> = _activeRoomId.flatMapLatest { roomId ->
        if (roomId != null) repository.getCustomCategoriesFlow(roomId) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeRoomActivityLogs: StateFlow<List<ActivityLog>> = _activeRoomId.flatMapLatest { roomId ->
        if (roomId != null) repository.getActivityLogs(roomId) else flowOf(emptyList())
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- Filter States ---
    val filterQuery = MutableStateFlow("")
    val filterDateRange = MutableStateFlow<Pair<Long?, Long?>>(Pair(null, null)) // Start, End Date timestamps
    val filterDatePreset = MutableStateFlow("All") // Today, This Week, This Month, All
    val filterPayerId = MutableStateFlow<Long?>(null)
    val filterSplitMemberId = MutableStateFlow<Long?>(null)
    val filterCategory = MutableStateFlow<String?>(null)
    val filterMinAmount = MutableStateFlow<Double?>(null)
    val filterMaxAmount = MutableStateFlow<Double?>(null)

    fun clearAllFilters() {
        filterQuery.value = ""
        filterDateRange.value = Pair(null, null)
        filterDatePreset.value = "All"
        filterPayerId.value = null
        filterSplitMemberId.value = null
        filterCategory.value = null
        filterMinAmount.value = null
        filterMaxAmount.value = null
    }

    // Helper: Reset calculations helper to check dates
    private fun isTimestampInPreset(time: Long, preset: String): Boolean {
        val cal = Calendar.getInstance()
        val now = System.currentTimeMillis()
        cal.timeInMillis = now
        val todayYear = cal.get(Calendar.YEAR)
        val todayDayOfYear = cal.get(Calendar.DAY_OF_YEAR)

        val itemCal = Calendar.getInstance()
        itemCal.timeInMillis = time
        val itemYear = itemCal.get(Calendar.YEAR)
        val itemDayOfYear = itemCal.get(Calendar.DAY_OF_YEAR)

        return when (preset) {
            "Today" -> todayYear == itemYear && todayDayOfYear == itemDayOfYear
            "This Week" -> {
                // Within past 7 days
                time >= (now - 7 * 24 * 60 * 60 * 1000L)
            }
            "This Month" -> {
                todayYear == itemYear && cal.get(Calendar.MONTH) == itemCal.get(Calendar.MONTH)
            }
            else -> true
        }
    }

    // Checked active expenses (not deleted)
    val activeRoomExpenses: StateFlow<List<Expense>> = combine(
        activeRoomExpensesRaw,
        isMonthlyAutoResetEnabled,
    ) { expenses, autoReset ->
        var filtered = expenses.filter { !it.isDeleted }
        if (autoReset) {
            val startOfMonth = getStartOfCurrentMonth()
            filtered = filtered.filter { it.date >= startOfMonth }
        }
        filtered
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeRoomSettlementPaymentsFiltered: StateFlow<List<SettlementPayment>> = combine(
        activeRoomSettlementPayments,
        isMonthlyAutoResetEnabled
    ) { settlements, autoReset ->
        if (autoReset) {
            val startOfMonth = getStartOfCurrentMonth()
            settlements.filter { it.date >= startOfMonth }
        } else {
            settlements
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // Live analytics expenses (can toggle timeframe)
    val analyticsTimeframe = MutableStateFlow("This Month") // Daily, Weekly, Monthly, Custom

    // Filtered Expenses for the tab / display list
    val filteredExpenses: StateFlow<List<Expense>> = combine(
        activeRoomExpenses,
        filterQuery,
        filterDateRange,
        filterDatePreset,
        filterPayerId,
        filterSplitMemberId,
        filterCategory,
        combine(filterMinAmount, filterMaxAmount) { min, max -> Pair(min, max) }
    ) { flows ->
        @Suppress("UNCHECKED_CAST")
        val list = flows[0] as List<Expense>
        val query = flows[1] as String
        @Suppress("UNCHECKED_CAST")
        val dRange = flows[2] as Pair<Long?, Long?>
        val preset = flows[3] as String
        val payerId = flows[4] as Long?
        val splitId = flows[5] as Long?
        val cat = flows[6] as String?
        @Suppress("UNCHECKED_CAST")
        val minMax = flows[7] as Pair<Double?, Double?>

        var res = list

        // Case insensitive search
        if (query.isNotBlank()) {
            val q = query.trim().lowercase()
            res = res.filter { 
                it.title.lowercase().contains(q) || 
                (it.notes?.lowercase()?.contains(q) ?: false) ||
                it.category.lowercase().contains(q)
            }
        }

        // Date Preset
        if (preset != "All") {
            res = res.filter { isTimestampInPreset(it.date, preset) }
        } else {
            // Check custom range
            val (start, end) = dRange
            if (start != null) {
                res = res.filter { it.date >= start }
            }
            if (end != null) {
                // end day is inclusive to 23:59:59
                res = res.filter { it.date <= end + 86459000L }
            }
        }

        // Filters by people
        if (payerId != null) {
            res = res.filter { it.payerId == payerId }
        }
        if (splitId != null) {
            res = res.filter {
                val ids = it.splitMemberIds.split(",").mapNotNull { s -> s.toLongOrNull() }
                ids.contains(splitId)
            }
        }

        // Category
        if (cat != null) {
            res = res.filter { it.category == cat }
        }

        // Amount range
        val (min, max) = minMax
        if (min != null) {
            res = res.filter { it.amount >= min }
        }
        if (max != null) {
            res = res.filter { it.amount <= max }
        }

        res.sortedByDescending { it.date }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // --- Temporary Mark-as-Paid Undo Store ---
    private val _pendingSettlement = MutableStateFlow<PendingSettlement?>(null)
    val pendingSettlement: StateFlow<PendingSettlement?> = _pendingSettlement.asStateFlow()
    
    private var undoJob: Job? = null

    data class PendingSettlement(
        val fromId: Long,
        val fromName: String,
        val toId: Long,
        val toName: String,
        val amount: Double,
        val noteType: String,
        val noteText: String?
    )

    fun markSettlementAsPaid(
        fromId: Long,
        fromName: String,
        toId: Long,
        toName: String,
        amount: Double,
        noteType: String,
        noteText: String?
    ) {
        // Cancel outstanding timer if exists
        commitPendingSettlementNow()

        _pendingSettlement.value = PendingSettlement(
            fromId = fromId,
            fromName = fromName,
            toId = toId,
            toName = toName,
            amount = amount,
            noteType = noteType,
            noteText = noteText
        )

        // Run 5 second timer to commit
        undoJob = viewModelScope.launch {
            delay(5000L)
            commitPendingSettlementNow()
        }
    }

    fun undoPendingSettlement() {
        undoJob?.cancel()
        _pendingSettlement.value = null
    }

    fun commitPendingSettlementNow() {
        val pending = _pendingSettlement.value ?: return
        _pendingSettlement.value = null
        undoJob?.cancel()

        viewModelScope.launch {
            _activeRoomId.value?.let { rId ->
                val record = SettlementPayment(
                    roomId = rId,
                    paidByMemberId = pending.fromId,
                    paidToMemberId = pending.toId,
                    amount = pending.amount,
                    date = System.currentTimeMillis(),
                    paymentType = pending.noteType,
                    notes = pending.noteText
                )
                repository.insertSettlementPayment(record)
            }
        }
    }

    // --- Active Member Balances & Settlements Engine ---
    // Calculated reactively!
    val settlementEngineState: StateFlow<SettlementEngineResult> = combine(
        activeRoomMembers,
        activeRoomExpenses,
        activeRoomSettlementPaymentsFiltered,
        _pendingSettlement,
        isCarryForwardEnabled
    ) { members, expenses, settledPayments, pending, carryForward ->
        val balances = mutableMapOf<Long, Double>()
        members.forEach { balances[it.id] = 0.0 }

        // 1. Calculate Carry Forward Offsets from previous months if enabled and monthly reset in place
        // If Carry Forward is true and monthly reset is enabled, we need starting balances of previous months
        if (carryForward && isMonthlyAutoResetEnabled.value) {
            val startOfMonth = getStartOfCurrentMonth()
            _activeRoomId.value?.let { rId ->
                // All prior expenses
                val priorExpenses = repository.getExpensesFlow(rId).firstOrNull()?.filter { 
                    !it.isDeleted && it.date < startOfMonth 
                } ?: emptyList()
                
                // All prior settlement payments
                val priorSettlements = repository.getSettlementPaymentsFlow(rId).firstOrNull()?.filter {
                    it.date < startOfMonth
                } ?: emptyList()

                // Calculate balances of prior months
                priorExpenses.forEach { exp ->
                    val splits = exp.splitMemberIds.split(",").mapNotNull { it.toLongOrNull() }
                    if (splits.isNotEmpty()) {
                        val share = exp.amount / splits.size
                        splits.forEach { sId ->
                            balances[sId] = (balances[sId] ?: 0.0) - share
                        }
                        balances[exp.payerId] = (balances[exp.payerId] ?: 0.0) + exp.amount
                    }
                }

                priorSettlements.forEach { setPay ->
                    balances[setPay.paidByMemberId] = (balances[setPay.paidByMemberId] ?: 0.0) + setPay.amount
                    balances[setPay.paidToMemberId] = (balances[setPay.paidToMemberId] ?: 0.0) - setPay.amount
                }
            }
        }

        // 2. Add current active month expenses (and settlements)
        expenses.forEach { exp ->
            val splits = exp.splitMemberIds.split(",").mapNotNull { it.toLongOrNull() }
            if (splits.isNotEmpty()) {
                val share = exp.amount / splits.size
                splits.forEach { sId ->
                    balances[sId] = (balances[sId] ?: 0.0) - share
                }
                balances[exp.payerId] = (balances[exp.payerId] ?: 0.0) + exp.amount
            }
        }

        // Add current month recorded settlement payments
        settledPayments.forEach { setPay ->
            balances[setPay.paidByMemberId] = (balances[setPay.paidByMemberId] ?: 0.0) + setPay.amount
            balances[setPay.paidToMemberId] = (balances[setPay.paidToMemberId] ?: 0.0) - setPay.amount
        }

        // Apply pending virtual payment if present (which makes it disappear from settlements immediately)
        pending?.let { pen ->
            balances[pen.fromId] = (balances[pen.fromId] ?: 0.0) + pen.amount
            balances[pen.toId] = (balances[pen.toId] ?: 0.0) - pen.amount
        }

        // Ensure total balance == 0.0 (rounding allowance of 0.05 max)
        val sumOfBalances = balances.values.sum()
        val dataIntegrityOk = Math.abs(sumOfBalances) < 0.05

        // Generate minimize transaction settlements list
        val lines = mutableListOf<SettlementLine>()
        if (members.size > 1) {
            // Filter non-zero items
            val creditors = balances.entries
                .filter { it.value > 0.01 }
                .map { MutablePair(it.key, it.value) }
                .sortedByDescending { it.value }
                .toMutableList()

            val debtors = balances.entries
                .filter { it.value < -0.01 }
                .map { MutablePair(it.key, -it.value) }
                .sortedByDescending { it.value }
                .toMutableList()

            var cIdx = 0
            var dIdx = 0

            while (cIdx < creditors.size && dIdx < debtors.size) {
                val creditor = creditors[cIdx]
                val debtor = debtors[dIdx]

                val amountToTransfer = Math.min(creditor.value, debtor.value)
                if (amountToTransfer > 0.01) {
                    val fromMem = members.find { it.id == debtor.key }
                    val toMem = members.find { it.id == creditor.key }
                    if (fromMem != null && toMem != null) {
                        lines.add(
                            SettlementLine(
                                fromMemberId = fromMem.id,
                                fromMemberName = fromMem.name,
                                toMemberId = toMem.id,
                                toMemberName = toMem.name,
                                amount = amountToTransfer
                            )
                        )
                    }
                }

                creditor.value -= amountToTransfer
                debtor.value -= amountToTransfer

                if (creditor.value <= 0.01) cIdx++
                if (debtor.value <= 0.01) dIdx++
            }
        }

        SettlementEngineResult(
            balances = balances,
            settlements = lines,
            isIntegrityValid = dataIntegrityOk
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SettlementEngineResult(emptyMap(), emptyList(), true))

    data class MutablePair<K, V>(val key: K, var value: V)

    data class SettlementEngineResult(
        val balances: Map<Long, Double>,
        val settlements: List<SettlementLine>,
        val isIntegrityValid: Boolean
    )

    data class SettlementLine(
        val fromMemberId: Long,
        val fromMemberName: String,
        val toMemberId: Long,
        val toMemberName: String,
        val amount: Double
    )

    // Solo Mode flag
    val isSoloMode: StateFlow<Boolean> = activeRoomMembers.map {
        it.size <= 1
    }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    // --- Room Analytics Processor ---
    val analyticsResultState: StateFlow<AnalyticsResult> = combine(
        activeRoomExpenses,
        activeRoomMembers,
        settlementEngineState,
        analyticsTimeframe
    ) { expenses, members, engine, timeframe ->
        val now = System.currentTimeMillis()
        var scopeExpenses = expenses

        // Scope calculation relative to timescale
        // Filter scopeExpenses by timeframe
        val prevPeriodExpenses = mutableListOf<Expense>()
        val cal = Calendar.getInstance()

        // Configure periods
        val thresholdMillis = when (timeframe) {
            "Daily" -> {
                // today
                cal.timeInMillis = now
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                val start = cal.timeInMillis
                scopeExpenses = expenses.filter { it.date >= start }
                
                // previous daily
                val prevStart = start - 24 * 60 * 60 * 1000L
                prevPeriodExpenses.addAll(expenses.filter { it.date in prevStart until start })
                start
            }
            "Weekly" -> {
                val start = now - 7 * 24 * 60 * 60 * 1000L
                scopeExpenses = expenses.filter { it.date >= start }
                
                val prevStart = start - 7 * 24 * 60 * 60 * 1000L
                prevPeriodExpenses.addAll(expenses.filter { it.date in prevStart until start })
                start
            }
            "Monthly" -> {
                val start = getStartOfCurrentMonth()
                scopeExpenses = expenses.filter { it.date >= start }
                
                // previous month
                cal.timeInMillis = start
                cal.add(Calendar.MONTH, -1)
                val prevStart = cal.timeInMillis
                prevPeriodExpenses.addAll(expenses.filter { it.date in prevStart until start })
                start
            }
            else -> {
                // Custom, we check based on custom filter range
                val (start, end) = filterDateRange.value
                var s = start ?: (now - 30 * 24 * 60 * 60 * 1000L)
                val e = end ?: now
                scopeExpenses = expenses.filter { it.date in s..e + 86400000L }
                s
            }
        }

        val totalSpending = scopeExpenses.sumOf { it.amount }
        val prevTotalSpending = prevPeriodExpenses.sumOf { it.amount }

        // Comparison metrics
        val percentageChange = if (prevTotalSpending > 0.0) {
            ((totalSpending - prevTotalSpending) / prevTotalSpending) * 100.0
        } else {
            0.0
        }

        // Per Payer Spending counts
        val payerSpending = mutableMapOf<Long, Double>()
        val payerShares = mutableMapOf<Long, Double>()
        val memberExpenseCounts = mutableMapOf<Long, Int>()
        members.forEach {
            payerSpending[it.id] = 0.0
            payerShares[it.id] = 0.0
            memberExpenseCounts[it.id] = 0
        }

        scopeExpenses.forEach { exp ->
            payerSpending[exp.payerId] = (payerSpending[exp.payerId] ?: 0.0) + exp.amount
            
            val splits = exp.splitMemberIds.split(",").mapNotNull { it.toLongOrNull() }
            if (splits.isNotEmpty()) {
                val share = exp.amount / splits.size
                splits.forEach { sId ->
                    payerShares[sId] = (payerShares[sId] ?: 0.0) + share
                    // member is in expense
                    memberExpenseCounts[sId] = (memberExpenseCounts[sId] ?: 0) + 1
                }
            }
            memberExpenseCounts[exp.payerId] = (memberExpenseCounts[exp.payerId] ?: 0) + 1
        }

        // Highest Spender, Lowest Spender
        var highestSpenderId = -1L
        var highestSpenderAmt = -1.0
        var lowestSpenderId = -1L
        var lowestSpenderAmt = Double.MAX_VALUE

        payerSpending.forEach { (mId, amt) ->
            if (amt > highestSpenderAmt) {
                highestSpenderAmt = amt
                highestSpenderId = mId
            }
            if (amt < lowestSpenderAmt) {
                lowestSpenderAmt = amt
                lowestSpenderId = mId
            }
        }

        val highestSpenderName = members.find { it.id == highestSpenderId }?.name ?: "N/A"
        val lowestSpenderName = if (lowestSpenderAmt == Double.MAX_VALUE) "N/A" else members.find { it.id == lowestSpenderId }?.name ?: "N/A"

        // Category Distribution (percentage of category spending)
        val categoryTotals = mutableMapOf<String, Double>()
        scopeExpenses.forEach {
            categoryTotals[it.category] = (categoryTotals[it.category] ?: 0.0) + it.amount
        }
        val mostUsedCategory = categoryTotals.maxByOrNull { it.value }?.key ?: "N/A"

        // Average cost per day
        val totalDays = when (timeframe) {
            "Daily" -> 1
            "Weekly" -> 7
            "Monthly" -> 30
            else -> {
                val (st, en) = filterDateRange.value
                val diff = (en ?: now) - (st ?: (now - 30 * 24 * 60 * 60 * 1000L))
                val days = (diff / (24 * 60 * 60 * 1000L)).toInt()
                if (days < 1) 1 else days
            }
        }
        val avgExpensePerDay = totalSpending / totalDays
        val avgExpensePerMember = if (members.isNotEmpty()) totalSpending / members.size else 0.0
        val largestExpense = scopeExpenses.maxOfOrNull { it.amount } ?: 0.0
        val totalExpenseCount = scopeExpenses.size

        // Net Balances Bar Chart representation (engine balances)
        val memberBalancesReport = members.map { mem ->
            MemberAnalyticsReport(
                id = mem.id,
                name = mem.name,
                totalPaid = payerSpending[mem.id] ?: 0.0,
                totalShared = payerShares[mem.id] ?: 0.0,
                netBalance = engine.balances[mem.id] ?: 0.0,
                expenseCount = memberExpenseCounts[mem.id] ?: 0
            )
        }

        AnalyticsResult(
            totalSpending = totalSpending,
            percentageChange = percentageChange,
            highestSpender = highestSpenderName,
            highestSpenderAmount = highestSpenderAmt,
            lowestSpender = lowestSpenderName,
            lowestSpenderAmount = if (lowestSpenderAmt == Double.MAX_VALUE) 0.0 else lowestSpenderAmt,
            categoryTotals = categoryTotals,
            mostUsedCategory = mostUsedCategory,
            avgExpensePerDay = avgExpensePerDay,
            avgExpensePerMember = avgExpensePerMember,
            largestExpense = largestExpense,
            totalExpenseCount = totalExpenseCount,
            memberReports = memberBalancesReport
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AnalyticsResult())

    data class MemberAnalyticsReport(
        val id: Long,
        val name: String,
        val totalPaid: Double,
        val totalShared: Double,
        val netBalance: Double,
        val expenseCount: Int
    )

    data class AnalyticsResult(
        val totalSpending: Double = 0.0,
        val percentageChange: Double = 0.0, // Comparison with previous same period
        val highestSpender: String = "N/A",
        val highestSpenderAmount: Double = 0.0,
        val lowestSpender: String = "N/A",
        val lowestSpenderAmount: Double = 0.0,
        val categoryTotals: Map<String, Double> = emptyMap(),
        val mostUsedCategory: String = "N/A",
        val avgExpensePerDay: Double = 0.0,
        val avgExpensePerMember: Double = 0.0,
        val largestExpense: Double = 0.0,
        val totalExpenseCount: Int = 0,
        val memberReports: List<MemberAnalyticsReport> = emptyList()
    )

    fun getStartOfCurrentMonth(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun getDaysUntilNextReset(): Int {
        val cal = Calendar.getInstance()
        val totalDays = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val currentDay = cal.get(Calendar.DAY_OF_MONTH)
        return (totalDays - currentDay) + 1
    }

    // --- Action Methods ---

    // Rooms
    fun createRoom(name: String, budget: Double, onFinished: (Long) -> Unit) {
        viewModelScope.launch {
            val roomId = repository.insertRoom(name, budget)
            selectRoom(roomId)
            onFinished(roomId)
        }
    }

    fun updateRoomBudget(budget: Double) {
        _activeRoomId.value?.let { roomId ->
            viewModelScope.launch {
                repository.updateRoomBudget(roomId, budget)
            }
        }
    }

    fun deleteRoom(roomId: Long, onCompleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteRoomCompletely(roomId)
            if (_activeRoomId.value == roomId) {
                // Remove loaded settings and fallback
                _activeRoomId.value = null
                sharedPrefs.edit().remove("last_selected_room_id").apply()
            }
            onCompleted()
        }
    }

    // Members
    fun addMember(name: String, onError: (String) -> Unit) {
        val room = _activeRoomId.value ?: return
        if (name.trim().isEmpty()) {
            onError("Name cannot be empty.")
            return
        }
        val isDuplicate = activeRoomMembers.value.any { it.name.trim().lowercase() == name.trim().lowercase() }
        if (isDuplicate) {
            onError("Name must be unique within that room.")
            return
        }

        viewModelScope.launch {
            repository.insertMember(room, name.trim())
        }
    }

    fun deleteMember(member: Member, onHasExpensesWarning: () -> Unit, onConfirmedAction: () -> Unit) {
        viewModelScope.launch {
            // Find if this member paid or split any expenses
            val hasExpenses = activeRoomExpenses.value.any {
                it.payerId == member.id || it.splitMemberIds.split(",").contains(member.id.toString())
            }

            if (hasExpenses) {
                onHasExpensesWarning()
            } else {
                repository.deleteMember(member)
                onConfirmedAction()
            }
        }
    }

    fun forceDeleteMember(member: Member) {
        viewModelScope.launch {
            // Find and delete related expenses
            val relatedExpenses = activeRoomExpenses.value.filter {
                it.payerId == member.id || it.splitMemberIds.split(",").contains(member.id.toString())
            }
            relatedExpenses.forEach {
                repository.permanentlyDeleteExpense(it.id, member.roomId, it.title)
            }
            repository.deleteMember(member)
        }
    }

    // Custom Category Management
    fun addCustomCategory(name: String) {
        val rId = _activeRoomId.value ?: return
        if (name.trim().isEmpty()) return
        viewModelScope.launch {
            repository.insertCustomCategory(rId, name.trim())
        }
    }

    fun deleteCustomCategory(id: Long) {
        viewModelScope.launch {
            repository.deleteCustomCategory(id)
        }
    }

    // Expenses
    fun addExpense(
        title: String,
        amount: Double,
        category: String,
        date: Long,
        payerId: Long,
        splitMemberIds: List<Long>,
        notes: String?,
        onDuplicateDetected: (() -> Unit) -> Unit, // Allows to bypass duplicate check
        onSuccess: () -> Unit
    ) {
        val room = _activeRoomId.value ?: return

        val checkAndSave = {
            viewModelScope.launch {
                val expense = Expense(
                    roomId = room,
                    title = title.trim(),
                    amount = amount,
                    category = category,
                    date = date,
                    payerId = payerId,
                    splitMemberIds = splitMemberIds.joinToString(","),
                    notes = notes?.trim()
                )
                repository.insertExpense(expense)
                onSuccess()
            }
        }

        // Duplicate Check: Since we check active expenses
        // Duplicate if same title (case insensitive), amount, date (same calendar day)
        val isDuplicate = activeRoomExpenses.value.any {
            it.title.trim().lowercase() == title.trim().lowercase() &&
            Math.abs(it.amount - amount) < 0.01 &&
            isSameDay(it.date, date)
        }

        if (isDuplicate) {
            onDuplicateDetected {
                checkAndSave()
            }
        } else {
            checkAndSave()
        }
    }

    fun updateExpense(
        id: Long,
        title: String,
        amount: Double,
        category: String,
        date: Long,
        payerId: Long,
        splitMemberIds: List<Long>,
        notes: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            val original = repository.getExpenseById(id) ?: return@launch

            // Track edits
            val originalValueStr = "Title: ${original.title}, Amt: ₹${original.amount}, Cat: ${original.category}, Date: ${formatDate(original.date)}"
            val updatedValueStr = "Title: $title, Amt: ₹$amount, Cat: $category, Date: ${formatDate(date)}"

            val editRecord = ExpenseEditHistory(
                expenseId = id,
                originalValue = originalValueStr,
                updatedValue = updatedValueStr,
                editedBy = "User",
                editedTime = System.currentTimeMillis()
            )

            val updated = original.copy(
                title = title.trim(),
                amount = amount,
                category = category,
                date = date,
                payerId = payerId,
                splitMemberIds = splitMemberIds.joinToString(","),
                notes = notes?.trim()
            )

            repository.updateExpense(updated, editRecord)
            onSuccess()
        }
    }

    fun getExpenseEditHistory(expenseId: Long): Flow<List<ExpenseEditHistory>> {
        return repository.dao.getEditHistoriesForExpenseFlow(expenseId)
    }

    fun deleteExpenseToTrash(expense: Expense) {
        viewModelScope.launch {
            repository.deleteExpenseToTrash(expense)
        }
    }

    fun restoreExpenseFromTrash(expense: Expense) {
        viewModelScope.launch {
            repository.restoreExpenseFromTrash(expense)
        }
    }

    fun purgeExpensePermanently(expense: Expense) {
        viewModelScope.launch {
            repository.permanentlyDeleteExpense(expense.id, expense.roomId, expense.title)
        }
    }

    // Global Search
    val searchResults: StateFlow<List<Expense>> = combine(
        activeRoomExpenses,
        filterQuery
    ) { expenses, query ->
        if (query.trim().isEmpty()) {
            emptyList()
        } else {
            val q = query.lowercase().trim()
            expenses.filter {
                it.title.lowercase().contains(q) ||
                it.category.lowercase().contains(q) ||
                (it.notes?.lowercase()?.contains(q) ?: false)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // App Full Reset
    fun clearAllDataAndRestart(onCompleted: () -> Unit) {
        viewModelScope.launch {
            repository.clearAllData()
            _activeRoomId.value = null
            sharedPrefs.edit().remove("last_selected_room_id").apply()
            onCompleted()
        }
    }

    // --- CSV Model Export / Import ---

    fun exportActiveRoomToCSV(): String {
        val expenses = activeRoomExpenses.value
        val members = activeRoomMembers.value

        val sb = StringBuilder()
        // Column labels
        sb.append("Type,Name/Title,Amount,Date,Category,Payer,SplitPartners,Notes\n")

        // 1. Members listing
        members.forEach {
            sb.append("Member,${escapeCSV(it.name)},0,${it.createdAt},,,,\n")
        }

        // 2. Expenses listing
        expenses.forEach { exp ->
            val payerName = members.find { it.id == exp.payerId }?.name ?: "Unknown"
            val splits = exp.splitMemberIds.split(",").mapNotNull { it.toLongOrNull() }
            val splitNames = splits.map { sId -> members.find { it.id == sId }?.name ?: sId.toString() }.joinToString("|")

            sb.append("Expense,${escapeCSV(exp.title)},${exp.amount},${exp.date},${escapeCSV(exp.category)},${escapeCSV(payerName)},${escapeCSV(splitNames)},${escapeCSV(exp.notes ?: "")}\n")
        }

        return sb.toString()
    }

    fun importActiveRoomFromCSV(csvText: String): CSVImportResult {
        val membersFound = mutableListOf<String>()
        val expensesFound = mutableListOf<CSVExpenseRow>()
        var invalidRowsCount = 0

        val lines = csvText.split("\n")
        if (lines.isEmpty()) return CSVImportResult(emptyList(), emptyList(), 1)

        for (i in 1 until lines.size) {
            val line = lines[i].trim()
            if (line.isEmpty()) continue

            // Crude parse CSV line taking quotes into account
            val parts = parseCSVLine(line)
            if (parts.size < 4) {
                invalidRowsCount++
                continue
            }

            val type = parts[0]
            val value = parts[1]

            if (type.equals("Member", ignoreCase = true)) {
                if (value.isNotBlank() && !membersFound.contains(value)) {
                    membersFound.add(value)
                }
            } else if (type.equals("Expense", ignoreCase = true)) {
                try {
                    val amount = parts[2].toDoubleOrNull() ?: 0.0
                    val date = parts[3].toLongOrNull() ?: System.currentTimeMillis()
                    val cat = parts.getOrNull(4) ?: "Other"
                    val payer = parts.getOrNull(5) ?: ""
                    val splitString = parts.getOrNull(6) ?: ""
                    val notes = parts.getOrNull(7)

                    if (value.isNotBlank() && amount > 0.0 && payer.isNotBlank() && splitString.isNotBlank()) {
                        val splitPartners = splitString.split("|").filter { it.isNotBlank() }
                        expensesFound.add(
                            CSVExpenseRow(
                                title = value,
                                amount = amount,
                                date = date,
                                category = cat,
                                payerName = payer,
                                splitPartnerNames = splitPartners,
                                notes = notes
                            )
                        )
                    } else {
                        invalidRowsCount++
                    }
                } catch (e: Exception) {
                    invalidRowsCount++
                }
            } else {
                invalidRowsCount++
            }
        }

        return CSVImportResult(membersFound, expensesFound, invalidRowsCount)
    }

    fun executeCSVImport(result: CSVImportResult) {
        val currentRoomId = _activeRoomId.value ?: return

        viewModelScope.launch {
            // 1. Double check / add members
            val curMembers = repository.getMembers(currentRoomId)
            val memberIdMap = mutableMapOf<String, Long>()
            curMembers.forEach { memberIdMap[it.name.lowercase()] = it.id }

            result.membersFound.forEach { name ->
                val norm = name.trim().lowercase()
                if (!memberIdMap.containsKey(norm)) {
                    val newId = repository.insertMember(currentRoomId, name.trim())
                    memberIdMap[norm] = newId
                }
            }

            // 2. Add expenses, matching names to ID
            result.expensesFound.forEach { row ->
                val normPayer = row.payerName.trim().lowercase()
                val payerId = memberIdMap[normPayer] ?: return@forEach

                val splitIds = row.splitPartnerNames.mapNotNull { name ->
                    memberIdMap[name.trim().lowercase()]
                }
                if (splitIds.isEmpty()) return@forEach

                // Avoid duplicate insert by comparing title + amt
                val activeList = activeRoomExpenses.value
                val isDupe = activeList.any {
                    it.title.lowercase() == row.title.lowercase() && Math.abs(it.amount - row.amount) < 0.05
                }
                if (!isDupe) {
                    val exp = Expense(
                        roomId = currentRoomId,
                        title = row.title,
                        amount = row.amount,
                        category = row.category,
                        date = row.date,
                        payerId = payerId,
                        splitMemberIds = splitIds.joinToString(","),
                        notes = row.notes
                    )
                    repository.insertExpense(exp)
                }
            }
        }
    }

    data class CSVExpenseRow(
        val title: String,
        val amount: Double,
        val date: Long,
        val category: String,
        val payerName: String,
        val splitPartnerNames: List<String>,
        val notes: String?
    )

    data class CSVImportResult(
        val membersFound: List<String>,
        val expensesFound: List<CSVExpenseRow>,
        val invalidRows: Int
    )

    private fun escapeCSV(value: String): String {
        var str = value.replace("\"", "\"\"")
        if (str.contains(",") || str.contains("\n") || str.contains("\"")) {
            str = "\"$str\""
        }
        return str
    }

    private fun parseCSVLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (ch == '\"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '\"') {
                    cur.append('\"')
                    i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (ch == ',' && !inQuotes) {
                result.add(cur.toString().trim())
                cur = StringBuilder()
            } else {
                cur.append(ch)
            }
            i++
        }
        result.add(cur.toString().trim())
        return result
    }

    // --- JSON Backup / Full Database System ---

    fun generateFullBackupJSON(): String {
        val root = JSONObject()
        root.put("appVersion", "1.0")
        root.put("backupDate", System.currentTimeMillis())

        viewModelScope.launch {
            // Quick sync load of tables (can load asynchronously using standard coroutine flow collection block)
        }

        // To export reliably in our Jetpack Compose, let's query all values dynamically from repos
        return ""
    }

    fun exportBackupString(roomsList: List<RoomGroup>, membersList: List<Member>, expensesList: List<Expense>, paymentsList: List<SettlementPayment>, categsList: List<CustomCategory>, logsList: List<ActivityLog>): String {
        val root = JSONObject()
        root.put("appVersion", "1.0")
        root.put("appName", "Cleario")
        root.put("backupDate", System.currentTimeMillis())
        root.put("roomCount", roomsList.size)
        root.put("memberCount", membersList.size)
        root.put("expenseCount", expensesList.size)

        // Rooms Array
        val roomsArr = JSONArray()
        roomsList.forEach { r ->
            val obj = JSONObject()
            obj.put("id", r.id)
            obj.put("name", r.name)
            obj.put("budget", r.budget)
            obj.put("createdAt", r.createdAt)
            roomsArr.put(obj)
        }
        root.put("rooms", roomsArr)

        // Members Array
        val membersArr = JSONArray()
        membersList.forEach { m ->
            val obj = JSONObject()
            obj.put("id", m.id)
            obj.put("roomId", m.roomId)
            obj.put("name", m.name)
            obj.put("createdAt", m.createdAt)
            membersArr.put(obj)
        }
        root.put("members", membersArr)

        // Expenses Array
        val expensesArr = JSONArray()
        expensesList.forEach { e ->
            val obj = JSONObject()
            obj.put("id", e.id)
            obj.put("roomId", e.roomId)
            obj.put("title", e.title)
            obj.put("amount", e.amount)
            obj.put("category", e.category)
            obj.put("date", e.date)
            obj.put("payerId", e.payerId)
            obj.put("splitMemberIds", e.splitMemberIds)
            obj.put("notes", e.notes ?: "")
            obj.put("isDeleted", e.isDeleted)
            obj.put("deletedAt", e.deletedAt ?: 0L)
            expensesArr.put(obj)
        }
        root.put("expenses", expensesArr)

        // Settlements Payments Array
        val setsArr = JSONArray()
        paymentsList.forEach { s ->
            val obj = JSONObject()
            obj.put("id", s.id)
            obj.put("roomId", s.roomId)
            obj.put("paidByMemberId", s.paidByMemberId)
            obj.put("paidToMemberId", s.paidToMemberId)
            obj.put("amount", s.amount)
            obj.put("date", s.date)
            obj.put("paymentType", s.paymentType)
            obj.put("notes", s.notes ?: "")
            setsArr.put(obj)
        }
        root.put("settlements", setsArr)

        // Categories Array
        val catsArr = JSONArray()
        categsList.forEach { c ->
            val obj = JSONObject()
            obj.put("id", c.id)
            obj.put("roomId", c.roomId)
            obj.put("name", c.name)
            catsArr.put(obj)
        }
        root.put("categories", catsArr)

        // Logs Array
        val logsArr = JSONArray()
        logsList.forEach { l ->
            val obj = JSONObject()
            obj.put("id", l.id)
            obj.put("roomId", l.roomId)
            obj.put("action", l.action)
            obj.put("details", l.details)
            obj.put("timestamp", l.timestamp)
            logsArr.put(obj)
        }
        root.put("logs", logsArr)

        return root.toString()
    }

    fun restoreBackupImport(backupJson: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        try {
            val root = JSONObject(backupJson)
            val appName = root.optString("appName")
            if (appName != "Cleario" && !root.has("rooms")) {
                onError("Invalid file format. Not a Cleario backup file.")
                return
            }

            viewModelScope.launch {
                // Wipe DB completely
                repository.clearAllData()

                // 1. Rooms
                val roomsArr = root.optJSONArray("rooms") ?: JSONArray()
                for (i in 0 until roomsArr.length()) {
                    val obj = roomsArr.getJSONObject(i)
                    val r = RoomGroup(
                        id = obj.getLong("id"),
                        name = obj.getString("name"),
                        budget = obj.optDouble("budget", 0.0),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                    repository.dao.insertRoom(r)
                }

                // 2. Members
                val membersArr = root.optJSONArray("members") ?: JSONArray()
                for (i in 0 until membersArr.length()) {
                    val obj = membersArr.getJSONObject(i)
                    val m = Member(
                        id = obj.getLong("id"),
                        roomId = obj.getLong("roomId"),
                        name = obj.getString("name"),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                    repository.dao.insertMember(m)
                }

                // 3. Expenses
                val expensesArr = root.optJSONArray("expenses") ?: JSONArray()
                for (i in 0 until expensesArr.length()) {
                    val obj = expensesArr.getJSONObject(i)
                    val e = Expense(
                        id = obj.getLong("id"),
                        roomId = obj.getLong("roomId"),
                        title = obj.getString("title"),
                        amount = obj.getDouble("amount"),
                        category = obj.getString("category"),
                        date = obj.getLong("date"),
                        payerId = obj.getLong("payerId"),
                        splitMemberIds = obj.getString("splitMemberIds"),
                        notes = obj.optString("notes").let { if (it.isEmpty()) null else it },
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedAt = obj.optLong("deletedAt").let { if (it == 0L) null else it }
                    )
                    repository.dao.insertExpense(e)
                }

                // 4. Settlement Payments
                val setsArr = root.optJSONArray("settlements") ?: JSONArray()
                for (i in 0 until setsArr.length()) {
                    val obj = setsArr.getJSONObject(i)
                    val s = SettlementPayment(
                        id = obj.getLong("id"),
                        roomId = obj.getLong("roomId"),
                        paidByMemberId = obj.getLong("paidByMemberId"),
                        paidToMemberId = obj.getLong("paidToMemberId"),
                        amount = obj.getDouble("amount"),
                        date = obj.optLong("date", System.currentTimeMillis()),
                        paymentType = obj.getString("paymentType"),
                        notes = obj.optString("notes").let { if (it.isEmpty()) null else it }
                    )
                    repository.dao.insertSettlementPayment(s)
                }

                // 5. Custom Categories
                val catsArr = root.optJSONArray("categories") ?: JSONArray()
                for (i in 0 until catsArr.length()) {
                    val obj = catsArr.getJSONObject(i)
                    val c = CustomCategory(
                        id = obj.getLong("id"),
                        roomId = obj.getLong("roomId"),
                        name = obj.getString("name")
                    )
                    repository.dao.insertCustomCategory(c)
                }

                // 6. Logs
                val logsArr = root.optJSONArray("logs") ?: JSONArray()
                for (i in 0 until logsArr.length()) {
                    val obj = logsArr.getJSONObject(i)
                    val l = ActivityLog(
                        id = obj.getLong("id"),
                        roomId = obj.getLong("roomId"),
                        action = obj.getString("action"),
                        details = obj.getString("details"),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis())
                    )
                    repository.dao.insertActivityLog(l)
                }

                // Find a fallback selected room
                val allRs = repository.dao.getAllRoomsFlow().firstOrNull() ?: emptyList()
                if (allRs.isNotEmpty()) {
                    selectRoom(allRs.first().id)
                } else {
                    _activeRoomId.value = null
                    sharedPrefs.edit().remove("last_selected_room_id").apply()
                }

                onSuccess()
            }
        } catch (e: Exception) {
            onError("Failed to parse backup file: ${e.message}")
        }
    }

    // --- Utility Methods ---
    private fun isSameDay(t1: Long, t2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = t1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = t2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
               c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun formatDate(timestamp: Long): String {
        return SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(timestamp))
    }
}

class ClearioViewModelFactory(
    private val application: Application,
    private val repository: ClearioRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ClearioViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return ClearioViewModel(application, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
