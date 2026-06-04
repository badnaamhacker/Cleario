package com.example.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import com.example.data.model.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ClearioDao {

    // --- Rooms ---
    @Query("SELECT * FROM rooms ORDER BY createdAt DESC")
    fun getAllRoomsFlow(): Flow<List<RoomGroup>>

    @Query("SELECT * FROM rooms WHERE id = :roomId")
    suspend fun getRoomById(roomId: Long): RoomGroup?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRoom(room: RoomGroup): Long

    @Update
    suspend fun updateRoom(room: RoomGroup)

    @Delete
    suspend fun deleteRoom(room: RoomGroup)

    @Query("DELETE FROM rooms WHERE id = :roomId")
    suspend fun deleteRoomById(roomId: Long)

    // --- Members ---
    @Query("SELECT * FROM members WHERE roomId = :roomId ORDER BY name ASC")
    fun getMembersByRoomFlow(roomId: Long): Flow<List<Member>>

    @Query("SELECT * FROM members WHERE roomId = :roomId ORDER BY name ASC")
    suspend fun getMembersByRoom(roomId: Long): List<Member>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMember(member: Member): Long

    @Delete
    suspend fun deleteMember(member: Member)

    @Query("DELETE FROM members WHERE id = :memberId")
    suspend fun deleteMemberById(memberId: Long)

    // --- Expenses ---
    @Query("SELECT * FROM expenses WHERE roomId = :roomId")
    fun getExpensesByRoomFlow(roomId: Long): Flow<List<Expense>>

    @Query("SELECT * FROM expenses WHERE roomId = :roomId AND isDeleted = 0")
    suspend fun getActiveExpensesByRoom(roomId: Long): List<Expense>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getExpenseById(id: Long): Expense?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: Expense): Long

    @Update
    suspend fun updateExpense(expense: Expense)

    @Delete
    suspend fun deleteExpense(expense: Expense)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteExpenseById(id: Long)

    // --- Expense Edit History ---
    @Query("SELECT * FROM expense_edit_histories WHERE expenseId = :expenseId ORDER BY editedTime DESC")
    fun getEditHistoriesForExpenseFlow(expenseId: Long): Flow<List<ExpenseEditHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEditHistory(history: ExpenseEditHistory): Long

    @Query("DELETE FROM expense_edit_histories WHERE expenseId = :expenseId")
    suspend fun deleteEditHistoriesForExpense(expenseId: Long)

    // --- Settlement Payments ---
    @Query("SELECT * FROM settlement_payments WHERE roomId = :roomId ORDER BY date DESC")
    fun getSettlementPaymentsFlow(roomId: Long): Flow<List<SettlementPayment>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSettlementPayment(payment: SettlementPayment): Long

    @Query("DELETE FROM settlement_payments WHERE id = :id")
    suspend fun deleteSettlementPaymentById(id: Long)

    // --- Custom Categories ---
    @Query("SELECT * FROM custom_categories WHERE roomId = :roomId ORDER BY name ASC")
    fun getCustomCategoriesFlow(roomId: Long): Flow<List<CustomCategory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCustomCategory(category: CustomCategory): Long

    @Query("DELETE FROM custom_categories WHERE id = :id")
    suspend fun deleteCustomCategory(id: Long)

    // --- Activity Logs ---
    @Query("SELECT * FROM activity_logs WHERE roomId = :roomId ORDER BY timestamp DESC")
    fun getActivityLogsFlow(roomId: Long): Flow<List<ActivityLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(log: ActivityLog): Long

    @Query("DELETE FROM activity_logs WHERE roomId = :roomId")
    suspend fun clearActivityLogs(roomId: Long)

    // --- Composite Operations for Deleting Room Data ---
    @Query("DELETE FROM members WHERE roomId = :roomId")
    suspend fun deleteMembersByRoom(roomId: Long)

    @Query("DELETE FROM expenses WHERE roomId = :roomId")
    suspend fun deleteExpensesByRoom(roomId: Long)

    @Query("DELETE FROM settlement_payments WHERE roomId = :roomId")
    suspend fun deleteSettlementPaymentsByRoom(roomId: Long)

    @Query("DELETE FROM custom_categories WHERE roomId = :roomId")
    suspend fun deleteCustomCategoriesByRoom(roomId: Long)

    @Query("DELETE FROM activity_logs WHERE roomId = :roomId")
    suspend fun deleteActivityLogsByRoom(roomId: Long)

    @Query("DELETE FROM expense_edit_histories WHERE expenseId IN (SELECT id FROM expenses WHERE roomId = :roomId)")
    suspend fun deleteExpenseEditHistoriesByRoom(roomId: Long)
    
    // --- Clear All Database Data ---
    @Query("DELETE FROM rooms")
    suspend fun clearAllRooms()

    @Query("DELETE FROM members")
    suspend fun clearAllMembers()

    @Query("DELETE FROM expenses")
    suspend fun clearAllExpenses()

    @Query("DELETE FROM settlement_payments")
    suspend fun clearAllSettlementPayments()

    @Query("DELETE FROM custom_categories")
    suspend fun clearAllCustomCategories()

    @Query("DELETE FROM activity_logs")
    suspend fun clearAllActivityLogs()

    @Query("DELETE FROM expense_edit_histories")
    suspend fun clearAllExpenseHistories()
}

@Database(
    entities = [
        RoomGroup::class,
        Member::class,
        Expense::class,
        ExpenseEditHistory::class,
        SettlementPayment::class,
        CustomCategory::class,
        ActivityLog::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clearioDao(): ClearioDao
}
