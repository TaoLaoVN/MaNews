package com.manews.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface TranslationDao {

    @Query("SELECT * FROM translations WHERE `key` IN (:keys)")
    suspend fun getByKeys(keys: List<String>): List<TranslationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TranslationEntity)

    @Query("DELETE FROM translations WHERE `key` IN (:keys)")
    suspend fun deleteByKeys(keys: List<String>)

    @Query("DELETE FROM translations WHERE createdAt < :thresholdMillis")
    suspend fun deleteOlderThan(thresholdMillis: Long)
}
