package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AnalyticsPeriod
import com.example.data.local.CheckoutCartLine
import com.example.data.local.KasirKuDatabase
import com.example.data.local.PaymentMethod
import com.example.data.local.ProductEntity
import com.example.data.local.SettingsDataStore
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementReason
import com.example.data.local.StoreSettings
import com.example.data.local.TransactionWithItems
import com.example.data.repository.AiRepository
import com.example.data.repository.AiScanDetection
import com.example.data.repository.CloudSyncRepository
import com.example.data.repository.CloudSyncStatus
import com.example.data.repository.LocalBackupCloudSyncRepository
import com.example.data.repository.PlaceholderAiRepository
import com.example.data.repository.PosRepository
import com.example.services.BluetoothPrinterDevice
import com.example.services.BluetoothPrinterManager
import com.example.services.ExportManager
import com.example.services.ExportedFileResult
import com.example.services.Formatters
import com.example.services.LowStockNotifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

data class CartItemUi(
    val product: ProductEntity,
    val quantity: Int
) {
    val lineTotal: Long get() = product.sellPrice * quantity
}

data class DailyTrendPoint(
    val label: String,
    val revenue: Long,
    val profit: Long
)

data class PaymentBreakdownItem(
    val method: PaymentMethod,
    val totalAmount: Long,
    val count: Int,
    val sharePercent: Float
)

data class TopProductMetric(
    val productName: String,
    val qtySold: Int,
    val revenue: Long,
    val profit: Long
)

data class CategoryMetric(
    val category: String,
    val revenue: Long,
    val sharePercent: Float
)

data class AnalyticsSnapshot(
    val period: AnalyticsPeriod = AnalyticsPeriod.MONTH,
    val transactionCount: Int = 0,
    val voidCount: Int = 0,
    val grossRevenue: Long = 0L,
    val totalCost: Long = 0L,
    val totalDiscount: Long = 0L,
    val totalTax: Long = 0L,
    val netProfit: Long = 0L,
    val profitMarginPercent: Float = 0f,
    val averageOrderValue: Long = 0L,
    val totalItemsSold: Int = 0,
    val dailyTrend: List<DailyTrendPoint> = emptyList(),
    val paymentBreakdown: List<PaymentBreakdownItem> = emptyList(),
    val topProducts: List<TopProductMetric> = emptyList(),
    val categoryMetrics: List<CategoryMetric> = emptyList(),
    val hourlyBuckets: List<Pair<Int, Long>> = emptyList()
)

sealed interface AiScanUiState {
    data object Idle : AiScanUiState
    data object Scanning : AiScanUiState
    data class ResultReady(val detection: AiScanDetection) : AiScanUiState
    data class Error(val message: String) : AiScanUiState
}

class KasirViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val db = KasirKuDatabase.getInstance(appContext)
    private val repository = PosRepository(db)
    private val settingsStore = SettingsDataStore(appContext)
    private val aiRepository: AiRepository = PlaceholderAiRepository()
    private val cloudSyncRepository: CloudSyncRepository = LocalBackupCloudSyncRepository()

    val products: StateFlow<List<ProductEntity>> = repository.productsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        emptyList()
    )

    val lowStockProducts: StateFlow<List<ProductEntity>> = repository.lowStockProductsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        emptyList()
    )

    val transactions: StateFlow<List<TransactionWithItems>> = repository.transactionsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        emptyList()
    )

    val stockMovements: StateFlow<List<StockMovementEntity>> = repository.stockMovementsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        emptyList()
    )

    val settings: StateFlow<StoreSettings> = settingsStore.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        StoreSettings()
    )

    private val _selectedPeriod = MutableStateFlow(AnalyticsPeriod.MONTH)
    val selectedPeriod: StateFlow<AnalyticsPeriod> = _selectedPeriod.asStateFlow()

    val analytics: StateFlow<AnalyticsSnapshot> = combine(
        transactions,
        products,
        _selectedPeriod
    ) { allTx, allProds, period ->
        computeAnalytics(allTx, allProds, period)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        AnalyticsSnapshot()
    )

    val cloudStatus: StateFlow<CloudSyncStatus> = settings.combine(transactions) { s, _ ->
        cloudSyncRepository.getSyncStatus(s.lastBackupTimestamp)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        cloudSyncRepository.getSyncStatus(0L)
    )

    // Cart state (productId -> quantity)
    private val _cartQuantities = MutableStateFlow<Map<Long, Int>>(emptyMap())
    val cartItems: StateFlow<List<CartItemUi>> = combine(products, _cartQuantities) { prods, qtyMap ->
        val prodById = prods.associateBy { it.id }
        qtyMap.mapNotNull { (id, qty) ->
            val product = prodById[id] ?: return@mapNotNull null
            if (qty > 0 && product.stock > 0) {
                CartItemUi(product, qty.coerceAtMost(product.stock))
            } else {
                null
            }
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000L),
        emptyList()
    )

    private val _lastReceipt = MutableStateFlow<TransactionWithItems?>(null)
    val lastReceipt: StateFlow<TransactionWithItems?> = _lastReceipt.asStateFlow()

    private val _aiScanState = MutableStateFlow<AiScanUiState>(AiScanUiState.Idle)
    val aiScanState: StateFlow<AiScanUiState> = _aiScanState.asStateFlow()

    private val _pairedPrinters = MutableStateFlow<List<BluetoothPrinterDevice>>(emptyList())
    val pairedPrinters: StateFlow<List<BluetoothPrinterDevice>> = _pairedPrinters.asStateFlow()

    private val _lastExport = MutableStateFlow<ExportedFileResult?>(null)
    val lastExport: StateFlow<ExportedFileResult?> = _lastExport.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    fun consumeStatusBanner() {
        _statusBanner.value = null
    }

    fun showMessage(message: String) {
        _statusBanner.value = message
    }

    fun setAnalyticsPeriod(period: AnalyticsPeriod) {
        _selectedPeriod.value = period
    }

    fun addToCart(product: ProductEntity) {
        if (product.stock <= 0) {
            _statusBanner.value = "Stok ${product.name} habis."
            return
        }
        val current = _cartQuantities.value.toMutableMap()
        val prev = current[product.id] ?: 0
        if (prev >= product.stock) {
            _statusBanner.value = "Maksimal stok ${product.name} tercapai (${product.stock})."
            return
        }
        current[product.id] = prev + 1
        _cartQuantities.value = current
    }

    fun decrementFromCart(productId: Long) {
        val current = _cartQuantities.value.toMutableMap()
        val prev = current[productId] ?: return
        if (prev <= 1) current.remove(productId) else current[productId] = prev - 1
        _cartQuantities.value = current
    }

    fun removeFromCart(productId: Long) {
        val current = _cartQuantities.value.toMutableMap()
        current.remove(productId)
        _cartQuantities.value = current
    }

    fun clearCart() {
        _cartQuantities.value = emptyMap()
    }

    fun dismissLastReceipt() {
        _lastReceipt.value = null
    }

    fun viewReceipt(tx: TransactionWithItems) {
        _lastReceipt.value = tx
    }

    fun checkout(
        discountAmount: Long,
        paymentMethod: PaymentMethod,
        paymentReference: String,
        cashReceived: Long,
        customerName: String,
        notes: String
    ) {
        val currentCart = cartItems.value
        if (currentCart.isEmpty()) {
            _statusBanner.value = "Keranjang belanja masih kosong."
            return
        }
        val taxRate = settings.value.taxRatePercent
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.checkout(
                lines = currentCart.map { CheckoutCartLine(it.product.id, it.quantity) },
                discountAmount = discountAmount,
                taxRatePercent = taxRate,
                paymentMethod = paymentMethod,
                paymentReference = paymentReference,
                cashReceived = cashReceived,
                customerName = customerName,
                notes = notes
            )
            _isBusy.value = false
            result.onSuccess { checkoutData ->
                _cartQuantities.value = emptyMap()
                _lastReceipt.value = checkoutData.transactionWithItems
                if (checkoutData.lowStockAlerts.isNotEmpty() && settings.value.lowStockNotificationsEnabled) {
                    val sent = LowStockNotifier.notifyLowStock(appContext, checkoutData.lowStockAlerts)
                    if (!sent) {
                        _statusBanner.value = "Peringatan: ${checkoutData.lowStockAlerts.size} produk mencapai batas stok minimum."
                    }
                }
            }.onFailure { err ->
                _statusBanner.value = err.message ?: "Gagal memproses transaksi."
            }
        }
    }

    fun voidTransaction(transactionId: Long) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.voidTransaction(transactionId)
            _isBusy.value = false
            res.onSuccess {
                _statusBanner.value = "Transaksi dibatalkan & stok dikembalikan otomatis."
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal membatalkan transaksi."
            }
        }
    }

    fun addProduct(
        sku: String,
        barcode: String,
        name: String,
        category: String,
        sellPrice: Long,
        costPrice: Long,
        stock: Int,
        minStockAlert: Int,
        unit: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.addProduct(
                sku, barcode, name, category, sellPrice, costPrice, stock, minStockAlert, unit
            )
            _isBusy.value = false
            res.onSuccess {
                _statusBanner.value = "Produk '$name' berhasil disimpan."
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal menambah produk."
            }
        }
    }

    fun updateProduct(product: ProductEntity) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.updateProduct(product)
            _isBusy.value = false
            res.onSuccess {
                _statusBanner.value = "Produk '${product.name}' diperbarui."
                checkAndNotifyLowStock(product)
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal memperbarui produk."
            }
        }
    }

    fun adjustStock(productId: Long, delta: Int, reason: StockMovementReason) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adjustStock(productId, delta, reason)
            _isBusy.value = false
            res.onSuccess { updated ->
                _statusBanner.value = "Stok ${updated.name} diperbarui menjadi ${updated.stock} ${updated.unit}."
                checkAndNotifyLowStock(updated)
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal menyesuaikan stok."
            }
        }
    }

    fun deleteProduct(productId: Long) {
        viewModelScope.launch {
            repository.deleteProduct(productId).onSuccess {
                _statusBanner.value = "Produk dihapus."
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal menghapus produk."
            }
        }
    }

    fun loadStarterCatalog() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.loadStarterUmkmCatalog().onSuccess { count ->
                _statusBanner.value = if (count > 0) {
                    "$count produk contoh UMKM ditambahkan."
                } else {
                    "Katalog sudah memiliki produk."
                }
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal memuat produk."
            }
            _isBusy.value = false
        }
    }

    private fun checkAndNotifyLowStock(product: ProductEntity) {
        if (product.stock <= product.minStockAlert && settings.value.lowStockNotificationsEnabled) {
            LowStockNotifier.notifyLowStock(appContext, listOf(product))
        }
    }

    fun triggerLowStockNotificationCheck() {
        val low = lowStockProducts.value
        if (low.isEmpty()) {
            _statusBanner.value = "Semua stok produk dalam kondisi aman."
        } else {
            val sent = LowStockNotifier.notifyLowStock(appContext, low)
            _statusBanner.value = if (sent) {
                "Notifikasi dikirim untuk ${low.size} produk stok menipis."
            } else {
                "Izin notifikasi belum aktif. Aktifkan izin notifikasi untuk menerima push alert."
            }
        }
    }

    // AI Product Scanning
    fun resetAiScanState() {
        _aiScanState.value = AiScanUiState.Idle
    }

    fun scanProductBitmap(bitmap: Bitmap) {
        viewModelScope.launch {
            _aiScanState.value = AiScanUiState.Scanning
            val res = aiRepository.scanProductImage(bitmap, products.value)
            res.onSuccess { detection ->
                _aiScanState.value = AiScanUiState.ResultReady(detection)
            }.onFailure { err ->
                _aiScanState.value = AiScanUiState.Error(err.message ?: "Gagal memindai gambar.")
            }
        }
    }

    // Store & Settings
    fun updateStoreProfile(
        storeName: String,
        storeAddress: String,
        storePhone: String,
        receiptFooter: String,
        taxRatePercent: Int,
        qrisMerchantName: String,
        qrisNmid: String,
        bankAccountInfo: String
    ) {
        viewModelScope.launch {
            settingsStore.updateStoreProfile(
                storeName, storeAddress, storePhone, receiptFooter,
                taxRatePercent, qrisMerchantName, qrisNmid, bankAccountInfo
            )
            _statusBanner.value = "Pengaturan toko & pembayaran digital disimpan."
        }
    }

    fun setLowStockNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsStore.setLowStockNotificationsEnabled(enabled)
        }
    }

    // Bluetooth Printer
    fun refreshPairedPrinters() {
        BluetoothPrinterManager.getPairedDevices(appContext)
            .onSuccess { devices ->
                _pairedPrinters.value = devices
                if (devices.isEmpty()) {
                    _statusBanner.value = "Tidak ada printer Bluetooth terpasang. Pasangkan printer di Pengaturan Android terlebih dahulu."
                }
            }
            .onFailure { err ->
                _statusBanner.value = err.message ?: "Gagal membaca perangkat Bluetooth."
            }
    }

    fun selectPrinter(device: BluetoothPrinterDevice, paperWidthMm: Int) {
        viewModelScope.launch {
            settingsStore.updatePrinterConfig(device.name, device.address, paperWidthMm)
            _statusBanner.value = "Printer dipilih: ${device.name} (${paperWidthMm}mm)."
        }
    }

    fun setPrinterPaperWidth(paperWidthMm: Int) {
        viewModelScope.launch {
            val s = settings.value
            settingsStore.updatePrinterConfig(s.printerName, s.printerAddress, paperWidthMm)
        }
    }

    fun printReceiptToBluetooth(txWithItems: TransactionWithItems) {
        val s = settings.value
        viewModelScope.launch {
            _isBusy.value = true
            val res = BluetoothPrinterManager.printReceipt(appContext, s.printerAddress, txWithItems, s)
            _isBusy.value = false
            res.onSuccess { _statusBanner.value = it }
                .onFailure { _statusBanner.value = it.message ?: "Gagal mencetak struk Bluetooth." }
        }
    }

    fun printBluetoothTestPage() {
        val s = settings.value
        viewModelScope.launch {
            _isBusy.value = true
            val res = BluetoothPrinterManager.printTestPage(appContext, s.printerAddress, s)
            _isBusy.value = false
            res.onSuccess { _statusBanner.value = it }
                .onFailure { _statusBanner.value = it.message ?: "Gagal uji cetak printer." }
        }
    }

    // Exports (PDF, Excel .xlsx, ZIP, Receipt PDF, Cloud Local Backup)
    fun exportFinancialPdf(andShare: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            val (prods, txs, _) = repository.getSnapshotForExport()
            val res = ExportManager.exportFinancialPdf(appContext, settings.value, prods, txs)
            _isBusy.value = false
            res.onSuccess { exported ->
                _lastExport.value = exported
                _statusBanner.value = "PDF dibuat: ${exported.displayName}"
                if (andShare) ExportManager.shareExportedFile(appContext, exported)
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal mengekspor PDF."
            }
        }
    }

    fun exportExcelXlsx(andShare: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            val (prods, txs, movs) = repository.getSnapshotForExport()
            val res = ExportManager.exportExcelXlsx(appContext, settings.value, prods, txs, movs)
            _isBusy.value = false
            res.onSuccess { exported ->
                _lastExport.value = exported
                _statusBanner.value = "Excel (.xlsx) dibuat: ${exported.displayName}"
                if (andShare) ExportManager.shareExportedFile(appContext, exported)
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal mengekspor Excel."
            }
        }
    }

    fun exportCompleteZip(andShare: Boolean = true) {
        viewModelScope.launch {
            _isBusy.value = true
            val (prods, txs, movs) = repository.getSnapshotForExport()
            val backupJson = repository.exportBackupJson()
            val res = ExportManager.exportCompleteZipBundle(
                appContext, settings.value, prods, txs, movs, backupJson
            )
            _isBusy.value = false
            res.onSuccess { exported ->
                _lastExport.value = exported
                settingsStore.updateLastBackupTimestamp(System.currentTimeMillis())
                _statusBanner.value = "Arsip ZIP dibuat (PDF + Excel + Backup): ${exported.displayName}"
                if (andShare) ExportManager.shareExportedFile(appContext, exported)
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal membuat arsip ZIP."
            }
        }
    }

    fun exportReceiptPdf(txWithItems: TransactionWithItems) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = ExportManager.exportReceiptPdf(appContext, settings.value, txWithItems)
            _isBusy.value = false
            res.onSuccess { exported ->
                _lastExport.value = exported
                ExportManager.shareExportedFile(appContext, exported)
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal mengekspor struk PDF."
            }
        }
    }

    fun saveLastExportToUri(uri: Uri) {
        val exported = _lastExport.value ?: return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                appContext.contentResolver.openOutputStream(uri)?.use { out ->
                    exported.file.inputStream().use { input -> input.copyTo(out) }
                } ?: throw IllegalStateException("Tidak dapat menulis ke lokasi terpilih.")
            }.onSuccess {
                _statusBanner.value = "Berhasil disimpan ke penyimpanan perangkat."
            }.onFailure {
                _statusBanner.value = it.message ?: "Gagal menyimpan file."
            }
        }
    }

    fun restoreFromBackupUri(uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val json = withContext(Dispatchers.IO) {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }
            if (json.isNullOrBlank()) {
                _isBusy.value = false
                _statusBanner.value = "File backup kosong atau tidak terbaca."
                return@launch
            }
            repository.restoreBackupJson(json).onSuccess { (prodCount, txCount) ->
                _statusBanner.value = "Restore berhasil: $prodCount produk & $txCount transaksi dipulihkan."
            }.onFailure {
                _statusBanner.value = it.message ?: "Format file backup tidak valid."
            }
            _isBusy.value = false
        }
    }

    private fun computeAnalytics(
        allTransactions: List<TransactionWithItems>,
        allProducts: List<ProductEntity>,
        period: AnalyticsPeriod
    ): AnalyticsSnapshot {
        val now = System.currentTimeMillis()
        val cutoffMillis = period.days?.let { days ->
            val cal = Calendar.getInstance()
            cal.timeInMillis = now
            if (days == 1) {
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            } else {
                cal.add(Calendar.DAY_OF_YEAR, -(days - 1))
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
            }
            cal.timeInMillis
        } ?: 0L

        val periodTx = allTransactions.filter { it.transaction.timestamp >= cutoffMillis }
        val paidTx = periodTx.filter { it.transaction.status == "PAID" }
        val voidCount = periodTx.count { it.transaction.status == "VOID" }

        val grossRevenue = paidTx.sumOf { it.transaction.totalAmount }
        val totalCost = paidTx.sumOf { it.transaction.totalCost }
        val totalDiscount = paidTx.sumOf { it.transaction.discountAmount }
        val totalTax = paidTx.sumOf { it.transaction.taxAmount }
        val netProfit = grossRevenue - totalTax - totalCost
        val marginPct = if (grossRevenue > 0L) ((netProfit.toFloat() / grossRevenue.toFloat()) * 100f) else 0f
        val aov = if (paidTx.isNotEmpty()) grossRevenue / paidTx.size else 0L
        val totalItemsSold = paidTx.sumOf { tw -> tw.items.sumOf { it.quantity } }

        // Daily trend (group by shortDate sorted ascending)
        val dailyTrend = paidTx
            .groupBy { Formatters.shortDate(it.transaction.timestamp) to (it.transaction.timestamp / 86_400_000L) }
            .entries
            .sortedBy { it.key.second }
            .takeLast(14)
            .map { (key, list) ->
                val rev = list.sumOf { it.transaction.totalAmount }
                val prof = list.sumOf { it.transaction.totalAmount - it.transaction.taxAmount - it.transaction.totalCost }
                DailyTrendPoint(label = key.first, revenue = rev, profit = prof)
            }

        // Payment breakdown
        val paymentBreakdown = PaymentMethod.entries.mapNotNull { method ->
            val matching = paidTx.filter { it.transaction.paymentMethod == method.name }
            if (matching.isEmpty()) null
            else {
                val amt = matching.sumOf { it.transaction.totalAmount }
                val pct = if (grossRevenue > 0L) (amt.toFloat() / grossRevenue.toFloat()) * 100f else 0f
                PaymentBreakdownItem(method, amt, matching.size, pct)
            }
        }.sortedByDescending { it.totalAmount }

        // Top products
        val topProducts = paidTx
            .flatMap { it.items }
            .groupBy { it.productName }
            .map { (name, items) ->
                val qty = items.sumOf { it.quantity }
                val rev = items.sumOf { it.lineTotal }
                val prof = items.sumOf { it.lineTotal - (it.unitCost * it.quantity) }
                TopProductMetric(name, qty, rev, prof)
            }
            .sortedByDescending { it.revenue }
            .take(5)

        // Category breakdown
        val categoryByProductId = allProducts.associate { it.id to it.category }
        val categoryTotals = mutableMapOf<String, Long>()
        paidTx.flatMap { it.items }.forEach { item ->
            val cat = categoryByProductId[item.productId] ?: "Lainnya"
            categoryTotals[cat] = (categoryTotals[cat] ?: 0L) + item.lineTotal
        }
        val catSum = categoryTotals.values.sum().coerceAtLeast(1L)
        val categoryMetrics = categoryTotals.entries
            .sortedByDescending { it.value }
            .map { (cat, rev) ->
                CategoryMetric(cat, rev, (rev.toFloat() / catSum.toFloat()) * 100f)
            }

        // Hourly buckets (08..22 or active hours)
        val cal = Calendar.getInstance()
        val hourMap = mutableMapOf<Int, Long>()
        paidTx.forEach { tw ->
            cal.timeInMillis = tw.transaction.timestamp
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            hourMap[hour] = (hourMap[hour] ?: 0L) + tw.transaction.totalAmount
        }
        val hourlyBuckets = (0..23).filter { hourMap.containsKey(it) || it in 8..21 }
            .map { it to (hourMap[it] ?: 0L) }

        return AnalyticsSnapshot(
            period = period,
            transactionCount = paidTx.size,
            voidCount = voidCount,
            grossRevenue = grossRevenue,
            totalCost = totalCost,
            totalDiscount = totalDiscount,
            totalTax = totalTax,
            netProfit = netProfit,
            profitMarginPercent = marginPct,
            averageOrderValue = aov,
            totalItemsSold = totalItemsSold,
            dailyTrend = dailyTrend,
            paymentBreakdown = paymentBreakdown,
            topProducts = topProducts,
            categoryMetrics = categoryMetrics,
            hourlyBuckets = hourlyBuckets
        )
    }
}
