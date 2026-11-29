package com.example.data.repository

import com.example.core.time.DateTimeUtils
import com.example.data.repository.WorkProfileValidation.jsonNullable
import com.example.data.repository.WorkProfileValidation.jsonQuote
import com.example.domain.model.AttendanceRecord

internal object AttendanceAuditHelper {

  fun snapshotJson(record: AttendanceRecord): String {
    return buildString {
      append('{')
      append("\"workDate\":${jsonQuote(DateTimeUtils.formatIsoDate(record.workDate))},")
      append("\"sessionSequence\":${record.sessionSequence},")
      append("\"policyVersionId\":${record.policyVersionId},")
      append("\"shiftTemplateId\":${record.shiftTemplateId ?: "null"},")
      append("\"status\":${jsonQuote(record.status.name)},")
      append("\"clockInEpochMs\":${record.clockInEpochMs ?: "null"},")
      append("\"clockInOffsetSeconds\":${record.clockInOffsetSeconds ?: "null"},")
      append("\"clockOutEpochMs\":${record.clockOutEpochMs ?: "null"},")
      append("\"clockOutOffsetSeconds\":${record.clockOutOffsetSeconds ?: "null"},")
      append("\"workedMinutes\":${record.workedMinutes ?: "null"},")
      append("\"overtimeMinutes\":${record.overtimeMinutes},")
      append("\"overtimeOverridden\":${record.overtimeOverridden},")
      append("\"isLate\":${record.isLate},")
      append("\"canteenUsedCount\":${record.canteenUsedCount},")
      append("\"isCorrected\":${record.isCorrected},")
      append("\"notes\":${jsonNullable(record.notes)}")
      append('}')
    }
  }

  fun createAuditJson(after: AttendanceRecord, source: String): String {
    return """{"source":${jsonQuote(source)},"after":${snapshotJson(after)}}"""
  }

  fun changeAuditJson(before: AttendanceRecord, after: AttendanceRecord): String {
    return """{"before":${snapshotJson(before)},"after":${snapshotJson(after)}}"""
  }
}
