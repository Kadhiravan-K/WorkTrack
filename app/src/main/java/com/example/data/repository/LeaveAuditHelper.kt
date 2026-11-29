package com.example.data.repository

import com.example.core.time.DateTimeUtils
import com.example.data.repository.WorkProfileValidation.jsonNullable
import com.example.data.repository.WorkProfileValidation.jsonQuote
import com.example.domain.model.LeaveRecord

internal object LeaveAuditHelper {

  fun snapshotJson(record: LeaveRecord): String {
    return buildString {
      append('{')
      append("\"date\":${jsonQuote(DateTimeUtils.formatIsoDate(record.date))},")
      append("\"leaveType\":${jsonQuote(record.leaveType.name)},")
      append("\"customTypeName\":${jsonNullable(record.customTypeName)},")
      append("\"dayFraction\":${jsonQuote(record.dayFraction.name)},")
      append("\"linkedAttendanceId\":${record.linkedAttendanceId ?: "null"},")
      append("\"expiresOn\":${jsonNullable(record.expiresOn?.let(DateTimeUtils::formatIsoDate))},")
      append("\"reason\":${jsonNullable(record.reason)},")
      append("\"createdAtEpochMs\":${record.createdAtEpochMs}")
      append('}')
    }
  }

  fun createAuditJson(after: LeaveRecord, source: String): String {
    return """{"source":${jsonQuote(source)},"after":${snapshotJson(after)}}"""
  }

  fun changeAuditJson(before: LeaveRecord, after: LeaveRecord): String {
    return """{"before":${snapshotJson(before)},"after":${snapshotJson(after)}}"""
  }

  fun removeAuditJson(before: LeaveRecord): String {
    return """{"removed":true,"before":${snapshotJson(before)},"after":null}"""
  }
}
