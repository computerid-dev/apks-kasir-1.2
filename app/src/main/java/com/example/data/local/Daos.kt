package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY name ASC")
    fun observeAllProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products WHERE stock <= minStockAlert ORDER BY stock ASC, name ASC")
    fun observeLowStockProducts(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products ORDER BY name ASC")
    suspend fun getAllProductsSnapshot(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE sku = :sku LIMIT 1")
    suspend fun getProductBySku(sku: String): ProductEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: ProductEntity): Long

    @Update
    suspend fun updateProduct(product: ProductEntity)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteProductById(id: Long)

    @Query("UPDATE products SET stock = :newStock, updatedAt = :updatedAt WHERE id = :productId")
    suspend fun updateStock(productId: Long, newStock: Int, updatedAt: Long)

    @Query("DELETE FROM products")
    suspend fun clearAll()
}

@Dao
interface StockMovementDao {
    @Query("SELECT * FROM stock_movements ORDER BY timestamp DESC LIMIT 200")
    fun observeRecentMovements(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements ORDER BY timestamp DESC")
    suspend fun getAllMovementsSnapshot(): List<StockMovementEntity>

    @Insert
    suspend fun insertMovement(movement: StockMovementEntity): Long

    @Query("DELETE FROM stock_movements")
    suspend fun clearAll()
}

@Dao
interface TransactionDao {
    @Transaction
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAllTransactionsWithItems(): Flow<List<TransactionWithItems>>

    @Transaction
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllTransactionsWithItemsSnapshot(): List<TransactionWithItems>

    @Transaction
    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionWithItemsById(id: Long): TransactionWithItems?

    @Insert
    suspend fun insertTransaction(transaction: TransactionEntity): Long

    @Insert
    suspend fun insertTransactionItems(items: List<TransactionItemEntity>)

    @Query("UPDATE transactions SET status = :status WHERE id = :transactionId")
    suspend fun updateTransactionStatus(transactionId: Long, status: String)

    @Query("DELETE FROM transactions")
    suspend fun clearAllTransactions()
}

data class CheckoutCartLine(
    val productId: Long,
    val quantity: Int
)

data class CheckoutResultData(
    val transactionWithItems: TransactionWithItems,
    val lowStockAlerts: List<ProductEntity>
)

@Dao
interface PosTransactionRunnerDao {
    @Transaction
    suspend fun executeCheckout(
        productDao: ProductDao,
        transactionDao: TransactionDao,
        movementDao: StockMovementDao,
        invoiceNumber: String,
        lines: List<CheckoutCartLine>,
        discountAmount: Long,
        taxRatePercent: Int,
        paymentMethod: PaymentMethod,
        paymentReference: String,
        cashReceived: Long,
        customerName: String,
        notes: String
    ): CheckoutResultData {
        require(lines.isNotEmpty()) { "Keranjang belanja tidak boleh kosong." }

        val now = System.currentTimeMillis()
        var subtotal = 0L
        var totalCost = 0L
        val resolvedProducts = mutableListOf<Pair<ProductEntity, Int>>()

        for (line in lines) {
            require(line.quantity > 0) { "Jumlah item harus minimal 1." }
            val product = productDao.getProductById(line.productId)
                ?: throw IllegalStateException("Produk ID ${line.productId} tidak ditemukan.")
            if (product.stock < line.quantity) {
                throw IllegalStateException(
                    "Stok ${product.name} tidak mencukupi (tersisa ${product.stock} ${product.unit})."
                )
            }
            subtotal += product.sellPrice * line.quantity
            totalCost += product.costPrice * line.quantity
            resolvedProducts += product to line.quantity
        }

        val clampedDiscount = discountAmount.coerceIn(0L, subtotal)
        val taxableAmount = (subtotal - clampedDiscount).coerceAtLeast(0L)
        val taxAmount = if (taxRatePercent > 0) (taxableAmount * taxRatePercent) / 100L else 0L
        val totalAmount = taxableAmount + taxAmount

        val actualCashReceived = if (paymentMethod == PaymentMethod.TUNAI) cashReceived else totalAmount
        if (paymentMethod == PaymentMethod.TUNAI && actualCashReceived < totalAmount) {
            throw IllegalStateException("Nominal tunai kurang dari total pembayaran.")
        }
        val changeAmount = if (paymentMethod == PaymentMethod.TUNAI) {
            (actualCashReceived - totalAmount).coerceAtLeast(0L)
        } else {
            0L
        }

        val txId = transactionDao.insertTransaction(
            TransactionEntity(
                invoiceNumber = invoiceNumber,
                timestamp = now,
                subtotal = subtotal,
                discountAmount = clampedDiscount,
                taxAmount = taxAmount,
                totalAmount = totalAmount,
                totalCost = totalCost,
                paymentMethod = paymentMethod.name,
                paymentReference = paymentReference.trim(),
                cashReceived = actualCashReceived,
                changeAmount = changeAmount,
                customerName = customerName.trim(),
                notes = notes.trim(),
                status = "PAID"
            )
        )

        val txItems = mutableListOf<TransactionItemEntity>()
        val lowStockAlerts = mutableListOf<ProductEntity>()

        for ((product, qty) in resolvedProducts) {
            val newStock = (product.stock - qty).coerceAtLeast(0)
            productDao.updateStock(product.id, newStock, now)

            txItems += TransactionItemEntity(
                transactionId = txId,
                productId = product.id,
                productName = product.name,
                sku = product.sku,
                quantity = qty,
                unitPrice = product.sellPrice,
                unitCost = product.costPrice,
                lineTotal = product.sellPrice * qty
            )

            movementDao.insertMovement(
                StockMovementEntity(
                    productId = product.id,
                    productName = product.name,
                    delta = -qty,
                    reason = StockMovementReason.SALE.name,
                    referenceInvoice = invoiceNumber,
                    stockAfter = newStock,
                    timestamp = now
                )
            )

            val updatedProduct = product.copy(stock = newStock, updatedAt = now)
            if (newStock <= updatedProduct.minStockAlert) {
                lowStockAlerts += updatedProduct
            }
        }

        transactionDao.insertTransactionItems(txItems)
        val fullTx = transactionDao.getTransactionWithItemsById(txId)
            ?: throw IllegalStateException("Gagal memuat transaksi tersimpan.")

        return CheckoutResultData(
            transactionWithItems = fullTx,
            lowStockAlerts = lowStockAlerts
        )
    }

    @Transaction
    suspend fun voidTransactionAndRestoreStock(
        productDao: ProductDao,
        transactionDao: TransactionDao,
        movementDao: StockMovementDao,
        transactionId: Long
    ) {
        val txWithItems = transactionDao.getTransactionWithItemsById(transactionId)
            ?: throw IllegalStateException("Transaksi tidak ditemukan.")
        if (txWithItems.transaction.status == "VOID") return

        val now = System.currentTimeMillis()
        transactionDao.updateTransactionStatus(transactionId, "VOID")

        for (item in txWithItems.items) {
            val product = productDao.getProductById(item.productId) ?: continue
            val restoredStock = product.stock + item.quantity
            productDao.updateStock(product.id, restoredStock, now)
            movementDao.insertMovement(
                StockMovementEntity(
                    productId = product.id,
                    productName = product.name,
                    delta = item.quantity,
                    reason = StockMovementReason.VOID_RETURN.name,
                    referenceInvoice = txWithItems.transaction.invoiceNumber,
                    stockAfter = restoredStock,
                    timestamp = now
                )
            )
        }
    }
}
