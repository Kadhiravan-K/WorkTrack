package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.ui.attendance.AttendanceUiState
import com.example.ui.attendance.QuickAttendanceActionCard
import com.example.ui.commute.CommuteEmojiHelper
import com.example.ui.commute.CommuteTodaySummary
import com.example.ui.kit.KitEmojiHelper
import com.example.ui.kit.KitTodaySummary
import com.example.ui.profiles.ProfilesUiState
import com.example.ui.theme.MonoFontFamily

@Composable
internal fun TodayOverviewScreen(
  uiState: FoundationUiState,
  profilesUiState: ProfilesUiState,
  attendanceUiState: AttendanceUiState,
  onClockIn: (Long?) -> Unit,
  onClockOut: () -> Unit,
  onOpenAttendance: () -> Unit,
  onOpenProfiles: () -> Unit,
  kitSummary: KitTodaySummary = KitTodaySummary(),
  onOpenKit: () -> Unit = {},
  commuteSummary: CommuteTodaySummary = CommuteTodaySummary(),
  onOpenCommute: () -> Unit = {}
) {
  val heroBrush = Brush.linearGradient(
    colors = listOf(
      MaterialTheme.colorScheme.primary,
      MaterialTheme.colorScheme.secondary
    )
  )
  val selectedProfile = profilesUiState.selectedProfile

  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag("screen_today"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    item {
      Surface(
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
      ) {
        Box(
          modifier = Modifier
            .background(heroBrush)
            .padding(20.dp)
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
              shape = MaterialTheme.shapes.small,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.16f)
            ) {
              Text(
                text = if (selectedProfile == null) {
                  stringResource(R.string.badge_phase_three)
                } else {
                  if (selectedProfile.isActive) "Selected • Current Employer" else "Selected • Past Employer"
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
              )
            }
            Text(
              text = selectedProfile?.employerName ?: stringResource(R.string.today_empty_profile_title),
              style = MaterialTheme.typography.headlineSmall,
              color = MaterialTheme.colorScheme.onPrimary
            )
            Text(
              text = if (selectedProfile != null) {
                buildString {
                  append("Timezone: ${selectedProfile.timeZoneId} • Joined ${selectedProfile.joinDate}")
                  append("\n${profilesUiState.shiftTemplates.count { !it.isArchived }} shift template(s) • ${profilesUiState.policyVersions.size} policy version(s)")
                  if (profilesUiState.coverageGaps.isNotEmpty()) {
                    append("\nAttention: ${profilesUiState.coverageGaps.size} uncovered policy date gap(s).")
                  }
                }
              } else {
                stringResource(R.string.today_empty_profile_body)
              },
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.92f)
            )
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
              OutlinedButton(
                onClick = onOpenProfiles,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)),
                modifier = Modifier.testTag("btn_today_open_profiles")
              ) {
                Text(
                  text = if (selectedProfile == null) "Set Up Profile" else "Profiles & Policies",
                  color = MaterialTheme.colorScheme.onPrimary
                )
              }
              if (selectedProfile != null) {
                OutlinedButton(
                  onClick = onOpenAttendance,
                  border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.6f)),
                  modifier = Modifier.testTag("btn_today_open_attendance")
                ) {
                  Text(
                    text = "History",
                    color = MaterialTheme.colorScheme.onPrimary
                  )
                }
              }
            }
          }
        }
      }
    }

    attendanceUiState.errorMessage?.let { err ->
      item {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.errorContainer,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(12.dp)
          )
        }
      }
    }

    attendanceUiState.feedbackMessage?.let { msg ->
      item {
        Surface(
          shape = MaterialTheme.shapes.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
          modifier = Modifier.fillMaxWidth()
        ) {
          Text(
            text = msg,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(12.dp)
          )
        }
      }
    }

    item {
      QuickAttendanceActionCard(
        selectedProfile = attendanceUiState.selectedProfile,
        openSession = attendanceUiState.openSessionForSelectedProfile,
        otherOpenProfileNames = attendanceUiState.otherOpenProfileNames,
        activeShifts = attendanceUiState.activeShiftsForSelected,
        activePolicyToday = attendanceUiState.activePolicyTodayForSelected,
        use24HourClock = uiState.preferences.use24HourClock,
        onClockIn = onClockIn,
        onClockOut = onClockOut,
        onOpenProfiles = onOpenProfiles
      )
    }

    item(key = "today_kit_entry_card") {
      KitTodayEntryCard(
        hasSelectedProfile = selectedProfile != null,
        kitSummary = kitSummary,
        onOpenKit = onOpenKit
      )
    }

    item(key = "today_commute_entry_card") {
      CommuteTodayEntryCard(
        hasSelectedProfile = selectedProfile != null,
        commuteSummary = commuteSummary,
        onOpenCommute = onOpenCommute
      )
    }

    item {
      Text(
        text = stringResource(R.string.today_metrics_heading),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        LedgerMetricCard(
          label = stringResource(R.string.metric_profiles_label),
          value = uiState.profileCount.toString(),
          modifier = Modifier
            .weight(1f)
            .testTag("metric_profiles")
        )
        LedgerMetricCard(
          label = stringResource(R.string.metric_policies_label),
          value = uiState.policyCount.toString(),
          modifier = Modifier
            .weight(1f)
            .testTag("metric_policies")
        )
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
      ) {
        LedgerMetricCard(
          label = stringResource(R.string.metric_sessions_label),
          value = uiState.attendanceSessionCount.toString(),
          modifier = Modifier
            .weight(1f)
            .testTag("metric_sessions")
        )
        LedgerMetricCard(
          label = stringResource(R.string.metric_audit_label),
          value = uiState.auditEntryCount.toString(),
          modifier = Modifier
            .weight(1f)
            .testTag("metric_audits")
        )
      }
    }

    item {
      Card(
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
          ) {
            Icon(
              imageVector = Icons.Outlined.VerifiedUser,
              contentDescription = stringResource(R.string.metric_timezone_label),
              tint = MaterialTheme.colorScheme.primary
            )
            Column {
              Text(
                text = stringResource(R.string.metric_timezone_label),
                style = MaterialTheme.typography.labelLarge
              )
              Text(
                text = uiState.deviceZoneId,
                style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }
    }

    item {
      Text(
        text = stringResource(
          R.string.version_footer_format,
          BuildConfig.VERSION_NAME,
          BuildConfig.VERSION_CODE
        ),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
      )
    }
  }
}

@Composable
private fun KitTodayEntryCard(
  hasSelectedProfile: Boolean,
  kitSummary: KitTodaySummary,
  onOpenKit: () -> Unit
) {
  Card(
    onClick = onOpenKit,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_today_kit_entry")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = stringResource(R.string.kit_today_card_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        val subtitle = when {
          !hasSelectedProfile -> stringResource(R.string.kit_today_card_no_profile)
          kitSummary.totalItems == 0 -> stringResource(R.string.kit_today_card_empty)
          else -> {
            val breakdown = kitSummary.locationCounts.take(4).joinToString(" • ") { entry ->
              "${KitEmojiHelper.locationEmoji(entry.location)} ${entry.location.name} ${entry.itemCount}"
            }
            if (breakdown.isNotEmpty()) {
              "${kitSummary.totalItems} item(s) • $breakdown"
            } else {
              "${kitSummary.totalItems} item(s) tracked"
            }
          }
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer
      ) {
        Text(
          text = "${stringResource(R.string.kit_today_card_action)} →",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
      }
    }
  }
}

@Composable
private fun CommuteTodayEntryCard(
  hasSelectedProfile: Boolean,
  commuteSummary: CommuteTodaySummary,
  onOpenCommute: () -> Unit
) {
  Card(
    onClick = onOpenCommute,
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier
      .fillMaxWidth()
      .testTag("card_today_commute_entry")
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(16.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(4.dp)
      ) {
        Text(
          text = stringResource(R.string.commute_today_card_title),
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface
        )
        val todayRec = commuteSummary.todayRecord
        val subtitle = when {
          !hasSelectedProfile -> stringResource(R.string.commute_today_card_no_profile)
          todayRec != null -> {
            val parts = buildList {
              todayRec.outbound?.let { leg ->
                add("${CommuteEmojiHelper.OUTBOUND_EMOJI} ${leg.pickupNameSnapshot} → ${leg.dropNameSnapshot} (${CommuteEmojiHelper.modeEmojiByName(leg.modeNameSnapshot)} ${leg.modeNameSnapshot})")
              }
              todayRec.returnJourney?.let { leg ->
                add("${CommuteEmojiHelper.RETURN_EMOJI} ${leg.pickupNameSnapshot} → ${leg.dropNameSnapshot} (${CommuteEmojiHelper.modeEmojiByName(leg.modeNameSnapshot)} ${leg.modeNameSnapshot})")
              }
            }
            "Today: ${parts.joinToString(" • ")}"
          }
          commuteSummary.totalLoggedDays > 0 ->
            "${commuteSummary.totalLoggedDays} day(s) logged • Tap to log today's commute"
          else -> stringResource(R.string.commute_today_card_empty)
        }
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant
        )
      }
      Surface(
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer
      ) {
        Text(
          text = "${stringResource(R.string.commute_today_card_action)} →",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
      }
    }
  }
}

@Composable
private fun LedgerMetricCard(
  label: String,
  value: String,
  modifier: Modifier = Modifier
) {
  Card(
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceContainer
    ),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = modifier
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
      Text(
        text = value,
        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = MonoFontFamily),
        color = MaterialTheme.colorScheme.primary
      )
      Text(
        text = label,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
      )
    }
  }
}

@Composable
internal fun PhaseReadinessScreen(
  icon: ImageVector,
  title: String,
  description: String,
  phaseTag: String,
  screenTestTag: String
) {
  LazyColumn(
    modifier = Modifier
      .fillMaxSize()
      .testTag(screenTestTag),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp)
  ) {
    item {
      Card(
        colors = CardDefaults.cardColors(
          containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
      ) {
        Column(
          modifier = Modifier.padding(20.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Box(
            modifier = Modifier
              .size(48.dp)
              .background(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = CircleShape
              ),
            contentAlignment = Alignment.Center
          ) {
            Icon(
              imageVector = icon,
              contentDescription = title,
              tint = MaterialTheme.colorScheme.onPrimaryContainer
            )
          }
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.tertiaryContainer
          ) {
            Text(
              text = phaseTag,
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onTertiaryContainer,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
            )
          }
          Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall
          )
          Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }
      }
    }
  }
}
