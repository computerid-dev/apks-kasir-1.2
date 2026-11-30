package com.example.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class PaymentMethod(val label: String, val shortCode: String) {
    TUNAI("Tunai", "TUNAI"),
    QRIS("QRIS Dinamis", "QRIS"),
    EWALLET("E-Wallet", "EWALLET"),
    TRANSFER("Transfer Bank", "TRF"),
    DEBIT("Kartu Debit", "EDC");

    companion object {
        fun fromName(name: String): PaymentMethod =
            entries.firstOrNull { it.name == name } ?: TUNAI
    }
}

enum class StockMovementReason(val label: String) {
    INITIAL("Stok Awal"),
    SALE("Penjualan Kasir"),
    RESTOCK("Tambah Stok"),
    ADJUSTMENT("Penyesuaian Opname"),
    VOID_RETURN("Retur Batal Transaksi");

    companion object {
        fun fromName(name: String): StockMovementReason =
            entries.firstOrNull { it.name == name } ?: ADJUSTMENT
    }
}

enum class AnalyticsPeriod(val label: String, val days: Int?) {
    TODAY("Hari Ini", 1),
    WEEK("7 Hari", 7),
    MONTH("30 Hari", 30),
    ALL("Semua", null)
}

@Entity(
    tableName = "products",
    indices = [Index(value = ["sku"], unique = true)]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sku: String,
    val barcode: String = "",
    val name: String,
    val category: String,
    val sellPrice: Long,
    val costPrice: Long,
    val stock: Int,
    val minStockAlert: Int = 5,
    val unit: String = "pcs",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val invoiceNumber: String,
    val timestamp: Long = System.currentTimeMillis(),
    val subtotal: Long,
    val discountAmount: Long = 0L,
    val taxAmount: Long = 0L,
    val totalAmount: Long,
    val totalCost: Long,
    val paymentMethod: String,
    val paymentReference: String = "",
    val cashReceived: Long = 0L,
    val changeAmount: Long = 0L,
    val customerName: String = "",
    val notes: String = "",
    val status: String = "PAID" // PAID or VOID
)

@Entity(
    tableName = "transaction_items",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["transactionId"])]
)
data class TransactionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val transactionId: Long,
    val productId: Long,
    val productName: String,
    val sku: String,
    val quantity: Int,
    val unitPrice: Long,
    val unitCost: Long,
    val lineTotal: Long
)

data class TransactionWithItems(
    @Embedded val transaction: TransactionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "transactionId"
    )
    val items: List<TransactionItemEntity>
)

@Entity(
    tableName = "stock_movements",
    indices = [Index(value = ["productId"]), Index(value = ["timestamp"])]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val productId: Long,
    val productName: String,
    val delta: Int,
    val reason: String,
    val referenceInvoice: String = "",
    val stockAfter: Int,
    val timestamp: Long = System.currentTimeMillis()
)
