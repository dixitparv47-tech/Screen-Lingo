package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "translations")
data class TranslationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val translatedText: String,
    val sourceLang: String,
    val targetLang: String,
    val mode: String,
    val isFavorite: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Dao
interface TranslationDao {
    @Query("SELECT * FROM translations ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<TranslationRecord>>

    @Query("SELECT * FROM translations WHERE isFavorite = 1 ORDER BY createdAt DESC")
    fun observeFavorites(): Flow<List<TranslationRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TranslationRecord): Long

    @Query("UPDATE translations SET isFavorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Query("DELETE FROM translations WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM translations WHERE isFavorite = 0")
    suspend fun clearNonFavorites()

    @Query("DELETE FROM translations")
    suspend fun clearAll()
}

@Database(entities = [TranslationRecord::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun translationDao(): TranslationDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "screenlingo_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class TranslationRepository(private val dao: TranslationDao) {
    val allTranslations: Flow<List<TranslationRecord>> = dao.observeAll()
    val favoriteTranslations: Flow<List<TranslationRecord>> = dao.observeFavorites()

    suspend fun save(
        sourceText: String,
        translatedText: String,
        sourceLang: String,
        targetLang: String,
        mode: String
    ): Long {
        if (sourceText.isBlank() || translatedText.isBlank()) return -1L
        return dao.insert(
            TranslationRecord(
                sourceText = sourceText.trim(),
                translatedText = translatedText.trim(),
                sourceLang = sourceLang,
                targetLang = targetLang,
                mode = mode
            )
        )
    }

    suspend fun toggleFavorite(record: TranslationRecord) {
        dao.setFavorite(record.id, !record.isFavorite)
    }

    suspend fun setFavoriteById(id: Long, favorite: Boolean) {
        dao.setFavorite(id, favorite)
    }

    suspend fun deleteById(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    suspend fun clearNonFavorites() {
        dao.clearNonFavorites()
    }
}
