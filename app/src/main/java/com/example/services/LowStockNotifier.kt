package com.example.services

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.ProductEntity

object LowStockNotifier {
    const val CHANNEL_ID = "kasirku_low_stock_alerts"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.channel_low_stock_name),
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = context.getString(R.string.channel_low_stock_desc)
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun notifyLowStock(context: Context, products: List<ProductEntity>): Boolean {
        if (products.isEmpty()) return false
        ensureChannel(context)
        if (!hasNotificationPermission(context)) return false

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            2001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val outOfStockCount = products.count { it.stock <= 0 }
        val title = when {
            outOfStockCount > 0 -> "Stok Habis & Menipis (${products.size} Produk)"
            products.size == 1 -> "Stok Menipis: ${products.first().name}"
            else -> "Peringatan Stok Menipis (${products.size} Produk)"
        }

        val summaryLines = products.take(4).joinToString("\n") { p ->
            if (p.stock <= 0) "• ${p.name}: HABIS (0 ${p.unit})"
            else "• ${p.name}: sisa ${p.stock} ${p.unit} (min ${p.minStockAlert})"
        }
        val extra = if (products.size > 4) "\n+${products.size - 4} produk lainnya perlu restock" else ""
        val body = summaryLines + extra

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(
                if (products.size == 1) {
                    val p = products.first()
                    "Tersisa ${p.stock} ${p.unit} (batas minimum ${p.minStockAlert})"
                } else {
                    "${products.size} produk perlu segera di-restock."
                }
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(1042, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }
}
