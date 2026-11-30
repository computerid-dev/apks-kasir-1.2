package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.AnalyticsPeriod
import com.example.data.local.PaymentMethod
import com.example.data.local.TransactionWithItems
import com.example.services.ExportedFileResult
import com.example.services.Formatters
import com.example.ui.components.HourlySalesBarChart
import com.example.ui.components.PaymentDonutChart
import com.example.ui.components.RevenueProfitTrendChart
import com.example.ui.theme.MoneyEmerald
import com.example.ui.theme.MoneyEmeraldBright
import com.example.ui.theme.MoneyEmeraldTint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceLow
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusDangerBg
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.AnalyticsSnapshot

@Composable
fun AnalyticsScreen(
    analytics: AnalyticsSnapshot,
    selectedPeriod: AnalyticsPeriod,
    transactions: List<TransactionWithItems>,
    lastExport: ExportedFileResult?,
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    onExportPdf: () -> Unit,
    onExportExcel: () -> Unit,
    onExportZip: () -> Unit,
    onSaveLastExportToUri: (android.net.Uri) -> Unit,
    onViewReceipt: (TransactionWithItems) -> Unit,
    onVoidTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val createDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) onSaveLastExportToUri(uri)
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Laporan Keuangan & Analitik",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Perhitungan real-time dari transaksi lunas & HPP aktual",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
        }

        // Period Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AnalyticsPeriod.entries) { period ->
                    FilterChip(
                        selected = period == selectedPeriod,
                        onClick = { onSelectPeriod(period) },
                        label = { Text(period.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MoneyEmeraldTint,
                            selectedLabelColor = MoneyEmeraldBright
                        )
                    )
                }
            }
        }

        // Hero Financial Card with subtle generated dark emerald artwork
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, MoneyEmerald.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Image(
                        painter = painterResource(id = R.drawable.img_kasirku_hero_1796000175963),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .matchParentSize()
                            .alpha(0.26f)
                    )
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "LABA BERSIH (${selectedPeriod.label.uppercase()})",
                                style = MaterialTheme.typography.labelSmall,
                                color = MoneyEmeraldBright
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MoneyEmeraldTint
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.TrendingUp,
                                        contentDescription = null,
                                        tint = MoneyEmeraldBright,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "Margin ${String.format("%.1f", analytics.profitMarginPercent)}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MoneyEmeraldBright
                                    )
                                }
                            }
                        }

                        Text(
                            text = Formatters.rupiah(analytics.netProfit),
                            style = MaterialTheme.typography.displaySmall,
                            color = MoneyEmeraldBright,
                            fontWeight = FontWeight.Bold
                        )

                        HorizontalDivider(color = ObsidianOutline.copy(alpha = 0.7f))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            MiniMetric("Omzet Kotor", Formatters.compactRupiah(analytics.grossRevenue))
                            MiniMetric("HPP / Modal", Formatters.compactRupiah(analytics.totalCost))
                            MiniMetric("Transaksi", "${analytics.transactionCount}x")
                        }
                    }
                }
            }
        }

        // Secondary KPIs
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                KpiCard(
                    title = "Rata-rata Order",
                    value = Formatters.rupiah(analytics.averageOrderValue),
                    subtitle = "${analytics.totalItemsSold} item terjual",
                    modifier = Modifier.weight(1f)
                )
                KpiCard(
                    title = "Diskon & PPN",
                    value = Formatters.compactRupiah(analytics.totalDiscount),
                    subtitle = "PPN: ${Formatters.compactRupiah(analytics.totalTax)} • Batal: ${analytics.voidCount}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Export Center (PDF, Excel .xlsx, ZIP)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                border = BorderStroke(1.dp, ObsidianOutline)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, tint = MoneyEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Ekspor Laporan & Arsip Data",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "Hasilkan laporan PDF siap cetak, workbook Excel (.xlsx) multi-sheet, atau paket arsip ZIP lengkap.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportPdf,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_pdf_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("PDF")
                        }
                        OutlinedButton(
                            onClick = onExportExcel,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_excel_button"),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Excel")
                        }
                        Button(
                            onClick = onExportZip,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("export_zip_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("ZIP")
                        }
                    }

                    if (lastExport != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = ObsidianSurfaceLow,
                            border = BorderStroke(1.dp, ObsidianOutline)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = lastExport.displayName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MoneyEmeraldBright,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${(lastExport.sizeBytes / 1024.0).coerceAtLeast(0.1).let { String.format("%.1f", it) }} KB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }
                                TextButton(onClick = { createDocLauncher.launch(lastExport.displayName) }) {
                                    Icon(Icons.Rounded.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Simpan")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Revenue & Profit Trend Chart
        item {
            SectionCard(title = "Tren Omzet & Laba Bersih") {
                RevenueProfitTrendChart(points = analytics.dailyTrend)
            }
        }

        // Payment Methods Donut
        item {
            SectionCard(title = "Distribusi Metode Pembayaran") {
                PaymentDonutChart(items = analytics.paymentBreakdown)
            }
        }

        // Top Selling Products
        item {
            SectionCard(title = "Produk Terlaris") {
                if (analytics.topProducts.isEmpty()) {
                    Text(
                        text = "Belum ada penjualan produk di periode ini.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted
                    )
                } else {
                    val maxRev = analytics.topProducts.maxOf { it.revenue }.coerceAtLeast(1L)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        analytics.topProducts.forEach { prod ->
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${prod.productName} (${prod.qtySold}x)",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = Formatters.rupiah(prod.revenue),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MoneyEmeraldBright
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (prod.revenue.toFloat() / maxRev.toFloat()).coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = MoneyEmerald,
                                    trackColor = ObsidianSurfaceLow
                                )
                            }
                        }
                    }
                }
            }
        }

        // Category Breakdown & Hourly Peak
        item {
            SectionCard(title = "Performa per Jam (Jam Sibuk)") {
                HourlySalesBarChart(buckets = analytics.hourlyBuckets)
            }
        }

        // Transaction History
        item {
            Text(
                text = "Riwayat Transaksi (${transactions.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (transactions.isEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(1.dp, ObsidianOutline),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = "Belum ada transaksi tercatat. Lakukan transaksi di menu Kasir.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextMuted,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        } else {
            items(transactions.take(30), key = { it.transaction.id }) { tw ->
                val tx = tw.transaction
                val isVoid = tx.status == "VOID"
                Card(
                    colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
                    border = BorderStroke(
                        1.dp,
                        if (isVoid) StatusDanger.copy(alpha = 0.4f) else ObsidianOutline
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tx.invoiceNumber,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isVoid) StatusDanger else MoneyEmeraldBright
                                )
                                Text(
                                    text = "${Formatters.dateTime(tx.timestamp)} • ${PaymentMethod.fromName(tx.paymentMethod).label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = Formatters.rupiah(tx.totalAmount),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isVoid) StatusDanger else MaterialTheme.colorScheme.onSurface
                                )
                                if (isVoid) {
                                    Surface(shape = RoundedCornerShape(6.dp), color = StatusDangerBg) {
                                        Text(
                                            text = "DIBATALKAN",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = StatusDanger,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Text(
                            text = tw.items.joinToString { "${it.productName} x${it.quantity}" },
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { onViewReceipt(tw) }) {
                                Icon(Icons.Rounded.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Struk & Cetak")
                            }
                            if (!isVoid) {
                                TextButton(onClick = { onVoidTransaction(tx.id) }) {
                                    Icon(
                                        Icons.Rounded.Cancel,
                                        contentDescription = null,
                                        tint = StatusDanger,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("Void & Retur Stok", color = StatusDanger)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniMetric(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun KpiCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = StatusInfo,
                fontWeight = FontWeight.Bold
            )
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianSurface),
        border = BorderStroke(1.dp, ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            content()
        }
    }
}
