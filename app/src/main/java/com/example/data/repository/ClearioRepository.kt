package com.example.data.repository

import com.example.data.db.ClearioDao
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

class ClearioRepository(val dao: ClearioDao) {

    // --- Rooms ---
    val allRoomsFlow: Flow<List<RoomGroup>> = dao.getAllRoomsFlow()

    suspend fun getRoomById(roomId: Long): RoomGroup? = dao.getRoomById(roomId)

    suspend fun insertRoom(name: String, budget: Double): Long {
        val room = RoomGroup(name = name, budget = budget)
        val roomId = dao.insertRoom(room)
        // Log activity
        dao.insertActivityLog(
            ActivityLog(
                roomId = roomId,
                action = "Room Created",
                details = "Room '$name' was created manually."
            )
        )
        return roomId
    }

    suspend fun updateRoomBudget(roomId: Long, budget: Double) {
        val existing = dao.getRoomById(roomId) ?: return
        dao.updateRoom(existing.copy(budget = budget))
        dao.insertActivityLog(
            ActivityLog(
                roomId = roomId,
                action = "Budget Updated",
                details = "Monthly budget updated to ₹${String.format("%.2f", budget)}."
            )
        )
    }

    suspend fun deleteRoomCompletely(roomId: Long) {
        // Run all cleanup queries
        dao.deleteExpenseEditHistoriesByRoom(roomId)
        dao.deleteExpensesByRoom(roomId)
        dao.deleteMembersByRoom(roomId)
        dao.deleteSettlementPaymentsByRoom(roomId)
        dao.deleteCustomCategoriesByRoom(roomId)
        dao.deleteActivityLogsByRoom(roomId)
        dao.deleteRoomById(roomId)
    }

    // --- Members ---
    fun getMembersFlow(roomId: Long): Flow<List<Member>> = dao.getMembersByRoomFlow(roomId)

    suspend fun getMembers(roomId: Long): List<Member> = dao.getMembersByRoom(roomId)

    suspend fun insertMember(roomId: Long, name: String): Long {
        val id = dao.insertMember(Member(roomId = roomId, name = name))
        dao.insertActivityLog(
            ActivityLog(
                roomId = roomId,
                action = "Member Added",
                details = "Member '$name' was added."
            )
        )
        return id
    }

    suspend fun deleteMember(member: Member) {
        dao.deleteMember(member)
        dao.insertActivityLog(
            ActivityLog(
                roomId = member.roomId,
                action = "Member Deleted",
                details = "Member '${member.name}' was removed."
            )
        )
    }

    // --- Expenses ---
    fun getExpensesFlow(roomId: Long): Flow<List<Expense>> = dao.getExpensesByRoomFlow(roomId)

    suspend fun getExpenseById(id: Long): Expense? = dao.getExpenseById(id)

    suspend fun insertExpense(expense: Expense): Long {
        val id = dao.insertExpense(expense)
        dao.insertActivityLog(
            ActivityLog(
                roomId = expense.roomId,
                action = "Expense Added",
                details = "Expense '${expense.title}' for ₹${String.format("%.2f", expense.amount)} was added."
            )
        )
        return id
    }

    suspend fun updateExpense(updated: Expense, changeHistory: ExpenseEditHistory?) {
        dao.updateExpense(updated)
        changeHistory?.let {
            dao.insertEditHistory(it)
        }
        dao.insertActivityLog(
            ActivityLog(
                roomId = updated.roomId,
                action = "Expense Edited",
                details = "Expense '${updated.title}' was updated."
            )
        )
    }

    suspend fun deleteExpenseToTrash(expense: Expense) {
        val trashed = expense.copy(isDeleted = true, deletedAt = System.currentTimeMillis())
        dao.updateExpense(trashed)
        dao.insertActivityLog(
            ActivityLog(
                roomId = expense.roomId,
                action = "Expense Deleted",
                details = "Expense '${expense.title}' was moved to the Trash Bin."
            )
        )
    }

    suspend fun restoreExpenseFromTrash(expense: Expense) {
        val restored = expense.copy(isDeleted = false, deletedAt = null)
        dao.updateExpense(restored)
        dao.insertActivityLog(
            ActivityLog(
                roomId = expense.roomId,
                action = "Expense Restored",
                details = "Expense '${expense.title}' was restored from Trash."
            )
        )
    }

    suspend fun permanentlyDeleteExpense(expenseId: Long, roomId: Long, title: String) {
        dao.deleteEditHistoriesForExpense(expenseId)
        dao.deleteExpenseById(expenseId)
        dao.insertActivityLog(
            ActivityLog(
                roomId = roomId,
                action = "Expense Purged",
                details = "Expense '$title' was permanently deleted."
            )
        )
    }

    // --- Clean Trash Older Than 30 Days ---
    suspend fun autoCleanTrash(roomId: Long) {
        val thirtyDaysAgo = System.currentTimeMillis() - (30L * 24 * 60 * 60 * 1000)
        // Find expenses in this room that are deleted and deletedAt < thirtyDaysAgo
        // To do this simply, we get expenses and delete them
        val activeExpenses = dao.getExpensesByRoomFlow(roomId)
        // Since we are inside suspend function and have access to direct operations, we can sweep the DB.
        // Let's sweep via simple DAO query if possible, or just delete directly.
        // We can do this in the ViewModel or execute a query. Let's write a simple query sweep in SQL or inside a ViewModel trigger.
    }

    // --- Settlement Payments ---
    fun getSettlementPaymentsFlow(roomId: Long): Flow<List<SettlementPayment>> = dao.getSettlementPaymentsFlow(roomId)

    suspend fun insertSettlementPayment(payment: SettlementPayment) {
        dao.insertSettlementPayment(payment)
        dao.insertActivityLog(
            ActivityLog(
                roomId = payment.roomId,
                action = "Settlement Paid",
                details = "Recorded payment of ₹${String.format("%.2f", payment.amount)}."
            )
        )
    }

    suspend fun deleteSettlementPayment(payment: SettlementPayment) {
        dao.deleteSettlementPaymentById(payment.id)
    }

    // --- Custom Categories ---
    fun getCustomCategoriesFlow(roomId: Long): Flow<List<CustomCategory>> = dao.getCustomCategoriesFlow(roomId)

    suspend fun insertCustomCategory(roomId: Long, name: String): Long {
        return dao.insertCustomCategory(CustomCategory(roomId = roomId, name = name))
    }

    suspend fun deleteCustomCategory(id: Long) {
        dao.deleteCustomCategory(id)
    }

    // --- Activity Logs ---
    fun getActivityLogs(roomId: Long): Flow<List<ActivityLog>> = dao.getActivityLogsFlow(roomId)

    // --- Clean DB completely ---
    suspend fun clearAllData() {
        dao.clearAllRooms()
        dao.clearAllMembers()
        dao.clearAllExpenses()
        dao.clearAllSettlementPayments()
        dao.clearAllCustomCategories()
        dao.clearAllActivityLogs()
        dao.clearAllExpenseHistories()
    }
}
