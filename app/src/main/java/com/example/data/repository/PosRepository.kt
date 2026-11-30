package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.local.CheckoutCartLine
import com.example.data.local.CheckoutResultData
import com.example.data.local.KasirKuDatabase
import com.example.data.local.PaymentMethod
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementReason
import com.example.data.local.TransactionEntity
import com.example.data.local.TransactionItemEntity
import com.example.data.local.TransactionWithItems
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class PosRepository(private val db: KasirKuDatabase) {
    private val productDao = db.productDao()
    private val transactionDao = db.transactionDao()
    private val movementDao = db.stockMovementDao()
    private val runnerDao = db.posTransactionRunnerDao()

    val productsFlow: Flow<List<ProductEntity>> = productDao.observeAllProducts()
    val lowStockProductsFlow: Flow<List<ProductEntity>> = productDao.observeLowStockProducts()
    val transactionsFlow: Flow<List<TransactionWithItems>> = transactionDao.observeAllTransactionsWithItems()
    val stockMovementsFlow: Flow<List<StockMovementEntity>> = movementDao.observeRecentMovements()

    suspend fun addProduct(
        sku: String,
        barcode: String,
        name: String,
        category: String,
        sellPrice: Long,
        costPrice: Long,
        stock: Int,
        minStockAlert: Int,
        unit: String
    ): Result<Long> = runCatching {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "Nama produk wajib diisi." }
        val cleanSku = sku.trim().uppercase(Locale.ROOT).ifEmpty {
            "SKU-${System.currentTimeMillis().toString().takeLast(6)}"
        }
        require(sellPrice >= 0L) { "Harga jual tidak valid." }
        require(costPrice >= 0L) { "Harga modal (HPP) tidak valid." }
        require(stock >= 0) { "Stok awal minimal 0." }

        val now = System.currentTimeMillis()
        db.withTransaction {
            val id = productDao.insertProduct(
                ProductEntity(
                    sku = cleanSku,
                    barcode = barcode.trim(),
                    name = cleanName,
                    category = category.trim().ifEmpty { "Umum" },
                    sellPrice = sellPrice,
                    costPrice = costPrice,
                    stock = stock,
                    minStockAlert = minStockAlert.coerceAtLeast(0),
                    unit = unit.trim().ifEmpty { "pcs" },
                    updatedAt = now
                )
            )
            movementDao.insertMovement(
                StockMovementEntity(
                    productId = id,
                    productName = cleanName,
                    delta = stock,
                    reason = StockMovementReason.INITIAL.name,
                    stockAfter = stock,
                    timestamp = now
                )
            )
            id
        }
    }

    suspend fun updateProduct(product: ProductEntity): Result<Unit> = runCatching {
        require(product.name.trim().isNotEmpty()) { "Nama produk wajib diisi." }
        val existing = productDao.getProductById(product.id)
            ?: throw IllegalStateException("Produk tidak ditemukan.")
        val now = System.currentTimeMillis()
        db.withTransaction {
            productDao.updateProduct(product.copy(updatedAt = now))
            val delta = product.stock - existing.stock
            if (delta != 0) {
                movementDao.insertMovement(
                    StockMovementEntity(
                        productId = product.id,
                        productName = product.name,
                        delta = delta,
                        reason = StockMovementReason.ADJUSTMENT.name,
                        stockAfter = product.stock,
                        timestamp = now
                    )
                )
            }
        }
    }

    suspend fun adjustStock(
        productId: Long,
        delta: Int,
        reason: StockMovementReason
    ): Result<ProductEntity> = runCatching {
        require(delta != 0) { "Perubahan stok tidak boleh 0." }
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = productDao.getProductById(productId)
                ?: throw IllegalStateException("Produk tidak ditemukan.")
            val nextStock = (existing.stock + delta).coerceAtLeast(0)
            val actualDelta = nextStock - existing.stock
            productDao.updateStock(productId, nextStock, now)
            movementDao.insertMovement(
                StockMovementEntity(
                    productId = existing.id,
                    productName = existing.name,
                    delta = actualDelta,
                    reason = reason.name,
                    stockAfter = nextStock,
                    timestamp = now
                )
            )
            existing.copy(stock = nextStock, updatedAt = now)
        }
    }

    suspend fun deleteProduct(productId: Long): Result<Unit> = runCatching {
        productDao.deleteProductById(productId)
    }

    suspend fun checkout(
        lines: List<CheckoutCartLine>,
        discountAmount: Long,
        taxRatePercent: Int,
        paymentMethod: PaymentMethod,
        paymentReference: String,
        cashReceived: Long,
        customerName: String,
        notes: String
    ): Result<CheckoutResultData> = runCatching {
        val datePart = SimpleDateFormat("yyyyMMdd", Locale.ROOT).format(Date())
        val suffix = (System.currentTimeMillis() % 10000L).toString().padStart(4, '0')
        val invoice = "INV-$datePart-$suffix"
        runnerDao.executeCheckout(
            productDao = productDao,
            transactionDao = transactionDao,
            movementDao = movementDao,
            invoiceNumber = invoice,
            lines = lines,
            discountAmount = discountAmount,
            taxRatePercent = taxRatePercent,
            paymentMethod = paymentMethod,
            paymentReference = paymentReference,
            cashReceived = cashReceived,
            customerName = customerName,
            notes = notes
        )
    }

    suspend fun voidTransaction(transactionId: Long): Result<Unit> = runCatching {
        runnerDao.voidTransactionAndRestoreStock(
            productDao = productDao,
            transactionDao = transactionDao,
            movementDao = movementDao,
            transactionId = transactionId
        )
    }

    suspend fun loadStarterUmkmCatalog(): Result<Int> = runCatching {
        val existing = productDao.getAllProductsSnapshot()
        if (existing.isNotEmpty()) return@runCatching 0
        val starter = listOf(
            ProductEntity(sku = "KOP-001", barcode = "8991001001", name = "Kopi Susu Gula Aren", category = "Minuman", sellPrice = 18000, costPrice = 7500, stock = 32, minStockAlert = 8, unit = "cup"),
            ProductEntity(sku = "TEH-002", barcode = "8991001002", name = "Matcha Latte Dingin", category = "Minuman", sellPrice = 22000, costPrice = 9500, stock = 18, minStockAlert = 5, unit = "cup"),
            ProductEntity(sku = "SNK-003", barcode = "8991001003", name = "Croissant Butter", category = "Makanan", sellPrice = 20000, costPrice = 9000, stock = 14, minStockAlert = 5, unit = "pcs"),
            ProductEntity(sku = "SNK-004", barcode = "8991001004", name = "Roti Bakar Cokelat Keju", category = "Makanan", sellPrice = 17000, costPrice = 7000, stock = 4, minStockAlert = 5, unit = "porsi"),
            ProductEntity(sku = "BTL-005", barcode = "8991001005", name = "Air Mineral 600ml", category = "Minuman", sellPrice = 5000, costPrice = 2200, stock = 48, minStockAlert = 12, unit = "botol")
        )
        val now = System.currentTimeMillis()
        db.withTransaction {
            starter.forEach { prod ->
                val id = productDao.insertProduct(prod.copy(updatedAt = now))
                movementDao.insertMovement(
                    StockMovementEntity(
                        productId = id,
                        productName = prod.name,
                        delta = prod.stock,
                        reason = StockMovementReason.INITIAL.name,
                        stockAfter = prod.stock,
                        timestamp = now
                    )
                )
            }
        }
        starter.size
    }

    suspend fun getSnapshotForExport(): Triple<List<ProductEntity>, List<TransactionWithItems>, List<StockMovementEntity>> {
        val products = productDao.getAllProductsSnapshot()
        val transactions = transactionDao.getAllTransactionsWithItemsSnapshot()
        val movements = movementDao.getAllMovementsSnapshot()
        return Triple(products, transactions, movements)
    }

    suspend fun exportBackupJson(): String {
        val (products, transactions, movements) = getSnapshotForExport()
        val root = JSONObject()
        root.put("app", "KasirKu")
        root.put("schemaVersion", 1)
        root.put("exportedAt", System.currentTimeMillis())

        val prodArr = JSONArray()
        products.forEach { p ->
            prodArr.put(JSONObject().apply {
                put("id", p.id)
                put("sku", p.sku)
                put("barcode", p.barcode)
                put("name", p.name)
                put("category", p.category)
                put("sellPrice", p.sellPrice)
                put("costPrice", p.costPrice)
                put("stock", p.stock)
                put("minStockAlert", p.minStockAlert)
                put("unit", p.unit)
                put("updatedAt", p.updatedAt)
            })
        }
        root.put("products", prodArr)

        val txArr = JSONArray()
        transactions.forEach { tw ->
            val t = tw.transaction
            val itemsArr = JSONArray()
            tw.items.forEach { it ->
                itemsArr.put(JSONObject().apply {
                    put("productId", it.productId)
                    put("productName", it.productName)
                    put("sku", it.sku)
                    put("quantity", it.quantity)
                    put("unitPrice", it.unitPrice)
                    put("unitCost", it.unitCost)
                    put("lineTotal", it.lineTotal)
                })
            }
            txArr.put(JSONObject().apply {
                put("invoiceNumber", t.invoiceNumber)
                put("timestamp", t.timestamp)
                put("subtotal", t.subtotal)
                put("discountAmount", t.discountAmount)
                put("taxAmount", t.taxAmount)
                put("totalAmount", t.totalAmount)
                put("totalCost", t.totalCost)
                put("paymentMethod", t.paymentMethod)
                put("paymentReference", t.paymentReference)
                put("cashReceived", t.cashReceived)
                put("changeAmount", t.changeAmount)
                put("customerName", t.customerName)
                put("notes", t.notes)
                put("status", t.status)
                put("items", itemsArr)
            })
        }
        root.put("transactions", txArr)

        val movArr = JSONArray()
        movements.forEach { m ->
            movArr.put(JSONObject().apply {
                put("productId", m.productId)
                put("productName", m.productName)
                put("delta", m.delta)
                put("reason", m.reason)
                put("referenceInvoice", m.referenceInvoice)
                put("stockAfter", m.stockAfter)
                put("timestamp", m.timestamp)
            })
        }
        root.put("stockMovements", movArr)
        return root.toString(2)
    }

    suspend fun restoreBackupJson(jsonString: String): Result<Pair<Int, Int>> = runCatching {
        val root = JSONObject(jsonString)
        val prodArr = root.optJSONArray("products") ?: JSONArray()
        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        val movArr = root.optJSONArray("stockMovements") ?: JSONArray()

        db.withTransaction {
            transactionDao.clearAllTransactions()
            movementDao.clearAll()
            productDao.clearAll()

            val oldIdToNewId = mutableMapOf<Long, Long>()
            for (i in 0 until prodArr.length()) {
                val obj = prodArr.getJSONObject(i)
                val oldId = obj.optLong("id", 0L)
                val newId = productDao.insertProduct(
                    ProductEntity(
                        sku = obj.getString("sku"),
                        barcode = obj.optString("barcode", ""),
                        name = obj.getString("name"),
                        category = obj.optString("category", "Umum"),
                        sellPrice = obj.getLong("sellPrice"),
                        costPrice = obj.optLong("costPrice"),
                        stock = obj.getInt("stock"),
                        minStockAlert = obj.optInt("minStockAlert", 5),
                        unit = obj.optString("unit", "pcs"),
                        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis())
                    )
                )
                if (oldId != 0L) oldIdToNewId[oldId] = newId
            }

            for (i in 0 until txArr.length()) {
                val obj = txArr.getJSONObject(i)
                val txId = transactionDao.insertTransaction(
                    TransactionEntity(
                        invoiceNumber = obj.getString("invoiceNumber"),
                        timestamp = obj.getLong("timestamp"),
                        subtotal = obj.getLong("subtotal"),
                        discountAmount = obj.optLong("discountAmount", 0L),
                        taxAmount = obj.optLong("taxAmount", 0L),
                        totalAmount = obj.getLong("totalAmount"),
                        totalCost = obj.getLong("totalCost"),
                        paymentMethod = obj.getString("paymentMethod"),
                        paymentReference = obj.optString("paymentReference", ""),
                        cashReceived = obj.optLong("cashReceived", 0L),
                        changeAmount = obj.optLong("changeAmount", 0L),
                        customerName = obj.optString("customerName", ""),
                        notes = obj.optString("notes", ""),
                        status = obj.optString("status", "PAID")
                    )
                )
                val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                val items = (0 until itemsArr.length()).map { j ->
                    val itemObj = itemsArr.getJSONObject(j)
                    val oldProdId = itemObj.optLong("productId", 0L)
                    TransactionItemEntity(
                        transactionId = txId,
                        productId = oldIdToNewId[oldProdId] ?: oldProdId,
                        productName = itemObj.getString("productName"),
                        sku = itemObj.optString("sku", ""),
                        quantity = itemObj.getInt("quantity"),
                        unitPrice = itemObj.getLong("unitPrice"),
                        unitCost = itemObj.optLong("unitCost"),
                        lineTotal = itemObj.getLong("lineTotal")
                    )
                }
                if (items.isNotEmpty()) transactionDao.insertTransactionItems(items)
            }

            for (i in 0 until movArr.length()) {
                val obj = movArr.getJSONObject(i)
                val oldProdId = obj.optLong("productId", 0L)
                movementDao.insertMovement(
                    StockMovementEntity(
                        productId = oldIdToNewId[oldProdId] ?: oldProdId,
                        productName = obj.getString("productName"),
                        delta = obj.getInt("delta"),
                        reason = obj.getString("reason"),
                        referenceInvoice = obj.optString("referenceInvoice", ""),
                        stockAfter = obj.getInt("stockAfter"),
                        timestamp = obj.getLong("timestamp")
                    )
                )
            }
            prodArr.length() to txArr.length()
        }
    }
}
