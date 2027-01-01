package com.example.offline

import androidx.room.Entity
import androidx.room.PrimaryKey

object OfflineEntityTypes {
    const val MEMBER = "MEMBER"
    const val SAVINGS = "SAVINGS"
    const val LOAN = "LOAN"
    const val REPAYMENT = "REPAYMENT"
    const val EXPENSE = "EXPENSE"
    const val AREA = "AREA"
    const val COMMITTEE = "COMMITTEE"
    const val PRODUCT = "PRODUCT"
    const val WELFARE = "WELFARE"
    const val BANK_ACCOUNT = "BANK_ACCOUNT"
    const val BANK_TX = "BANK_TX"
    const val STAFF_SALARY = "STAFF_SALARY"
    const val ADJUSTMENT = "ADJUSTMENT"
    const val SETTINGS = "SETTINGS"
}

object OfflineOpTypes {
    const val CREATE = "CREATE"
    const val UPDATE = "UPDATE"
    const val UPDATE_STATUS = "UPDATE_STATUS"
    const val DELETE = "DELETE"
}

object OfflineSyncStatuses {
    const val PENDING = "PENDING"
    const val SYNCING = "SYNCING"
    const val FAILED = "FAILED"
    const val CONFLICT = "CONFLICT"
}

@Entity(tableName = "pending_operations")
data class PendingOperationEntity(
    @PrimaryKey val operationId: String,
    val transactionId: String,
    val entityType: String,
    val operationType: String,
    val entityId: String,
    val displayTitle: String,
    val amountDelta: Double = 0.0,
    val payloadJson: String,
    val baseUpdatedAtMillis: Long = 0L,
    val syncStatus: String = OfflineSyncStatuses.PENDING,
    val conflictServerJson: String = "",
    val errorMessage: String = "",
    val retryCount: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "offline_snapshots")
data class OfflineSnapshotEntity(
    @PrimaryKey val collectionKey: String,
    val payloadJson: String,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
