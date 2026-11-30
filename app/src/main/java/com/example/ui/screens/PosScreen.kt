package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.PaymentMethod
import com.example.data.local.ProductEntity
import com.example.data.local.StoreSettings
import com.example.services.Formatters
import com.example.ui.components.DeterministicQrisMatrix
import com.example.ui.theme.MoneyEmerald
import com.example.ui.theme.MoneyEmeraldBright
import com.example.ui.theme.MoneyEmeraldDeep
import com.example.ui.theme.MoneyEmeraldTint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceLow
import com.example.ui.theme.ObsidianSurfaceMid
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.CartItemUi

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosScreen(
    products: List<ProductEntity>,
    cartItems: List<CartItemUi>,
    settings: StoreSettings,
    todayRevenue: Long,
    onAddToCart: (ProductEntity) -> Unit,
    onDecrementCart: (Long) -> Unit,
    onRemoveCart: (Long) -> Unit,
    onClearCart: () -> Unit,
    onCheckout: (
        discount: Long,
        method: PaymentMethod,
        reference: String,
        cashReceived: Long,
        customerName: String,
        notes: String
    ) -> Unit,
    onOpenAiScanner: () -> Unit,
    onGoToInventory: () -> Unit,
    onLoadStarterCatalog: () -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Semua") }
    var showCheckoutSheet by remember { mutableStateOf(false) }

    val categories = remember(products) {
        listOf("Semua") + products.map { it.category }.distinct().sorted()
    }

    val filteredProducts = remember(products, searchQuery, selectedCategory) {
        products.filter { p ->
            val matchCat = selectedCategory == "Semua" || p.category == selectedCategory
            val q = searchQuery.trim()
            val matchQ = q.isEmpty() ||
                p.name.contains(q, ignoreCase = true) ||
                p.sku.contains(q, ignoreCase = true) ||
                p.barcode.contains(q, ignoreCase = true)
            matchCat && matchQ
        }
    }

    val cartQtyMap = remember(cartItems) {
        cartItems.associate { it.product.id to it.quantity }
    }
    val cartTotalQty = remember(cartItems) { cartItems.sumOf { it.quantity } }
    val cartSubtotal = remember(cartItems) { cartItems.sumOf { it.lineTotal } }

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

            // Minimalist Header + Real-time Revenue Pill + AI Scan CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = settings.storeName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "Omzet Periode: ",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Text(
                            text = Formatters.rupiah(todayRevenue),
                            style = MaterialTheme.typography.labelMedium,
                            color = MoneyEmeraldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(Modifier.width(8.dp))

                Button(
                    onClick = onOpenAiScanner,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("ai_scan_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MoneyEmeraldDeep,
                        contentColor = MoneyEmeraldBright
                    ),
                    border = BorderStroke(1.dp, MoneyEmerald.copy(alpha = 0.6f)),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = "Scan Produk AI",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("AI Scan", style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.height(12.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_search_input"),
                placeholder = { Text("Cari nama produk, SKU, atau barcode...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Clear, contentDescription = "Hapus Pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(Modifier.height(10.dp))

            // Category Filter Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { category ->
                    val selected = category == selectedCategory
                    FilterChip(
                        selected = selected,
                        onClick = { selectedCategory = category },
                        label = { Text(category) },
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
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = 80.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                        border = BorderStroke(1.dp, ObsidianOutline),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Storefront,
                                contentDescription = null,
                                tint = MoneyEmeraldBright,
                                modifier = Modifier.size(44.dp)
                            )
                            Text(
                                text = "Katalog Produk Masih Kosong",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Tambahkan produk UMKM Anda di menu Stok, gunakan AI Scan, atau muat contoh katalog untuk uji coba cepat.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onLoadStarterCatalog,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("load_starter_catalog_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Isi Contoh")
                                }
                                Button(
                                    onClick = onGoToInventory,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald)
                                ) {
                                    Text("Tambah Stok")
                                }
                            }
                        }
                    }
                }
            } else if (filteredProducts.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Tidak ada produk yang cocok dengan pencarian.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextMuted
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 160.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = if (cartTotalQty > 0) 96.dp else 20.dp)
                ) {
                    items(filteredProducts, key = { it.id }) { product ->
                        val qtyInCart = cartQtyMap[product.id] ?: 0
                        PosProductCard(
                            product = product,
                            qtyInCart = qtyInCart,
                            onAdd = { onAddToCart(product) },
                            onDecrement = { onDecrementCart(product.id) }
                        )
                    }
                }
            }
        }

        // Floating Cart Summary Bar
        AnimatedVisibility(
            visible = cartTotalQty > 0,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { showCheckoutSheet = true }
                    .testTag("open_checkout_button"),
                color = MoneyEmerald,
                shape = RoundedCornerShape(18.dp),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(ObsidianBg.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ShoppingBag,
                                contentDescription = "Keranjang",
                                tint = ObsidianBg,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "$cartTotalQty Item di Keranjang",
                                style = MaterialTheme.typography.labelLarge,
                                color = ObsidianBg,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Ketuk untuk bayar & cetak struk",
                                style = MaterialTheme.typography.bodySmall,
                                color = ObsidianBg.copy(alpha = 0.8f)
                            )
                        }
                    }

                    Text(
                        text = Formatters.rupiah(cartSubtotal),
                        style = MaterialTheme.typography.titleMedium,
                        color = ObsidianBg,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showCheckoutSheet && cartItems.isNotEmpty()) {
        CheckoutModalBottomSheet(
            cartItems = cartItems,
            settings = settings,
            onIncrement = { onAddToCart(it) },
            onDecrement = onDecrementCart,
            onRemove = onRemoveCart,
            onClearCart = {
                onClearCart()
                showCheckoutSheet = false
            },
            onConfirmCheckout = { discount, method, ref, cash, cust, notes ->
                showCheckoutSheet = false
                onCheckout(discount, method, ref, cash, cust, notes)
            },
            onDismiss = { showCheckoutSheet = false }
        )
    }
}

@Composable
private fun PosProductCard(
    product: ProductEntity,
    qtyInCart: Int,
    onAdd: () -> Unit,
    onDecrement: () -> Unit
) {
    val isOutOfStock = product.stock <= 0
    val isLowStock = product.stock in 1..product.minStockAlert

    val stockBg = when {
        isOutOfStock -> StatusDangerBg
        isLowStock -> StatusWarningBg
        else -> MoneyEmeraldTint
    }
    val stockColor = when {
        isOutOfStock -> StatusDanger
        isLowStock -> StatusWarning
        else -> MoneyEmeraldBright
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = !isOutOfStock, onClick = onAdd)
            .testTag("product_card_${product.id}"),
        colors = CardDefaults.cardColors(
            containerColor = if (qtyInCart > 0) ObsidianSurfaceMid else ObsidianSurface
        ),
        border = BorderStroke(
            width = if (qtyInCart > 0) 1.5.dp else 1.dp,
            color = if (qtyInCart > 0) MoneyEmerald else ObsidianOutline
        ),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = product.category,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = stockBg
                ) {
                    Text(
                        text = if (isOutOfStock) "Habis" else "${product.stock} ${product.unit}",
                        style = MaterialTheme.typography.labelSmall,
                        color = stockColor,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            Text(
                text = product.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                minLines = 2,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = product.sku,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = Formatters.rupiah(product.sellPrice),
                    style = MaterialTheme.typography.titleSmall,
                    color = MoneyEmeraldBright,
                    fontWeight = FontWeight.Bold
                )

                if (qtyInCart > 0) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onDecrement,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Remove,
                                contentDescription = "Kurangi",
                                tint = TextSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "$qtyInCart",
                            style = MaterialTheme.typography.labelLarge,
                            color = MoneyEmeraldBright
                        )
                        IconButton(
                            onClick = onAdd,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = "Tambah",
                                tint = MoneyEmeraldBright,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckoutModalBottomSheet(
    cartItems: List<CartItemUi>,
    settings: StoreSettings,
    onIncrement: (ProductEntity) -> Unit,
    onDecrement: (Long) -> Unit,
    onRemove: (Long) -> Unit,
    onClearCart: () -> Unit,
    onConfirmCheckout: (
        discount: Long,
        method: PaymentMethod,
        reference: String,
        cashReceived: Long,
        customerName: String,
        notes: String
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var discountInput by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var selectedMethod by remember { mutableStateOf(PaymentMethod.TUNAI) }
    var selectedEwallet by remember { mutableStateOf("GoPay") }
    var paymentRefInput by remember { mutableStateOf("") }
    var cashInput by remember { mutableStateOf("") }

    val subtotal = cartItems.sumOf { it.lineTotal }
    val discount = (discountInput.toLongOrNull() ?: 0L).coerceIn(0L, subtotal)
    val taxable = (subtotal - discount).coerceAtLeast(0L)
    val taxAmount = if (settings.taxRatePercent > 0) (taxable * settings.taxRatePercent) / 100L else 0L
    val grandTotal = taxable + taxAmount
    val cashAmount = cashInput.toLongOrNull() ?: grandTotal
    val changeAmount = (cashAmount - grandTotal).coerceAtLeast(0L)
    val isCashValid = selectedMethod != PaymentMethod.TUNAI || cashAmount >= grandTotal

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ObsidianSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pembayaran & Checkout",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = onClearCart,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Kosongkan")
                }
            }

            // Cart items list
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = ObsidianSurfaceLow,
                border = BorderStroke(1.dp, ObsidianOutline)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    cartItems.forEachIndexed { idx, item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.product.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${Formatters.rupiah(item.product.sellPrice)} x ${item.quantity}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onDecrement(item.product.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Kurangi")
                                }
                                Text(
                                    text = "${item.quantity}",
                                    style = MaterialTheme.typography.labelLarge
                                )
                                IconButton(
                                    onClick = { onIncrement(item.product) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Tambah")
                                }
                                IconButton(
                                    onClick = { onRemove(item.product.id) },
                                    modifier = Modifier.size(40.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.DeleteOutline,
                                        contentDescription = "Hapus",
                                        tint = StatusDanger
                                    )
                                }
                            }
                        }
                        if (idx < cartItems.lastIndex) {
                            HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.5f))
                        }
                    }
                }
            }

            // Discount & Customer
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = discountInput,
                    onValueChange = { discountInput = it.filter(Char::isDigit) },
                    label = { Text("Diskon (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
                OutlinedTextField(
                    value = customerName,
                    onValueChange = { customerName = it },
                    label = { Text("Pelanggan (Opsional)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            // Payment Method Selector
            Text(
                text = "Metode Pembayaran Digital & Tunai",
                style = MaterialTheme.typography.labelLarge
            )
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PaymentMethod.entries) { method ->
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        label = { Text(method.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MoneyEmeraldTint,
                            selectedLabelColor = MoneyEmeraldBright
                        )
                    )
                }
            }

            // Method-specific Interactive Panel
            when (selectedMethod) {
                PaymentMethod.TUNAI -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cashInput,
                            onValueChange = { cashInput = it.filter(Char::isDigit) },
                            label = { Text("Uang Diterima (Kosong = Uang Pas)") },
                            placeholder = { Text(grandTotal.toString()) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val quickAmounts = listOf(
                                "Uang Pas" to grandTotal,
                                "20 rb" to 20_000L,
                                "50 rb" to 50_000L,
                                "100 rb" to 100_000L
                            )
                            items(quickAmounts) { (label, amt) ->
                                OutlinedButton(
                                    onClick = { cashInput = amt.toString() },
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(label)
                                }
                            }
                        }
                        Text(
                            text = if (isCashValid) {
                                "Kembalian: ${Formatters.rupiah(changeAmount)}"
                            } else {
                                "Nominal tunai kurang ${Formatters.rupiah(grandTotal - cashAmount)}"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (isCashValid) MoneyEmeraldBright else StatusDanger,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                PaymentMethod.QRIS -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = ObsidianSurfaceLow,
                        border = BorderStroke(1.dp, StatusInfo.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.QrCode2, contentDescription = null, tint = StatusInfo)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "QRIS Dinamis — ${settings.qrisMerchantName}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = StatusInfo
                                )
                            }
                            DeterministicQrisMatrix(
                                payload = "000201010212|${settings.qrisNmid}|$grandTotal"
                            )
                            Text(
                                text = "NMID: ${settings.qrisNmid} • Nominal: ${Formatters.rupiah(grandTotal)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            OutlinedTextField(
                                value = paymentRefInput,
                                onValueChange = { paymentRefInput = it },
                                label = { Text("ID Referensi / RRN QRIS (Opsional)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                PaymentMethod.EWALLET -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("GoPay", "OVO", "DANA", "ShopeePay").forEach { ew ->
                                FilterChip(
                                    selected = selectedEwallet == ew,
                                    onClick = { selectedEwallet = ew },
                                    label = { Text(ew) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = paymentRefInput,
                            onValueChange = { paymentRefInput = it },
                            label = { Text("Kode Referensi $selectedEwallet") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                }

                PaymentMethod.TRANSFER -> {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurfaceLow,
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Tujuan Transfer: ${settings.bankAccountInfo}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MoneyEmeraldBright
                            )
                            OutlinedTextField(
                                value = paymentRefInput,
                                onValueChange = { paymentRefInput = it },
                                label = { Text("Nomor Referensi Transfer") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )
                        }
                    }
                }

                PaymentMethod.DEBIT -> {
                    OutlinedTextField(
                        value = paymentRefInput,
                        onValueChange = { paymentRefInput = it },
                        label = { Text("Approval Code EDC") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            }

            // Financial Summary Box
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MoneyEmeraldTint,
                border = BorderStroke(1.dp, MoneyEmerald.copy(alpha = 0.4f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SummaryLine("Subtotal", Formatters.rupiah(subtotal))
                    if (discount > 0L) SummaryLine("Diskon", "-${Formatters.rupiah(discount)}")
                    if (taxAmount > 0L) SummaryLine("PPN (${settings.taxRatePercent}%)", Formatters.rupiah(taxAmount))
                    HorizontalDivider(color = MoneyEmerald.copy(alpha = 0.3f), modifier = Modifier.padding(vertical = 4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "TOTAL BAYAR",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = Formatters.rupiah(grandTotal),
                            style = MaterialTheme.typography.titleLarge,
                            color = MoneyEmeraldBright,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val ref = when (selectedMethod) {
                        PaymentMethod.EWALLET -> "$selectedEwallet ${paymentRefInput.trim()}".trim()
                        else -> paymentRefInput.trim()
                    }
                    onConfirmCheckout(
                        discount,
                        selectedMethod,
                        ref,
                        cashAmount,
                        customerName,
                        ""
                    )
                },
                enabled = isCashValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .testTag("confirm_checkout_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald)
            ) {
                Icon(Icons.Rounded.Payments, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Selesaikan Pembayaran",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
