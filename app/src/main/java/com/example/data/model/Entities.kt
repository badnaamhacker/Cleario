package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rooms")
data class RoomGroup(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val budget: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "members")
data class Member(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomId: Long,
    val name: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "expenses")
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomId: Long,
    val title: String,
    val amount: Double,
    val category: String,
    val date: Long,
    val payerId: Long,
    val splitMemberIds: String, // Comma separated list of member IDs, e.g. "1,2,4"
    val notes: String? = null,
    val isDeleted: Boolean = false,
    val deletedAt: Long? = null
)

@Entity(tableName = "expense_edit_histories")
data class ExpenseEditHistory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val expenseId: Long,
    val originalValue: String,
    val updatedValue: String,
    val editedBy: String,
    val editedTime: Long = System.currentTimeMillis()
)

@Entity(tableName = "settlement_payments")
data class SettlementPayment(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomId: Long,
    val paidByMemberId: Long,
    val paidToMemberId: Long,
    val amount: Double,
    val date: Long = System.currentTimeMillis(),
    val paymentType: String, // UPI, Cash, Bank Transfer, Otheres
    val notes: String? = null
)

@Entity(tableName = "custom_categories")
data class CustomCategory(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomId: Long,
    val name: String
)

@Entity(tableName = "activity_logs")
data class ActivityLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomId: Long,
    val action: String, // Expense Added, Expense Edited, Member Added, etc.
    val details: String,
    val timestamp: Long = System.currentTimeMillis()
)
