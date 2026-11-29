package com.example.ui.profiles

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.domain.policy.BackdatedPolicyAction
import com.example.domain.policy.PolicyValidationResult

/**
 * Explicit review & safeguard confirmation modal before persisting a PolicyVersion.
 * Surfaces overlap errors, prior-policy auto-close preview, projected coverage gaps,
 * backdated impact summary, and defaults strictly to KEEP_EXISTING_AS_LOGGED.
 */
@Composable
fun PolicySaveConfirmationDialog(
  pending: PendingPolicyConfirmation,
  onDismiss: () -> Unit,
  onConfirm: (BackdatedPolicyAction, String) -> Unit
) {
  val preview = pending.preview
  val isBlocked = preview.validationResult !is PolicyValidationResult.Valid
  var selectedAction by remember(pending) {
    mutableStateOf(BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED)
  }
  var auditReason by remember(pending) { mutableStateOf(pending.initialReason) }
  var reasonError by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = {
      Text(
        text = if (isBlocked) "Policy Date Conflict" else "Review Policy Change",
        style = MaterialTheme.typography.titleLarge
      )
    },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 460.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        when (val validation = preview.validationResult) {
          is PolicyValidationResult.OverlapDetected -> {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.errorContainer
            ) {
              Text(
                text = "Overlaps Policy v${validation.conflictingVersionNumber} " +
                  "(${validation.conflictingStart} to ${validation.conflictingEnd ?: "present"}). " +
                  "Adjust effective dates or enable auto-close for an open-ended prior policy.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier
                  .padding(12.dp)
                  .testTag("policy_overlap_error")
              )
            }
          }
          is PolicyValidationResult.InvalidRange -> {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.errorContainer
            ) {
              Text(
                text = validation.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(12.dp)
              )
            }
          }
          PolicyValidationResult.Valid -> {
            Text(
              text = "Effective range (inclusive): ${pending.candidate.effectiveFrom} → ${pending.candidate.effectiveTo ?: "Open-ended"}",
              style = MaterialTheme.typography.bodyMedium
            )
          }
        }

        preview.autoClosePreview?.let { autoClose ->
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.secondaryContainer
          ) {
            Text(
              text = "Auto-close preview: Policy v${autoClose.priorVersionNumber} " +
                "(${autoClose.priorEffectiveFrom} → open) will be closed with inclusive Effective To = ${autoClose.proposedEffectiveTo}.",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSecondaryContainer,
              modifier = Modifier
                .padding(12.dp)
                .testTag("policy_autoclose_preview")
            )
          }
        }

        if (preview.coverageGapsAfterSave.isNotEmpty()) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.tertiaryContainer
          ) {
            Column(
              modifier = Modifier
                .padding(12.dp)
                .testTag("policy_gap_preview"),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = "Coverage gaps after save:",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onTertiaryContainer
              )
              preview.coverageGapsAfterSave.forEach { gap ->
                Text(
                  text = "• ${gap.startDate} to ${gap.endDate}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onTertiaryContainer
                )
              }
            }
          }
        }

        if (!isBlocked && (preview.isBackdated || preview.impact.hasAnyExistingRecordsInRange)) {
          val impact = preview.impact
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceVariant
          ) {
            Column(
              modifier = Modifier
                .padding(12.dp)
                .testTag("policy_backdate_impact"),
              verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
              Text(
                text = "Backdated / Historical Impact Summary",
                style = MaterialTheme.typography.labelLarge
              )
              Text(
                text = "• Eligible unfinalized attendance sessions in range: ${impact.affectedUnfinalizedAttendanceIds.size}",
                style = MaterialTheme.typography.bodySmall
              )
              if (impact.overnightBoundaryAttendanceIds.isNotEmpty()) {
                Text(
                  text = "• Includes ${impact.overnightBoundaryAttendanceIds.size} overnight session(s) crossing effective date in profile timezone.",
                  style = MaterialTheme.typography.bodySmall
                )
              }
              Text(
                text = "• Locked attendance sessions (in finalized/reconciled cycles): ${impact.lockedAttendanceIds.size}",
                style = MaterialTheme.typography.bodySmall
              )
              Text(
                text = "• Draft salary cycles crossing range: ${impact.affectedDraftSalaryIds.size} (recalculation deferred to Phase 5)",
                style = MaterialTheme.typography.bodySmall
              )
              Text(
                text = "• Finalized/reconciled salary snapshots: ${impact.lockedFinalizedSalaryIds.size} (permanently protected; never modified)",
                style = MaterialTheme.typography.bodySmall
              )
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .selectable(
                  selected = selectedAction == BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED,
                  onClick = { selectedAction = BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED },
                  role = Role.RadioButton
                )
                .testTag("radio_keep_existing"),
              verticalAlignment = Alignment.CenterVertically
            ) {
              RadioButton(
                selected = selectedAction == BackdatedPolicyAction.KEEP_EXISTING_AS_LOGGED,
                onClick = null
              )
              Text(
                text = "Keep existing records as logged (Recommended default)",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(start = 8.dp)
              )
            }

            if (impact.affectedUnfinalizedAttendanceIds.isNotEmpty()) {
              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .defaultMinSize(minHeight = 48.dp)
                  .selectable(
                    selected = selectedAction == BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE,
                    onClick = { selectedAction = BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE },
                    role = Role.RadioButton
                  )
                  .testTag("radio_relink_unfinalized"),
                verticalAlignment = Alignment.CenterVertically
              ) {
                RadioButton(
                  selected = selectedAction == BackdatedPolicyAction.RELINK_UNFINALIZED_ATTENDANCE,
                  onClick = null
                )
                Text(
                  text = "Re-link ${impact.affectedUnfinalizedAttendanceIds.size} unfinalized attendance session(s) to this policy (fixed punch timestamps preserved)",
                  style = MaterialTheme.typography.bodySmall,
                  modifier = Modifier.padding(start = 8.dp)
                )
              }
            }
          }
        }

        if (!isBlocked) {
          OutlinedTextField(
            value = auditReason,
            onValueChange = { auditReason = it; reasonError = null },
            label = { Text("Audit Log Reason *") },
            isError = reasonError != null,
            supportingText = reasonError?.let { msg -> { Text(msg) } },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("input_policy_confirm_reason")
          )
        }
      }
    },
    confirmButton = {
      if (!isBlocked) {
        TextButton(
          onClick = {
            if (auditReason.trim().isEmpty()) {
              reasonError = "Audit reason is required."
            } else {
              onConfirm(selectedAction, auditReason.trim())
            }
          },
          modifier = Modifier.testTag("btn_confirm_policy_save")
        ) {
          Text("Confirm & Save")
        }
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(if (isBlocked) "Back to Edit" else "Cancel") }
    }
  )
}
