package com.example.data.repository

data class CloudSyncStatus(
    val isFirebaseConnected: Boolean,
    val statusLabel: String,
    val detailMessage: String,
    val lastLocalBackupMillis: Long
)

interface CloudSyncRepository {
    fun getSyncStatus(lastLocalBackupMillis: Long): CloudSyncStatus
}

class LocalBackupCloudSyncRepository : CloudSyncRepository {
    override fun getSyncStatus(lastLocalBackupMillis: Long): CloudSyncStatus {
        return CloudSyncStatus(
            isFirebaseConnected = false,
            statusLabel = "Penyimpanan Lokal Aktif (Firebase Nonaktif)",
            detailMessage = "Sinkronisasi cloud real-time dan login Google membutuhkan Firebase Firestore. " +
                "Data Anda tersimpan aman di database Room perangkat dan dapat dicadangkan ke file JSON atau ZIP.",
            lastLocalBackupMillis = lastLocalBackupMillis
        )
    }
}
