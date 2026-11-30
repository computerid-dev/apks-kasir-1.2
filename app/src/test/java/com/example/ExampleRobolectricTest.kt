package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.CheckoutCartLine
import com.example.data.local.KasirKuDatabase
import com.example.data.local.PaymentMethod
import com.example.data.local.StoreSettings
import com.example.data.repository.PosRepository
import com.example.services.BluetoothPrinterManager
import com.example.services.ExportManager
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read string from context matches KasirKu`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("KasirKu", appName)
    }

    @Test
    fun `checkout deducts stock, triggers low stock alert, and exports valid pdf xlsx zip`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, KasirKuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val repo = PosRepository(db)
            val prodId = repo.addProduct(
                sku = "KOP-101",
                barcode = "8990001",
                name = "Kopi Tubruk",
                category = "Minuman",
                sellPrice = 15000L,
                costPrice = 6000L,
                stock = 6,
                minStockAlert = 5,
                unit = "cup"
            ).getOrThrow()

            val checkoutRes = repo.checkout(
                lines = listOf(CheckoutCartLine(prodId, 2)),
                discountAmount = 0L,
                taxRatePercent = 10,
                paymentMethod = PaymentMethod.QRIS,
                paymentReference = "QRIS-991",
                cashReceived = 0L,
                customerName = "Budi",
                notes = ""
            ).getOrThrow()

            assertEquals(33000L, checkoutRes.transactionWithItems.transaction.totalAmount)
            assertEquals(1, checkoutRes.lowStockAlerts.size)
            assertEquals(4, checkoutRes.lowStockAlerts.first().stock)

            val settings = StoreSettings(storeName = "Warung Kopi Nusantara")
            val receiptPreview = BluetoothPrinterManager.buildReceiptPreviewText(
                checkoutRes.transactionWithItems,
                settings
            )
            assertTrue(receiptPreview.contains("WARUNG KOPI NUSANTARA"))
            assertTrue(receiptPreview.contains("Kopi Tubruk"))

            val (prods, txs, movs) = repo.getSnapshotForExport()
            val backupJson = repo.exportBackupJson()

            val zipRes = ExportManager.exportCompleteZipBundle(
                context = context,
                settings = settings,
                products = prods,
                transactions = txs,
                movements = movs,
                backupJson = backupJson
            ).getOrThrow()

            assertTrue(zipRes.file.exists())
            assertTrue(zipRes.sizeBytes > 0L)
            ZipFile(zipRes.file).use { zf ->
                val entries = zf.entries().toList().map { it.name }
                assertTrue(entries.any { it.endsWith(".pdf") })
                assertTrue(entries.any { it.endsWith(".xlsx") })
                assertTrue(entries.contains("kasirku_backup.json"))
            }
        } finally {
            db.close()
        }
    }
}
