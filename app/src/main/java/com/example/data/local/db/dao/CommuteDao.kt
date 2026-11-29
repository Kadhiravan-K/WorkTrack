package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.CommuteModeEntity
import com.example.data.local.db.entity.CommutePlaceEntity
import com.example.data.local.db.entity.DailyCommuteRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CommuteDao {
  @Query("SELECT * FROM commute_places ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  fun observeAllPlaces(): Flow<List<CommutePlaceEntity>>

  @Query("SELECT * FROM commute_places WHERE isArchived = 0 ORDER BY sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  fun observeActivePlaces(): Flow<List<CommutePlaceEntity>>

  @Query("SELECT * FROM commute_places ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  suspend fun getAllPlaces(): List<CommutePlaceEntity>

  @Query("SELECT * FROM commute_places WHERE id = :placeId")
  suspend fun getPlaceById(placeId: Long): CommutePlaceEntity?

  @Query("SELECT COUNT(*) FROM commute_places WHERE isArchived = 0")
  suspend fun countActivePlaces(): Int

  @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM commute_places")
  suspend fun getMaxPlaceSortOrder(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertPlace(place: CommutePlaceEntity): Long

  @Update
  suspend fun updatePlace(place: CommutePlaceEntity)

  @Query("SELECT * FROM commute_modes ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  fun observeAllModes(): Flow<List<CommuteModeEntity>>

  @Query("SELECT * FROM commute_modes WHERE isArchived = 0 ORDER BY sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  fun observeActiveModes(): Flow<List<CommuteModeEntity>>

  @Query("SELECT * FROM commute_modes ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  suspend fun getAllModes(): List<CommuteModeEntity>

  @Query("SELECT * FROM commute_modes WHERE id = :modeId")
  suspend fun getModeById(modeId: Long): CommuteModeEntity?

  @Query("SELECT COUNT(*) FROM commute_modes WHERE isArchived = 0")
  suspend fun countActiveModes(): Int

  @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM commute_modes")
  suspend fun getMaxModeSortOrder(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertMode(mode: CommuteModeEntity): Long

  @Update
  suspend fun updateMode(mode: CommuteModeEntity)

  @Query("SELECT * FROM daily_commute_records WHERE workProfileId = :workProfileId ORDER BY travelDate DESC, id DESC")
  fun observeRecordsForProfile(workProfileId: Long): Flow<List<DailyCommuteRecordEntity>>

  @Query("SELECT * FROM daily_commute_records WHERE workProfileId = :workProfileId ORDER BY travelDate DESC, id DESC")
  suspend fun getRecordsForProfile(workProfileId: Long): List<DailyCommuteRecordEntity>

  @Query("SELECT * FROM daily_commute_records WHERE id = :recordId")
  suspend fun getRecordById(recordId: Long): DailyCommuteRecordEntity?

  @Query("SELECT * FROM daily_commute_records WHERE workProfileId = :workProfileId AND travelDate = :travelDate LIMIT 1")
  suspend fun getRecordForDate(workProfileId: Long, travelDate: String): DailyCommuteRecordEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertRecord(record: DailyCommuteRecordEntity): Long

  @Update
  suspend fun updateRecord(record: DailyCommuteRecordEntity)

  @Query("DELETE FROM daily_commute_records WHERE id = :recordId")
  suspend fun deleteRecordById(recordId: Long)
}
