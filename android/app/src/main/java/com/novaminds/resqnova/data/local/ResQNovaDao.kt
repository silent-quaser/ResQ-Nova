package com.novaminds.resqnova.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ResQNovaDao {

    // --- Alert Queue ---
    @Query("SELECT * FROM queued_emergency_alerts ORDER BY createdAtMillis DESC")
    fun observeAllAlerts(): Flow<List<QueuedEmergencyAlert>>

    @Query("SELECT * FROM queued_emergency_alerts WHERE status IN ('pending', 'stored_on_relay', 'forwarded') ORDER BY createdAtMillis ASC")
    suspend fun getRetryableAlerts(): List<QueuedEmergencyAlert>

    @Query("SELECT * FROM queued_emergency_alerts WHERE status IN ('pending', 'stored_on_relay') ORDER BY createdAtMillis ASC")
    suspend fun getUploadCandidates(): List<QueuedEmergencyAlert>

    @Query("SELECT * FROM queued_emergency_alerts WHERE packetId = :packetId LIMIT 1")
    suspend fun getAlertByPacketId(packetId: String): QueuedEmergencyAlert?

    @Query("SELECT COUNT(*) FROM queued_emergency_alerts WHERE status IN ('pending', 'stored_on_relay', 'forwarded')")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAlertIgnore(alert: QueuedEmergencyAlert): Long

    @Query("""
        UPDATE queued_emergency_alerts
        SET status = :status,
            transmissionMode = :mode,
            lastError = :error,
            retryCount = :retryCount,
            nextRetryAtMillis = :nextRetryAtMillis
        WHERE packetId = :packetId
    """)
    suspend fun updateDeliveryProgress(
        packetId: String,
        status: String,
        mode: String,
        error: String?,
        retryCount: Int,
        nextRetryAtMillis: Long
    )

    @Query("""
        UPDATE queued_emergency_alerts
        SET status = 'acknowledged',
            incidentCode = :incidentCode,
            serverAckId = :serverAckId,
            acknowledgedAt = :acknowledgedAt,
            transmissionMode = :mode,
            hopCount = :hopCount,
            lastError = NULL
        WHERE packetId = :packetId
    """)
    suspend fun markAcknowledged(
        packetId: String,
        incidentCode: String?,
        serverAckId: String?,
        acknowledgedAt: String?,
        mode: String,
        hopCount: Int
    )

    @Query("UPDATE queued_emergency_alerts SET status = 'forwarded', transmissionMode = 'nearby_p2p_forwarded', hopCount = :hopCount, relayNodePathCsv = :pathCsv WHERE packetId = :packetId AND status != 'acknowledged'")
    suspend fun markForwarded(packetId: String, hopCount: Int, pathCsv: String)

    @Query("UPDATE queued_emergency_alerts SET status = 'expired', lastError = 'TTL elapsed before delivery' WHERE status IN ('pending', 'stored_on_relay', 'forwarded') AND expiresAtMillis < :nowMillis")
    suspend fun markExpired(nowMillis: Long): Int

    @Query("DELETE FROM queued_emergency_alerts WHERE packetId = :packetId")
    suspend fun deleteAlert(packetId: String)

    // --- Ride History ---
    @Query("SELECT * FROM ride_records ORDER BY startedAtMillis DESC LIMIT 30")
    fun observeRecentRides(): Flow<List<RideRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRide(ride: RideRecord)

    // --- Relay Event Logs ---
    @Query("SELECT * FROM relay_log_entries ORDER BY timestampMillis DESC LIMIT 80")
    fun observeRelayLogs(): Flow<List<RelayLogEntry>>

    @Insert
    suspend fun insertRelayLog(entry: RelayLogEntry)

    @Query("DELETE FROM relay_log_entries")
    suspend fun clearRelayLogs()
}
