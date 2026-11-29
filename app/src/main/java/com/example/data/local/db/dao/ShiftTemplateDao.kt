package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.ShiftTemplateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ShiftTemplateDao {
  @Query("SELECT * FROM shift_templates WHERE workProfileId = :workProfileId AND isArchived = 0 ORDER BY isDefault DESC, name ASC")
  fun observeActiveTemplatesForProfile(workProfileId: Long): Flow<List<ShiftTemplateEntity>>

  @Query("SELECT * FROM shift_templates WHERE workProfileId = :workProfileId ORDER BY isArchived ASC, isDefault DESC, name ASC")
  fun observeAllTemplatesForProfile(workProfileId: Long): Flow<List<ShiftTemplateEntity>>

  @Query("SELECT * FROM shift_templates WHERE workProfileId = :workProfileId ORDER BY isArchived ASC, isDefault DESC, name ASC")
  suspend fun getAllForProfile(workProfileId: Long): List<ShiftTemplateEntity>

  @Query(
    """
    SELECT COUNT(*) FROM shift_templates
    WHERE workProfileId = :workProfileId
      AND isArchived = 0
      AND LOWER(TRIM(name)) = LOWER(TRIM(:name))
      AND id != :excludeId
    """
  )
  suspend fun countActiveByName(workProfileId: Long, name: String, excludeId: Long = -1L): Int

  @Query("SELECT * FROM shift_templates WHERE id = :templateId")
  suspend fun getById(templateId: Long): ShiftTemplateEntity?

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(template: ShiftTemplateEntity): Long

  @Update
  suspend fun update(template: ShiftTemplateEntity)

  @Query("UPDATE shift_templates SET isDefault = 0 WHERE workProfileId = :workProfileId")
  suspend fun clearDefaultForProfile(workProfileId: Long)

  @Query("UPDATE shift_templates SET isArchived = :archived, isDefault = :isDefault, updatedAtEpochMs = :updatedAt WHERE id = :templateId")
  suspend fun setArchiveState(templateId: Long, archived: Boolean, isDefault: Boolean, updatedAt: Long)
}
