package com.example.data.local.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.local.db.entity.PolicyVersionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PolicyVersionDao {
  @Query("SELECT * FROM policy_versions WHERE workProfileId = :workProfileId ORDER BY effectiveFrom DESC, versionNumber DESC")
  fun observePoliciesForProfile(workProfileId: Long): Flow<List<PolicyVersionEntity>>

  @Query("SELECT * FROM policy_versions WHERE workProfileId = :workProfileId ORDER BY effectiveFrom ASC, versionNumber ASC")
  suspend fun getPoliciesForProfile(workProfileId: Long): List<PolicyVersionEntity>

  @Query("SELECT * FROM policy_versions WHERE id = :policyId")
  suspend fun getById(policyId: Long): PolicyVersionEntity?

  @Query("SELECT COALESCE(MAX(versionNumber), 0) FROM policy_versions WHERE workProfileId = :workProfileId")
  suspend fun getMaxVersionNumber(workProfileId: Long): Int

  @Query("SELECT COUNT(*) FROM policy_versions")
  fun observeTotalPolicyCount(): Flow<Int>

  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insert(policy: PolicyVersionEntity): Long

  @Update
  suspend fun update(policy: PolicyVersionEntity)
}
