package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.WorkProfileEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkProfileDao {
  @Query("SELECT * FROM work_profiles ORDER BY isArchived ASC, isActive DESC, employerName ASC")
  fun observeAllProfiles(): Flow<List<WorkProfileEntity>>

  @Query("SELECT * FROM work_profiles WHERE isArchived = 0 ORDER BY isActive DESC, employerName ASC")
  fun observeActiveProfiles(): Flow<List<WorkProfileEntity>>

  @Query("SELECT * FROM work_profiles WHERE id = :profileId")
  fun observeProfileById(profileId: Long): Flow<WorkProfileEntity?>

  @Query("SELECT * FROM work_profiles WHERE id = :profileId")
  suspend fun getProfileById(profileId: Long): WorkProfileEntity?

  @Query("SELECT * FROM work_profiles ORDER BY id ASC")
  suspend fun getAllProfiles(): List<WorkProfileEntity>

  @Query(
    """
    SELECT COUNT(*) FROM work_profiles
    WHERE LOWER(TRIM(employerName)) = LOWER(TRIM(:employerName))
      AND id != :excludeId
    """
  )
  suspend fun countByEmployerName(employerName: String, excludeId: Long = -1L): Int

  @Query("SELECT COUNT(*) FROM work_profiles")
  fun observeProfileCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(profile: WorkProfileEntity): Long

  @Update
  suspend fun update(profile: WorkProfileEntity)

  /**
   * Updates archive visibility without mutating [WorkProfileEntity.isActive] (employment status).
   */
  @Query("UPDATE work_profiles SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :profileId")
  suspend fun setArchived(profileId: Long, archived: Boolean, updatedAt: Long)

  @Query("DELETE FROM work_profiles WHERE id = :profileId")
  suspend fun deleteById(profileId: Long)
}
