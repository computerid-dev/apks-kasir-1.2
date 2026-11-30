package com.example.data.repository

import android.graphics.Bitmap
import com.example.data.local.ProductEntity
import kotlinx.coroutines.delay

data class AiScanDetection(
    val detectedName: String,
    val suggestedSku: String,
    val suggestedCategory: String,
    val suggestedSellPrice: Long,
    val suggestedCostPrice: Long,
    val matchedCatalogProduct: ProductEntity?,
    val confidencePercent: Int,
    val isPlaceholderSample: Boolean,
    val firebaseNotice: String
)

interface AiRepository {
    suspend fun scanProductImage(
        bitmap: Bitmap,
        catalog: List<ProductEntity>
    ): Result<AiScanDetection>
}

/**
 * Placeholder implementation used when Firebase setup (Firebase AI Logic) is disabled.
 * Routes all AI scan requests cleanly through [AiRepository] and clearly surfaces
 * that live Gemini Vision recognition requires enabling Firebase AI Logic.
 */
class PlaceholderAiRepository : AiRepository {
    override suspend fun scanProductImage(
        bitmap: Bitmap,
        catalog: List<ProductEntity>
    ): Result<AiScanDetection> = runCatching {
        delay(650) // Simulate image pre-processing latency
        val pixelSignature = (bitmap.width + bitmap.height + bitmap.getPixel(
            (bitmap.width / 2).coerceAtLeast(0),
            (bitmap.height / 2).coerceAtLeast(0)
        )).let { kotlin.math.abs(it) }

        val notice = "Fitur Scan AI Gemini membutuhkan Firebase AI Logic. " +
            "Saat ini menampilkan hasil contoh (sample) karena Firebase belum diaktifkan."

        if (catalog.isNotEmpty()) {
            val matched = catalog[pixelSignature % catalog.size]
            AiScanDetection(
                detectedName = matched.name,
                suggestedSku = matched.sku,
                suggestedCategory = matched.category,
                suggestedSellPrice = matched.sellPrice,
                suggestedCostPrice = matched.costPrice,
                matchedCatalogProduct = matched,
                confidencePercent = 91,
                isPlaceholderSample = true,
                firebaseNotice = notice
            )
        } else {
            val samples = listOf(
                Triple("Kopi Susu Gula Aren (Contoh)", "Minuman", 18000L to 7500L),
                Triple("Keripik Pisang Cokelat (Contoh)", "Snack", 15000L to 6500L),
                Triple("Teh Melati Botol (Contoh)", "Minuman", 8000L to 3500L)
            )
            val pick = samples[pixelSignature % samples.size]
            AiScanDetection(
                detectedName = pick.first,
                suggestedSku = "AI-${100 + (pixelSignature % 899)}",
                suggestedCategory = pick.second,
                suggestedSellPrice = pick.third.first,
                suggestedCostPrice = pick.third.second,
                matchedCatalogProduct = null,
                confidencePercent = 88,
                isPlaceholderSample = true,
                firebaseNotice = notice
            )
        }
    }
}
