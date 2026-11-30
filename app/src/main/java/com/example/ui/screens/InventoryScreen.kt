package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.ProductEntity
import com.example.data.local.StockMovementEntity
import com.example.data.local.StockMovementReason
import com.example.services.Formatters
import com.example.ui.theme.MoneyEmerald
import com.example.ui.theme.MoneyEmeraldBright
import com.example.ui.theme.MoneyEmeraldTint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceLow
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerBg
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun InventoryScreen(
    products: List<ProductEntity>,
    lowStockProducts: List<ProductEntity>,
    movements: List<StockMovementEntity>,
    onAddProduct: (
        sku: String,
        barcode: String,
        name: String,
        category: String,
        sellPrice: Long,
        costPrice: Long,
        stock: Int,
        minStockAlert: Int,
        unit: String
    ) -> Unit,
    onUpdateProduct: (ProductEntity) -> Unit,
    onAdjustStock: (Long, Int, StockMovementReason) -> Unit,
    onDeleteProduct: (Long) -> Unit,
    onSendLowStockNotification: () -> Unit,
    onLoadStarterCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableIntStateOf(0) } // 0 = Produk, 1 = Mutasi
    var stockFilter by remember { mutableStateOf("Semua") }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var restockTarget by remember { mutableStateOf<ProductEntity?>(null) }

    val totalAssetValue = remember(products) { products.sumOf { it.costPrice * it.stock } }
    val filteredProducts = remember(products, stockFilter) {
        when (stockFilter) {
            "Menipis" -> products.filter { it.stock in 1..it.minStockAlert }
            "Habis" -> products.filter { it.stock <= 0 }
            else -> products
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(Modifier.height(12.dp))

            Text(
                text = "Manajemen Stok Otomatis",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${products.size} SKU • Nilai Aset Modal: ${Formatters.rupiah(totalAssetValue)}",
                style = MaterialTheme.typography.bodySmall,
                color = MoneyEmeraldBright
            )

            Spacer(Modifier.height(12.dp))

            // Low-stock Alert Banner
            if (lowStockProducts.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = StatusWarningBg,
                    border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = StatusWarning
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "${lowStockProducts.size} Produk Stok Menipis / Habis",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StatusWarning
                                )
                                Text(
                                    text = lowStockProducts.take(2).joinToString { "${it.name} (${it.stock})" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(
                            onClick = onSendLowStockNotification,
                            modifier = Modifier.testTag("trigger_low_stock_notif_button")
                        ) {
                            Icon(
                                Icons.Rounded.NotificationsActive,
                                contentDescription = "Kirim Notifikasi",
                                tint = StatusWarning,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Notif", color = StatusWarning)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }

            TabRow(
                selectedTabIndex = activeTab,
                containerColor = ObsidianSurface,
                contentColor = MoneyEmeraldBright
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Daftar Produk (${products.size})") },
                    icon = { Icon(Icons.Rounded.Inventory2, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Mutasi Stok (${movements.size})") },
                    icon = { Icon(Icons.Rounded.History, contentDescription = null, modifier = Modifier.size(18.dp)) }
                )
            }

            Spacer(Modifier.height(10.dp))

            if (activeTab == 0) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("Semua", "Menipis", "Habis")) { filter ->
                        FilterChip(
                            selected = stockFilter == filter,
                            onClick = { stockFilter = filter },
                            label = { Text(filter) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MoneyEmeraldTint,
                                selectedLabelColor = MoneyEmeraldBright
                            )
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (products.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Belum ada produk di inventaris.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                            OutlinedButton(onClick = onLoadStarterCatalog) {
                                Text("Muat 5 Produk Contoh UMKM")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(filteredProducts, key = { it.id }) { prod ->
                            InventoryProductCard(
                                product = prod,
                                onRestock = { restockTarget = prod },
                                onEdit = { editingProduct = prod },
                                onDelete = { onDeleteProduct(prod.id) }
                            )
                        }
                    }
                }
            } else {
                if (movements.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Riwayat mutasi stok otomatis akan muncul di sini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextMuted
                        )
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 88.dp)
                    ) {
                        items(movements, key = { it.id }) { mov ->
                            val isPositive = mov.delta >= 0
                            Card(
                                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                                border = BorderStroke(1.dp, ObsidianOutline),
                                shape = RoundedCornerShape(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = mov.productName,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${StockMovementReason.fromName(mov.reason).label}" +
                                                if (mov.referenceInvoice.isNotBlank()) " • ${mov.referenceInvoice}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary
                                        )
                                        Text(
                                            text = Formatters.dateTime(mov.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextMuted
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (isPositive) "+${mov.delta}" else "${mov.delta}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isPositive) MoneyEmeraldBright else StatusDanger
                                        )
                                        Text(
                                            text = "Sisa: ${mov.stockAfter}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        FloatingActionButton(
            onClick = { showAddDialog = true },
            containerColor = MoneyEmerald,
            contentColor = ObsidianBg,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .testTag("add_product_fab")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Tambah Produk Baru")
        }
    }

    if (showAddDialog) {
        ProductEditorDialog(
            initial = null,
            onDismiss = { showAddDialog = false },
            onSave = { sku, barcode, name, category, sell, cost, stock, minAlert, unit ->
                showAddDialog = false
                onAddProduct(sku, barcode, name, category, sell, cost, stock, minAlert, unit)
            }
        )
    }

    editingProduct?.let { prod ->
        ProductEditorDialog(
            initial = prod,
            onDismiss = { editingProduct = null },
            onSave = { sku, barcode, name, category, sell, cost, stock, minAlert, unit ->
                editingProduct = null
                onUpdateProduct(
                    prod.copy(
                        sku = sku,
                        barcode = barcode,
                        name = name,
                        category = category,
                        sellPrice = sell,
                        costPrice = cost,
                        stock = stock,
                        minStockAlert = minAlert,
                        unit = unit
                    )
                )
            }
        )
    }

    restockTarget?.let { prod ->
        RestockDialog(
            product = prod,
            onDismiss = { restockTarget = null },
            onConfirm = { delta, reason ->
                restockTarget = null
                onAdjustStock(prod.id, delta, reason)
            }
        )
    }
}

@Composable
private fun InventoryProductCard(
    product: ProductEntity,
    onRestock: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isOut = product.stock <= 0
    val isLow = product.stock in 1..product.minStockAlert
    val statusColor = when {
        isOut -> StatusDanger
        isLow -> StatusWarning
        else -> MoneyEmeraldBright
    }
    val statusBg = when {
        isOut -> StatusDangerBg
        isLow -> StatusWarningBg
        else -> MoneyEmeraldTint
    }
    val profitUnit = product.sellPrice - product.costPrice

    Card(
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = product.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${product.sku} • ${product.category}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusBg
                ) {
                    Text(
                        text = "${product.stock} ${product.unit}",
                        style = MaterialTheme.typography.labelMedium,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Jual: ${Formatters.rupiah(product.sellPrice)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MoneyEmeraldBright
                )
                Text(
                    text = "HPP: ${Formatters.rupiah(product.costPrice)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Text(
                    text = "Laba: ${Formatters.rupiah(profitUnit)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimaryColorHelper()
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onRestock,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 44.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Sesuaikan Stok")
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(44.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit Produk")
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus Produk",
                        tint = StatusDanger
                    )
                }
            }
        }
    }
}

@Composable
private fun TextPrimaryColorHelper() = MaterialTheme.colorScheme.onSurface

@Composable
private fun RestockDialog(
    product: ProductEntity,
    onDismiss: () -> Unit,
    onConfirm: (Int, StockMovementReason) -> Unit
) {
    var qtyInput by remember { mutableStateOf("10") }
    var isAdd by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text("Sesuaikan Stok: ${product.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Stok saat ini: ${product.stock} ${product.unit}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = isAdd,
                        onClick = { isAdd = true },
                        label = { Text("+ Restock") }
                    )
                    FilterChip(
                        selected = !isAdd,
                        onClick = { isAdd = false },
                        label = { Text("- Kurangi Opname") }
                    )
                }
                OutlinedTextField(
                    value = qtyInput,
                    onValueChange = { qtyInput = it.filter(Char::isDigit) },
                    label = { Text("Jumlah (${product.unit})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = qtyInput.toIntOrNull() ?: 0
                    if (qty > 0) {
                        val delta = if (isAdd) qty else -qty
                        val reason = if (isAdd) StockMovementReason.RESTOCK else StockMovementReason.ADJUSTMENT
                        onConfirm(delta, reason)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald)
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun ProductEditorDialog(
    initial: ProductEntity?,
    onDismiss: () -> Unit,
    onSave: (
        sku: String,
        barcode: String,
        name: String,
        category: String,
        sellPrice: Long,
        costPrice: Long,
        stock: Int,
        minStockAlert: Int,
        unit: String
    ) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var sku by remember { mutableStateOf(initial?.sku ?: "") }
    var barcode by remember { mutableStateOf(initial?.barcode ?: "") }
    var category by remember { mutableStateOf(initial?.category ?: "Umum") }
    var sellPrice by remember { mutableStateOf(initial?.sellPrice?.toString() ?: "") }
    var costPrice by remember { mutableStateOf(initial?.costPrice?.toString() ?: "") }
    var stock by remember { mutableStateOf(initial?.stock?.toString() ?: "10") }
    var minAlert by remember { mutableStateOf(initial?.minStockAlert?.toString() ?: "5") }
    var unit by remember { mutableStateOf(initial?.unit ?: "pcs") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianSurface,
        title = { Text(if (initial == null) "Tambah Produk Baru" else "Edit Produk") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nama Produk*") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text("SKU (Auto jika kosong)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Kategori") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sellPrice,
                        onValueChange = { sellPrice = it.filter(Char::isDigit) },
                        label = { Text("Harga Jual (Rp)*") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_sell_price_input")
                    )
                    OutlinedTextField(
                        value = costPrice,
                        onValueChange = { costPrice = it.filter(Char::isDigit) },
                        label = { Text("Modal / HPP (Rp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = stock,
                        onValueChange = { stock = it.filter(Char::isDigit) },
                        label = { Text("Stok") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = minAlert,
                        onValueChange = { minAlert = it.filter(Char::isDigit) },
                        label = { Text("Min. Alert") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = barcode,
                    onValueChange = { barcode = it },
                    label = { Text("Barcode (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val sell = sellPrice.toLongOrNull() ?: 0L
                    val cost = costPrice.toLongOrNull() ?: 0L
                    val st = stock.toIntOrNull() ?: 0
                    val min = minAlert.toIntOrNull() ?: 5
                    onSave(sku, barcode, name, category, sell, cost, st, min, unit)
                },
                enabled = name.isNotBlank() && sellPrice.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald),
                modifier = Modifier.testTag("save_product_button")
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}
