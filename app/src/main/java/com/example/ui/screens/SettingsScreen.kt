package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Store
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.StoreSettings
import com.example.data.repository.CloudSyncStatus
import com.example.services.BluetoothPrinterDevice
import com.example.services.BluetoothPrinterManager
import com.example.services.Formatters
import com.example.services.LowStockNotifier
import com.example.ui.theme.MoneyEmerald
import com.example.ui.theme.MoneyEmeraldBright
import com.example.ui.theme.MoneyEmeraldTint
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceLow
import com.example.ui.theme.StatusInfo
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.StatusWarningBg
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextSecondary

@Composable
fun SettingsScreen(
    settings: StoreSettings,
    cloudStatus: CloudSyncStatus,
    pairedPrinters: List<BluetoothPrinterDevice>,
    onRefreshPrinters: () -> Unit,
    onSelectPrinter: (BluetoothPrinterDevice, Int) -> Unit,
    onChangePaperWidth: (Int) -> Unit,
    onPrintTestPage: () -> Unit,
    onToggleLowStockNotifications: (Boolean) -> Unit,
    onTriggerLowStockTest: () -> Unit,
    onExportZipBackup: () -> Unit,
    onRestoreBackupUri: (android.net.Uri) -> Unit,
    onSaveStoreProfile: (
        storeName: String,
        storeAddress: String,
        storePhone: String,
        receiptFooter: String,
        taxRatePercent: Int,
        qrisMerchantName: String,
        qrisNmid: String,
        bankAccountInfo: String
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var hasBtPerm by remember {
        mutableStateOf(BluetoothPrinterManager.hasBluetoothPermission(context))
    }
    var hasNotifPerm by remember {
        mutableStateOf(LowStockNotifier.hasNotificationPermission(context))
    }

    val btPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasBtPerm = results.values.all { it }
        if (hasBtPerm) onRefreshPrinters()
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
        if (granted) onToggleLowStockNotifications(true)
    }

    val restoreBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onRestoreBackupUri(uri)
    }

    var storeName by remember(settings.storeName) { mutableStateOf(settings.storeName) }
    var storeAddress by remember(settings.storeAddress) { mutableStateOf(settings.storeAddress) }
    var storePhone by remember(settings.storePhone) { mutableStateOf(settings.storePhone) }
    var receiptFooter by remember(settings.receiptFooter) { mutableStateOf(settings.receiptFooter) }
    var taxRate by remember(settings.taxRatePercent) { mutableStateOf(settings.taxRatePercent.toString()) }
    var qrisMerchant by remember(settings.qrisMerchantName) { mutableStateOf(settings.qrisMerchantName) }
    var qrisNmid by remember(settings.qrisNmid) { mutableStateOf(settings.qrisNmid) }
    var bankAccount by remember(settings.bankAccountInfo) { mutableStateOf(settings.bankAccountInfo) }
    var paperWidth by remember(settings.printerPaperWidthMm) { mutableIntStateOf(settings.printerPaperWidthMm) }

    LaunchedEffect(hasBtPerm) {
        if (hasBtPerm && BluetoothPrinterManager.isBluetoothEnabled(context)) {
            onRefreshPrinters()
        }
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
            Text(
                text = "Pengaturan & Perangkat",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // Bluetooth Thermal Printer Card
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
                        Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = StatusInfo)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Printer Struk Bluetooth (ESC/POS)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Text(
                        text = if (settings.printerAddress.isNotBlank()) {
                            "Terpilih: ${settings.printerName} (${settings.printerAddress})"
                        } else {
                            "Belum ada printer dipilih. Pasangkan printer thermal di Bluetooth Android lalu muat daftar perangkat."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.printerAddress.isNotBlank()) MoneyEmeraldBright else TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(58, 80).forEach { mm ->
                            FilterChip(
                                selected = paperWidth == mm,
                                onClick = {
                                    paperWidth = mm
                                    onChangePaperWidth(mm)
                                },
                                label = { Text("Kertas ${mm}mm") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MoneyEmeraldTint,
                                    selectedLabelColor = MoneyEmeraldBright
                                )
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (hasBtPerm) {
                                    onRefreshPrinters()
                                } else {
                                    btPermLauncher.launch(BluetoothPrinterManager.requiredPermissions())
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_printers_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (hasBtPerm) "Muat Printer" else "Izin Bluetooth")
                        }

                        Button(
                            onClick = onPrintTestPage,
                            enabled = settings.printerAddress.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("test_print_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald)
                        ) {
                            Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Uji Cetak")
                        }
                    }

                    if (pairedPrinters.isNotEmpty()) {
                        HorizontalDivider(color = ObsidianOutline)
                        pairedPrinters.forEach { dev ->
                            val isSelected = dev.address == settings.printerAddress
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MoneyEmeraldTint else ObsidianSurfaceLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onSelectPrinter(dev, paperWidth) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(dev.name, style = MaterialTheme.typography.titleSmall)
                                        Text(dev.address, style = MaterialTheme.typography.labelSmall, color = TextMuted)
                                    }
                                    if (isSelected) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Aktif",
                                            tint = MoneyEmeraldBright
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Low-Stock Push Notifications Card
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.NotificationsActive, contentDescription = null, tint = StatusWarning)
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Notifikasi Push Stok Menipis",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (hasNotifPerm) "Izin notifikasi sistem aktif" else "Perlu izin notifikasi (Android 13+)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        Switch(
                            checked = settings.lowStockNotificationsEnabled && hasNotifPerm,
                            onCheckedChange = { wantEnable ->
                                if (wantEnable && !hasNotifPerm && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onToggleLowStockNotifications(wantEnable)
                                }
                            }
                        )
                    }

                    OutlinedButton(
                        onClick = onTriggerLowStockTest,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Periksa & Kirim Peringatan Stok Sekarang")
                    }
                }
            }
        }

        // Cloud Sync & Backup Card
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
                        Icon(Icons.Rounded.CloudOff, contentDescription = null, tint = StatusWarning)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Sinkronisasi Cloud & Backup Data",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = StatusWarningBg,
                        border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = cloudStatus.statusLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = StatusWarning
                            )
                            Text(
                                text = cloudStatus.detailMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    if (cloudStatus.lastLocalBackupMillis > 0L) {
                        Text(
                            text = "Backup lokal terakhir: ${Formatters.dateTime(cloudStatus.lastLocalBackupMillis)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MoneyEmeraldBright
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onExportZipBackup,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald)
                        ) {
                            Icon(Icons.Rounded.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Backup ZIP")
                        }

                        OutlinedButton(
                            onClick = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Restore JSON")
                        }
                    }
                }
            }
        }

        // Store Profile & Digital Payment Config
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
                        Icon(Icons.Rounded.Store, contentDescription = null, tint = MoneyEmerald)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Profil Toko, Pajak & Pembayaran Digital",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("Nama Toko UMKM") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = storeAddress,
                        onValueChange = { storeAddress = it },
                        label = { Text("Alamat Toko (Header Struk)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = storePhone,
                            onValueChange = { storePhone = it },
                            label = { Text("Telepon") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = taxRate,
                            onValueChange = { taxRate = it.filter(Char::isDigit) },
                            label = { Text("PPN (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.6f)
                        )
                    }
                    OutlinedTextField(
                        value = qrisMerchant,
                        onValueChange = { qrisMerchant = it },
                        label = { Text("Nama Merchant QRIS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = qrisNmid,
                        onValueChange = { qrisNmid = it },
                        label = { Text("NMID QRIS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = bankAccount,
                        onValueChange = { bankAccount = it },
                        label = { Text("Info Rekening Transfer Bank") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = receiptFooter,
                        onValueChange = { receiptFooter = it },
                        label = { Text("Footer Struk") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            onSaveStoreProfile(
                                storeName,
                                storeAddress,
                                storePhone,
                                receiptFooter,
                                taxRate.toIntOrNull() ?: 0,
                                qrisMerchant,
                                qrisNmid,
                                bankAccount
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("save_store_settings_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MoneyEmerald)
                    ) {
                        Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Simpan Pengaturan Toko")
                    }
                }
            }
        }
    }
}
