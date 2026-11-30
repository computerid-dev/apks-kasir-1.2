package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProductEntity::class,
        TransactionEntity::class,
        TransactionItemEntity::class,
        StockMovementEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KasirKuDatabase : RoomDatabase() {
    abstract fun productDao(): ProductDao
    abstract fun transactionDao(): TransactionDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun posTransactionRunnerDao(): PosTransactionRunnerDao

    companion object {
        @Volatile
        private var INSTANCE: KasirKuDatabase? = null

        fun getInstance(context: Context): KasirKuDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KasirKuDatabase::class.java,
                    "kasirku_pos.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
