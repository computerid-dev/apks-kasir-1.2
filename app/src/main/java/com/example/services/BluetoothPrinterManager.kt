package com.example.services

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.local.PaymentMethod
import com.example.data.local.StoreSettings
import com.example.data.local.TransactionWithItems
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class BluetoothPrinterDevice(
    val name: String,
    val address: String
)

object BluetoothPrinterManager {
    // Standard Bluetooth Serial Port Profile (SPP) UUID for ESC/POS thermal printers
    private val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FD")

    fun requiredPermissions(): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
        } else {
            arrayOf(
                Manifest.permission.BLUETOOTH,
                Manifest.permission.BLUETOOTH_ADMIN
            )
        }
    }

    fun hasBluetoothPermission(context: Context): Boolean {
        return requiredPermissions().all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothAvailable(context: Context): Boolean {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter != null
    }

    fun isBluetoothEnabled(context: Context): Boolean {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter?.isEnabled == true
    }

    @SuppressLint("MissingPermission")
    fun getPairedDevices(context: Context): Result<List<BluetoothPrinterDevice>> = runCatching {
        if (!hasBluetoothPermission(context)) {
            throw SecurityException("Izin Bluetooth belum diberikan.")
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter = manager?.adapter
            ?: throw IllegalStateException("Perangkat tidak mendukung Bluetooth.")
        if (!adapter.isEnabled) {
            throw IllegalStateException("Bluetooth nonaktif. Aktifkan Bluetooth terlebih dahulu.")
        }
        adapter.bondedDevices.orEmpty().map { device ->
            BluetoothPrinterDevice(
                name = device.name?.ifBlank { "Printer Bluetooth" } ?: "Printer Bluetooth",
                address = device.address
            )
        }.sortedBy { it.name }
    }

    fun buildReceiptPreviewText(
        txWithItems: TransactionWithItems,
        settings: StoreSettings
    ): String {
        val cols = if (settings.printerPaperWidthMm >= 80) 44 else 32
        val divider = "-".repeat(cols)
        val eqDivider = "=".repeat(cols)
        val tx = txWithItems.transaction
        val sb = StringBuilder()

        fun center(text: String): String {
            val trimmed = text.take(cols)
            val pad = ((cols - trimmed.length) / 2).coerceAtLeast(0)
            return " ".repeat(pad) + trimmed
        }

        fun leftRight(left: String, right: String): String {
            val r = right.take(cols - 2)
            val maxL = (cols - r.length - 1).coerceAtLeast(1)
            val l = left.take(maxL)
            val spaces = (cols - l.length - r.length).coerceAtLeast(1)
            return l + " ".repeat(spaces) + r
        }

        sb.appendLine(center(settings.storeName.uppercase()))
        if (settings.storeAddress.isNotBlank()) sb.appendLine(center(settings.storeAddress))
        if (settings.storePhone.isNotBlank()) sb.appendLine(center("Telp: ${settings.storePhone}"))
        sb.appendLine(eqDivider)
        sb.appendLine(leftRight("No", tx.invoiceNumber))
        sb.appendLine(leftRight("Tgl", Formatters.dateTime(tx.timestamp)))
        if (tx.customerName.isNotBlank()) sb.appendLine(leftRight("Plg", tx.customerName))
        sb.appendLine(leftRight("Bayar", PaymentMethod.fromName(tx.paymentMethod).label))
        if (tx.status == "VOID") sb.appendLine(center("*** TRANSAKSI DIBATALKAN ***"))
        sb.appendLine(divider)

        txWithItems.items.forEach { item ->
            sb.appendLine(item.productName.take(cols))
            val qtyPrice = "${item.quantity} x ${Formatters.rupiah(item.unitPrice)}"
            val lineTotal = Formatters.rupiah(item.lineTotal)
            sb.appendLine(leftRight("  $qtyPrice", lineTotal))
        }

        sb.appendLine(divider)
        sb.appendLine(leftRight("Subtotal", Formatters.rupiah(tx.subtotal)))
        if (tx.discountAmount > 0L) {
            sb.appendLine(leftRight("Diskon", "-${Formatters.rupiah(tx.discountAmount)}"))
        }
        if (tx.taxAmount > 0L) {
            sb.appendLine(leftRight("PPN", Formatters.rupiah(tx.taxAmount)))
        }
        sb.appendLine(leftRight("TOTAL", Formatters.rupiah(tx.totalAmount)))
        if (tx.paymentMethod == PaymentMethod.TUNAI.name) {
            sb.appendLine(leftRight("Tunai", Formatters.rupiah(tx.cashReceived)))
            sb.appendLine(leftRight("Kembali", Formatters.rupiah(tx.changeAmount)))
        } else if (tx.paymentReference.isNotBlank()) {
            sb.appendLine(leftRight("Ref", tx.paymentReference))
        }
        sb.appendLine(eqDivider)
        if (settings.receiptFooter.isNotBlank()) {
            sb.appendLine(center(settings.receiptFooter))
        }
        sb.appendLine(center("Powered by KasirKu"))
        return sb.toString()
    }

    private fun buildEscPosPayload(
        receiptText: String,
        storeTitle: String
    ): ByteArray {
        val out = ByteArrayOutputStream()
        // Initialize printer (ESC @)
        out.write(byteArrayOf(0x1B, 0x40))
        // Bold ON + Center for store header
        out.write(byteArrayOf(0x1B, 0x61, 0x01))
        out.write(byteArrayOf(0x1B, 0x45, 0x01))
        out.write("${storeTitle.uppercase()}\n".toByteArray(Charsets.US_ASCII))
        // Reset Bold + Align Left
        out.write(byteArrayOf(0x1B, 0x45, 0x00))
        out.write(byteArrayOf(0x1B, 0x61, 0x00))

        // Normalize non-ASCII chars for thermal codepage safety
        val asciiBody = receiptText.replace(Regex("[^\\x20-\\x7E\\n]"), " ")
        out.write(asciiBody.toByteArray(Charsets.US_ASCII))
        out.write("\n\n\n".toByteArray(Charsets.US_ASCII))
        // Partial paper cut (GS V 1) - ignored safely by printers without cutter
        out.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    @SuppressLint("MissingPermission")
    suspend fun printReceipt(
        context: Context,
        printerAddress: String,
        txWithItems: TransactionWithItems,
        settings: StoreSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (printerAddress.isBlank()) {
                throw IllegalStateException("Printer Bluetooth belum dipilih di Pengaturan.")
            }
            if (!hasBluetoothPermission(context)) {
                throw SecurityException("Izin Bluetooth diperlukan untuk mencetak struk.")
            }
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter
                ?: throw IllegalStateException("Adapter Bluetooth tidak tersedia.")
            if (!adapter.isEnabled) {
                throw IllegalStateException("Bluetooth nonaktif. Aktifkan Bluetooth terlebih dahulu.")
            }
            val device: BluetoothDevice = adapter.getRemoteDevice(printerAddress)
            if (adapter.isDiscovering) adapter.cancelDiscovery()

            val receiptText = buildReceiptPreviewText(txWithItems, settings)
            val payload = buildEscPosPayload(receiptText, settings.storeName)

            device.createRfcommSocketToServiceRecord(SPP_UUID).use { socket ->
                socket.connect()
                socket.outputStream.use { stream ->
                    stream.write(payload)
                    stream.flush()
                }
            }
            "Struk ${txWithItems.transaction.invoiceNumber} berhasil dicetak ke ${device.name ?: printerAddress}."
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun printTestPage(
        context: Context,
        printerAddress: String,
        settings: StoreSettings
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            if (printerAddress.isBlank()) {
                throw IllegalStateException("Pilih printer Bluetooth terlebih dahulu.")
            }
            if (!hasBluetoothPermission(context)) {
                throw SecurityException("Izin Bluetooth diperlukan.")
            }
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter = manager?.adapter
                ?: throw IllegalStateException("Bluetooth tidak tersedia.")
            if (!adapter.isEnabled) {
                throw IllegalStateException("Bluetooth nonaktif.")
            }
            val device = adapter.getRemoteDevice(printerAddress)
            if (adapter.isDiscovering) adapter.cancelDiscovery()

            val testBody = buildString {
                appendLine("================================")
                appendLine("       UJI CETAK KASIRKU        ")
                appendLine("================================")
                appendLine("Toko  : ${settings.storeName}")
                appendLine("Lebar : ${settings.printerPaperWidthMm} mm")
                appendLine("Waktu : ${Formatters.dateTime(System.currentTimeMillis())}")
                appendLine("Status: KONEKSI ESC/POS OK")
                appendLine("--------------------------------")
            }
            val payload = buildEscPosPayload(testBody, settings.storeName)
            device.createRfcommSocketToServiceRecord(SPP_UUID).use { socket ->
                socket.connect()
                socket.outputStream.use { stream ->
                    stream.write(payload)
                    stream.flush()
                }
            }
            "Tes cetak berhasil dikirim ke ${device.name ?: printerAddress}."
        }
    }
}
