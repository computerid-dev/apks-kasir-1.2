package com.example

import com.example.data.local.PaymentMethod
import com.example.data.local.StoreSettings
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.local.TransactionWithItems
import com.example.services.BluetoothPrinterManager
import com.example.services.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {
    @Test
    fun formatters_rupiah_formatsIndonesianCurrency() {
        assertEquals("Rp 25.000", Formatters.rupiah(25_000L))
        assertEquals("-Rp 5.000", Formatters.rupiah(-5_000L))
    }

    @Test
    fun bluetoothReceiptPreview_containsStoreItemsAndTotals() {
        val tx = TransactionWithItems(
            transaction = TransactionEntity(
                id = 1L,
                invoiceNumber = "INV-20261129-0001",
                timestamp = 1764400000000L,
                subtotal = 36000L,
                discountAmount = 1000L,
                taxAmount = 0L,
                totalAmount = 35000L,
                totalCost = 15000L,
                paymentMethod = PaymentMethod.QRIS.name,
                paymentReference = "QRIS-OK"
            ),
            items = listOf(
                TransactionItemEntity(
                    id = 1L,
                    transactionId = 1L,
                    productId = 1L,
                    productName = "Kopi Susu Gula Aren",
                    sku = "KOP-001",
                    quantity = 2,
                    unitPrice = 18000L,
                    unitCost = 7500L,
                    lineTotal = 36000L
                )
            )
        )
        val preview = BluetoothPrinterManager.buildReceiptPreviewText(
            tx,
            StoreSettings(storeName = "Kopi Nusantara", printerPaperWidthMm = 58)
        )
        assertTrue(preview.contains("KOPI NUSANTARA"))
        assertTrue(preview.contains("INV-20261129-0001"))
        assertTrue(preview.contains("Kopi Susu Gula Aren"))
        assertTrue(preview.contains("Rp 35.000"))
    }
}
