package com.example.offline

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface OfflineDao {

    @Query("SELECT * FROM pending_operations ORDER BY createdAtMillis ASC")
    fun observePendingQueue(): Flow<List<PendingOperationEntity>>

    @Query("SELECT * FROM pending_operations ORDER BY createdAtMillis ASC")
    suspend fun getAllOperationsSync(): List<PendingOperationEntity>

    @Query("SELECT * FROM pending_operations WHERE syncStatus IN ('PENDING', 'FAILED') ORDER BY createdAtMillis ASC")
    suspend fun getQueuedForSync(): List<PendingOperationEntity>

    @Query("SELECT * FROM pending_operations WHERE operationId = :operationId LIMIT 1")
    suspend fun getOperationById(operationId: String): PendingOperationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOperation(operation: PendingOperationEntity)

    @Query(
        "UPDATE pending_operations SET syncStatus = :status, errorMessage = :errorMessage, " +
            "conflictServerJson = :conflictServerJson, retryCount = :retryCount WHERE operationId = :operationId"
    )
    suspend fun updateOperationState(
        operationId: String,
        status: String,
        errorMessage: String,
        conflictServerJson: String,
        retryCount: Int
    )

    @Query("UPDATE pending_operations SET syncStatus = 'PENDING', errorMessage = '' WHERE syncStatus = 'SYNCING'")
    suspend fun resetInFlightSyncingToPending()

    @Query("DELETE FROM pending_operations WHERE operationId = :operationId")
    suspend fun deleteOperation(operationId: String)

    @Query("DELETE FROM pending_operations")
    suspend fun clearAllPendingOperations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshot(snapshot: OfflineSnapshotEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSnapshots(snapshots: List<OfflineSnapshotEntity>)

    @Query("SELECT * FROM offline_snapshots WHERE collectionKey = :key LIMIT 1")
    suspend fun getSnapshot(key: String): OfflineSnapshotEntity?

    @Query("SELECT * FROM offline_snapshots")
    suspend fun getAllSnapshots(): List<OfflineSnapshotEntity>

    @Query("DELETE FROM offline_snapshots")
    suspend fun clearAllSnapshots()
}
