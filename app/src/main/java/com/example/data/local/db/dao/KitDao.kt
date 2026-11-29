package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.KitItemEntity
import com.example.data.local.db.entity.KitLocationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface KitDao {
  @Query("SELECT * FROM kit_locations ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  fun observeAllLocations(): Flow<List<KitLocationEntity>>

  @Query("SELECT * FROM kit_locations WHERE isArchived = 0 ORDER BY sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  fun observeActiveLocations(): Flow<List<KitLocationEntity>>

  @Query("SELECT * FROM kit_locations ORDER BY isArchived ASC, sortOrder ASC, name COLLATE NOCASE ASC, id ASC")
  suspend fun getAllLocations(): List<KitLocationEntity>

  @Query("SELECT * FROM kit_locations WHERE id = :locationId")
  suspend fun getLocationById(locationId: Long): KitLocationEntity?

  @Query("SELECT COUNT(*) FROM kit_locations WHERE isArchived = 0")
  suspend fun countActiveLocations(): Int

  @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM kit_locations")
  suspend fun getMaxLocationSortOrder(): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertLocation(location: KitLocationEntity): Long

  @Update
  suspend fun updateLocation(location: KitLocationEntity)

  @Query("SELECT * FROM kit_items WHERE workProfileId = :workProfileId ORDER BY updatedAtEpochMs DESC, id DESC")
  fun observeItemsForProfile(workProfileId: Long): Flow<List<KitItemEntity>>

  @Query("SELECT * FROM kit_items WHERE workProfileId = :workProfileId ORDER BY updatedAtEpochMs DESC, id DESC")
  suspend fun getItemsForProfile(workProfileId: Long): List<KitItemEntity>

  @Query("SELECT * FROM kit_items WHERE id = :itemId")
  suspend fun getItemById(itemId: Long): KitItemEntity?

  @Query("SELECT COUNT(*) FROM kit_items WHERE currentLocationId = :locationId")
  suspend fun countItemsAtLocation(locationId: Long): Int

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertItem(item: KitItemEntity): Long

  @Update
  suspend fun updateItem(item: KitItemEntity)

  @Query("DELETE FROM kit_items WHERE id = :itemId")
  suspend fun deleteItemById(itemId: Long)
}
