package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kasirku_store_settings"
)

data class StoreSettings(
    val storeName: String = "Toko UMKM Mandiri",
    val storeAddress: String = "Jl. Merdeka No. 18, Indonesia",
    val storePhone: String = "0812-3456-7890",
    val receiptFooter: String = "Terima kasih telah berbelanja!",
    val taxRatePercent: Int = 0,
    val qrisMerchantName: String = "TOKO UMKM MANDIRI",
    val qrisNmid: String = "ID1020030040501",
    val bankAccountInfo: String = "BCA 1234567890 a.n. Toko UMKM",
    val printerAddress: String = "",
    val printerName: String = "",
    val printerPaperWidthMm: Int = 58,
    val lowStockNotificationsEnabled: Boolean = true,
    val lastBackupTimestamp: Long = 0L
)

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val STORE_NAME = stringPreferencesKey("store_name")
        val STORE_ADDRESS = stringPreferencesKey("store_address")
        val STORE_PHONE = stringPreferencesKey("store_phone")
        val RECEIPT_FOOTER = stringPreferencesKey("receipt_footer")
        val TAX_RATE_PERCENT = intPreferencesKey("tax_rate_percent")
        val QRIS_MERCHANT_NAME = stringPreferencesKey("qris_merchant_name")
        val QRIS_NMID = stringPreferencesKey("qris_nmid")
        val BANK_ACCOUNT_INFO = stringPreferencesKey("bank_account_info")
        val PRINTER_ADDRESS = stringPreferencesKey("printer_address")
        val PRINTER_NAME = stringPreferencesKey("printer_name")
        val PRINTER_PAPER_WIDTH = intPreferencesKey("printer_paper_width")
        val LOW_STOCK_NOTIFICATIONS = booleanPreferencesKey("low_stock_notifications")
        val LAST_BACKUP_TS = longPreferencesKey("last_backup_ts")
    }

    val settingsFlow: Flow<StoreSettings> = context.settingsDataStore.data.map { prefs ->
        StoreSettings(
            storeName = prefs[Keys.STORE_NAME] ?: "Toko UMKM Mandiri",
            storeAddress = prefs[Keys.STORE_ADDRESS] ?: "Jl. Merdeka No. 18, Indonesia",
            storePhone = prefs[Keys.STORE_PHONE] ?: "0812-3456-7890",
            receiptFooter = prefs[Keys.RECEIPT_FOOTER] ?: "Terima kasih telah berbelanja!",
            taxRatePercent = prefs[Keys.TAX_RATE_PERCENT] ?: 0,
            qrisMerchantName = prefs[Keys.QRIS_MERCHANT_NAME] ?: "TOKO UMKM MANDIRI",
            qrisNmid = prefs[Keys.QRIS_NMID] ?: "ID1020030040501",
            bankAccountInfo = prefs[Keys.BANK_ACCOUNT_INFO] ?: "BCA 1234567890 a.n. Toko UMKM",
            printerAddress = prefs[Keys.PRINTER_ADDRESS] ?: "",
            printerName = prefs[Keys.PRINTER_NAME] ?: "",
            printerPaperWidthMm = prefs[Keys.PRINTER_PAPER_WIDTH] ?: 58,
            lowStockNotificationsEnabled = prefs[Keys.LOW_STOCK_NOTIFICATIONS] ?: true,
            lastBackupTimestamp = prefs[Keys.LAST_BACKUP_TS] ?: 0L
        )
    }

    suspend fun updateStoreProfile(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        receiptFooter: String,
        taxRatePercent: Int,
        qrisMerchantName: String,
        qrisNmid: String,
        bankAccountInfo: String
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.STORE_NAME] = storeName.trim().ifEmpty { "Toko UMKM Mandiri" }
            prefs[Keys.STORE_ADDRESS] = storeAddress.trim()
            prefs[Keys.STORE_PHONE] = storePhone.trim()
            prefs[Keys.RECEIPT_FOOTER] = receiptFooter.trim()
            prefs[Keys.TAX_RATE_PERCENT] = taxRatePercent.coerceIn(0, 25)
            prefs[Keys.QRIS_MERCHANT_NAME] = qrisMerchantName.trim()
            prefs[Keys.QRIS_NMID] = qrisNmid.trim()
            prefs[Keys.BANK_ACCOUNT_INFO] = bankAccountInfo.trim()
        }
    }

    suspend fun updatePrinterConfig(name: String, address: String, paperWidthMm: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.PRINTER_NAME] = name
            prefs[Keys.PRINTER_ADDRESS] = address
            prefs[Keys.PRINTER_PAPER_WIDTH] = if (paperWidthMm == 80) 80 else 58
        }
    }

    suspend fun setLowStockNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LOW_STOCK_NOTIFICATIONS] = enabled
        }
    }

    suspend fun updateLastBackupTimestamp(timestamp: Long) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_TS] = timestamp
        }
    }
}
