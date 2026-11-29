package com.example.data.repository

import com.example.data.local.db.WorkTrackDatabase
import com.example.domain.model.AuditEntityType
import com.example.domain.model.GlobalAuditLogEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repository for app-wide shared lookup audit records stored in global_audit_log_entries
 * (Kit Locations, Commute Places, and Travel Modes) without employer attribution.
 */
class GlobalAuditRepository(
  private val database: WorkTrackDatabase
) {
  private val globalAuditLogDao = database.globalAuditLogDao()

  fun observeAll(): Flow<List<GlobalAuditLogEntry>> =
    globalAuditLogDao.observeAll().map { list -> list.map { it.toDomain() } }

  fun observeForEntity(
    entityType: AuditEntityType,
    entityId: Long
  ): Flow<List<GlobalAuditLogEntry>> =
    globalAuditLogDao.observeForEntity(
      entityType = entityType.name,
      entityId = entityId
    ).map { list -> list.map { it.toDomain() } }

  suspend fun getForEntity(
    entityType: AuditEntityType,
    entityId: Long
  ): List<GlobalAuditLogEntry> =
    globalAuditLogDao.getForEntity(
      entityType = entityType.name,
      entityId = entityId
    ).map { it.toDomain() }

  suspend fun append(entry: GlobalAuditLogEntry): Long {
    require(entry.entityType in ALLOWED_GLOBAL_ENTITY_TYPES) {
      "Entity type ${entry.entityType} is profile-scoped and must be written to audit_log_entries, not global_audit_log_entries."
    }
    require(entry.reason.isNotBlank()) {
      "Global audit log entries require a non-blank reason."
    }
    return globalAuditLogDao.insert(entry.toEntity())
  }

  companion object {
    val ALLOWED_GLOBAL_ENTITY_TYPES: Set<AuditEntityType> = setOf(
      AuditEntityType.KIT_LOCATION,
      AuditEntityType.COMMUTE_PLACE,
      AuditEntityType.COMMUTE_MODE
    )
  }
}
