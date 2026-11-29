# WorkTrack Architecture & Schema (v0.3.0 — Phase 4)

## Overview
**WorkTrack** is an offline-first Android application for tracking daily attendance, leave and comp-off balances, estimating and reconciling monthly salary across arbitrary pay cycles, and tracking EPFO contributions across multiple employer **Work Profiles**.

- **Current Version:** `0.3.0` (`versionCode = 3`, intentionally held unchanged through Phase 4 pending local Git sync)
- **Temporary Dev Application ID:** `com.worktrack.dev` *(must be locked to the final Play Store ID before the first distributable build)*
- **Minimum Android Version:** API 24 (`minSdk = 24`) with Core Library Desugaring for `java.time`
- **Network / Cloud Posture:** Strictly offline. No backend, login, analytics, network libraries, or `INTERNET` permission. Android automatic cloud backup is disabled (`android:allowBackup="false"`).

## Layering
1. **`core/`** — Pure Kotlin time (`ClockProvider`, `DateTimeUtils`) and minor-unit money (`MoneyMath`, paise `Long`) utilities.
2. **`domain/`** — Decoupled domain models (`WorkProfile`, `ShiftTemplate`, `PolicyVersion`, `AttendanceRecord`, `LeaveRecord`, `SalaryRecord`, `EpfRecord`, `AuditLogEntry`), structured JSON/bitmask helpers (`PolicyStructuredItems`), pure business validators (`PolicyValidator`), pure attendance evaluation rules (`AttendanceEvaluator`), and pure leave/comp-off ledger calculations (`LeaveCompOffCalculator`).
3. **`data/local/db/`** — Room SQLite database (`WorkTrackDatabase`, **schema v1 — unchanged across Phases 1–4**, exported to `app/schemas/com.example.data.local.db.WorkTrackDatabase/1.json`, `identityHash = 1d942cf0592c684c9e5e63855f597843`), entities, and reactive `Flow` DAOs.
4. **`data/local/prefs/`** — Jetpack DataStore (`UserPreferencesDataStore`) for local preferences (`activeWorkProfileId`, `themeMode`, `use24HourClock`).
5. **`data/repository/`** — Transaction-safe repositories enforcing domain invariants and atomic audit logging (`WorkProfileRepository`, `AttendanceRepository`, `AttendanceAuditHelper`, `LeaveRepository`, `LeaveAuditHelper`, `SalaryRepository`, `EpfRepository`, `AuditRepository`).
6. **`ui/`** — Jetpack Compose Material 3 screens (`TodayOverviewScreen`, `AttendanceScreen` with **Sessions | Leave & Comp-Off** switch and `LeaveLedgerSection`, `ProfilesScreen`), adaptive `NavigationBar` / `NavigationRail`, and reactive `ViewModel`s (`FoundationViewModel`, `ProfilesViewModel`, `AttendanceViewModel`, `LeaveViewModel`).

## Data Integrity & Phase 2 Safeguard Rules
- **Foreign Keys & Non-Destructive Lifecycle:**
  - All child tables (`shift_templates`, `policy_versions`, `attendance_records`, `salary_records`, `epf_records`, `leave_records`, `audit_log_entries`) reference `work_profiles(id)` with `onDelete = ForeignKey.RESTRICT`; `attendance_records(policyVersionId)` also uses `ForeignKey.RESTRICT`.
  - Profiles and shift templates are archived rather than deleted (`WorkProfileRepository` exposes no hard-delete APIs), keeping historical attendance, leave, salary, EPF, policy, and audit records intact and unorphaned.
  - Cross-profile reassignment of shift templates and cross-profile `defaultShiftTemplateId` policy links are rejected inside Room transactions before writing.
- **Employment Status vs. Selected Profile vs. Archive State:**
  - `WorkProfile.isActive` represents employment status (Current Employer vs. Past Employer).
  - `UserPreferencesDataStore.activeWorkProfileId` represents which non-archived profile is currently selected in the UI. Selecting an archived or missing profile is rejected.
  - `WorkProfile.isArchived` hides a profile from active selection without altering employment status or deleting historical records. Archiving a profile with an `OPEN` attendance session is blocked in `WorkProfileRepository.setProfileArchived` inside a Room transaction.
  - After archiving or unarchiving, `ProfilesViewModel` queries fresh Room state to switch `activeWorkProfileId` deterministically across 0, 1, or multiple non-archived profiles (switching to the next non-archived profile or clearing to `null` when none remain, and selecting a restored profile when none were active).
- **Named Shift Templates:** Support overnight shifts (`startMinutesFromMidnight + durationMinutes >= 1440`), breaks, grace time, half-day threshold, overtime threshold/multiplier, archive/unarchive (clearing `isDefault` on archive), and atomic default-shift switching per profile (automatic rotating-shift scheduling remains deferred).
- **Effective-Dated Policy Versioning (`effectiveFrom` and `effectiveTo` are INCLUSIVE):**
  - Covers pay-cycle dates/labels, salary components, weekly-off rules, alternate Saturdays, default shift & overtime defaults, leave quotas, comp-off, canteen/professional tax, and fully configurable EPF/VPF estimates (wage basis, rates, ceilings, caps, VPF mode/value, rounding — zero hard-coded assumptions).
  - `PolicyValidator` rejects overlapping date ranges (including single-day boundary collisions on inclusive `effectiveTo`), computes exact prior open-ended auto-close previews (`newEffectiveFrom - 1 day`), and detects exact uncovered date gaps (including leap days, non-leap Feb 28, and month/year boundaries).
  - **Backdated Policy Safeguards:**
    - Impact analysis uses the policy's inclusive range and the profile's configured `timeZoneId`, including overnight sessions crossing the effective date and salary cycles crossing the effective date.
    - Defaults strictly to **`KEEP_EXISTING_AS_LOGGED`**.
    - If the user explicitly opts into **`RELINK_UNFINALIZED_ATTENDANCE`**, only eligible unfinalized attendance sessions within range whose `policyVersionId` differs have their `policyVersionId` updated; fixed punch timestamps (`clockInEpochMs`, `clockOutEpochMs`, offsets, `workDate`, `profileTimeZoneId`) are strictly preserved, and sessions overlapping any `FINALIZED` or `RECONCILED` salary cycle are never touched.
    - **Draft Salary Recalculation Decision:** Schema v1 has no `needsRecalculation` flag on `salary_records`, and salary calculation is scoped to Phase 5. Therefore, backdated policy previews report affected `DRAFT_ESTIMATE` cycles without mutating or recalculating them; draft recalculation will be implemented in Phase 5.
    - **`FINALIZED` / `RECONCILED` Salary Snapshot Protection:** Enforced in repository/transaction logic (`WorkProfileRepository`, `AttendanceRepository`, `LeaveRepository`, and `SalaryRepository`); their snapshots and policy references are never mutated.
    - Every profile, shift-template, and policy-version write records its user choice and non-blank reason atomically inside the same Room `withTransaction` block; any validation or persistence error rolls back the entire transaction cleanly.

## Phase 3 Attendance Records & Explicit Correction Rules
- **Fixed Timestamps & Timezone Anchoring:**
  - Live **Clock In** (`AttendanceRepository.clockInWithPolicy`) and **Clock Out** (`AttendanceRepository.clockOutWithPolicy`) capture the device instant via `ClockProvider` at tap time (`clockInEpochMs`, `clockOutEpochMs`, and device UTC offset seconds) and anchor `workDate` and `profileTimeZoneId` to the selected Work Profile's configured IANA timezone.
  - Adding a newer effective-dated `PolicyVersion` later never silently rewrites historical attendance records or changes an open session's anchored `policyVersionId`.
- **Restart-Safe Open Sessions & Duplicate/Overlap Prevention:**
  - Open sessions are persisted immediately in Room (`status = 'OPEN'`) and observed reactively via `Flow`, so app restart or Activity/ViewModel recreation restores the open shift without loss.
  - At most one `OPEN` session is allowed per Work Profile (`clockInWithPolicy` rejects duplicate check-ins; `clockOutWithPolicy` and `closeSession` reject missing or already-closed sessions and `clockOut < clockIn`).
  - Simultaneous open sessions across *different* Work Profiles are allowed with a non-blocking UI warning banner (`otherOpenProfileNames`).
  - Multiple non-overlapping sessions on the same `workDate` are supported via incrementing `sessionSequence` (`1, 2, ...`); overlapping completed or open intervals within the same profile are rejected atomically.
- **Break Deduction & Policy Evaluation (`AttendanceEvaluator`):**
  - Configured `ShiftTemplate.breakMinutes` is deducted **only when** `rawElapsedMinutes > shift.halfDayThresholdMinutes + shift.breakMinutes`, ensuring short shifts and exact threshold-boundary shifts are not unfairly reduced.
  - Evaluates lateness (`shiftStart + graceLateMinutes` in profile timezone), `HALF_DAY` vs `PRESENT`, weekly-off / alternate-Saturday `WORK_ON_OFF_DAY`, shift/policy overtime thresholds, and `PER_PRESENT_DAY` canteen default. Explicit worked-minutes, overtime-minutes, and status overrides are supported through the audited correction and past-session flows.
- **Secondary "Add Past Session" Flow (`addPastSessionWithAudit`):**
  - Allows logging a completed past shift (`clockOut <= now`, `clockOut >= clockIn`) for a non-archived profile. Requires a mandatory non-blank audit reason, effective-dated policy coverage on `workDate`, non-overlap validation, and locked-cycle checks, writing an atomic `AuditAction.CREATE` (`MANUAL_PAST_SESSION`) entry.
- **Explicit Audit-Logged Corrections (`correctSessionWithAudit`):**
  - Requires a mandatory non-blank correction reason, displays original recorded values before saving, sets `isCorrected = true`, and atomically writes an `AuditAction.CORRECT` record containing the complete `before` and `after` field snapshots, correction timestamp, and user reason in `audit_log_entries`.
  - Supports correcting closed sessions, closing missed open sessions, and overriding worked/overtime minutes or status. Same-day corrections preserve the anchored `policyVersionId`; cross-date corrections validate effective-dated policy coverage and recompute `sessionSequence` safely.
  - Enforces the existing read-only `FINALIZED` / `RECONCILED` salary-cycle lock via `salaryDao.getAllForProfile` without adding Phase 5 salary calculation or cycle creation.

## Phase 4 Leave & Comp-Off Ledger
- **Exact Half-Day Integer Accounting (`LeaveCompOffCalculator`):**
  - All balances, quotas, consumptions, expiries, and warnings use exact integer half-day units internally (`DayFraction.FULL = 2`, `DayFraction.FIRST_HALF = 1`, `DayFraction.SECOND_HALF = 1`) to eliminate floating-point drift, converting to readable day strings (`0.5`, `1`, `1.5`, etc.) and `Double` day accessors only at presentation boundaries.
  - All balances are derived deterministically on read from persisted `leave_records` and `policy_versions` — no mutable cached balance counter is stored separately.
- **Calendar-Year Quotas & Effective Policy Selection:**
  - Annual quotas for `CASUAL`, `SICK`, and `EARNED` leaves are tracked per calendar year (`Jan 1 – Dec 31` in the Work Profile's configured `timeZoneId`), alongside annual usage totals for `UNPAID_LOP`, `PUBLIC_HOLIDAY`, and `CUSTOM` leaves.
  - `resolveQuotaPolicyForYear` selects the `PolicyVersion` covering `profileToday` when viewing the current calendar year, or `Dec 31` for past/future years; if no policy covers that reference date (e.g., partial-year employment), it falls back to the latest policy overlapping that calendar year, surfacing the exact source `PolicyVersion` number in the UI and warnings.
  - Over-quota entries for `CASUAL`, `SICK`, and `EARNED` leave are **allowed** (never silently discarded) and produce an explicit non-blocking `LeaveQuotaWarning` banner and `Over Quota` badge.
- **Strict FIFO Comp-Off Consumption & Expiry (`evaluateCompOffLedger` / `validateCompOffTimeline`):**
  - `COMP_OFF_EARNED` credits are earned either from an eligible completed `WORK_ON_OFF_DAY` attendance session (via explicit user confirmation in the Attendance Sessions view, with `linkedAttendanceId` preventing duplicate credits across the profile) or manually (requiring a mandatory non-blank audit reason).
  - Default expiry is computed as `earnedDate + compOffExpiryDays` from the effective-dated policy covering `earnedDate` (or `null` / no expiry when `compOffExpiryDays` is null or non-positive), with optional per-entry override (`expiresOn >= earnedDate`).
  - `COMP_OFF_USED` entries are processed chronologically by `(date, createdAtEpochMs, id)`. For each usage on date `D`, only credits with `earnedDate <= D` and `(expiresOn == null || expiresOn >= D)` are eligible, and eligible credits are consumed earliest-expiry-first (`null` expiry last), supporting partial `0.5`-day consumptions across multiple credits.
  - Any add, edit, or removal affecting comp-off entries revalidates the **entire** FIFO comp-off timeline transactionally so no `COMP_OFF_USED` entry can exceed available unexpired credits as of its usage date.
- **Day-Level Conflict Rules & Policy/Lock Enforcement (`LeaveRepository`):**
  - Same-day overlapping time-off leaves (`FULL` vs any fraction, or duplicate `FIRST_HALF`/`SECOND_HALF`) are blocked; non-overlapping `FIRST_HALF` + `SECOND_HALF` on the same date are allowed when no worked/open attendance exists.
  - `FULL`-day time-off leave (or combined `FIRST_HALF + SECOND_HALF` reaching 1.0 day) is blocked on dates with `OPEN`, `PRESENT`, `HALF_DAY`, or `WORK_ON_OFF_DAY` attendance; a single half-day leave is permitted alongside attendance.
  - `COMP_OFF_EARNED` is a credit entry (not time off) and coexists cleanly with `WORK_ON_OFF_DAY` attendance and same-day leaves.
  - `CUSTOM` leave requires a non-blank `customTypeName`.
  - All mutations enforce non-archived profile state, effective-dated policy coverage on the entry date, `compOffEnabled` for comp-off types, same-profile ownership for linked attendance sessions, and read-only `FINALIZED` / `RECONCILED` salary-cycle locks.
- **Transactional Audit Trail (`LeaveAuditHelper`):**
  - Every `addLeaveWithAudit`, `earnCompOffFromAttendanceWithAudit`, `updateLeaveWithAudit`, and `removeLeaveWithAudit` executes inside Room `withTransaction` and atomically writes an `AuditLogEntry` (`AuditEntityType.LEAVE`) with complete JSON snapshots:
    - Creates write `AuditAction.CREATE` with `source` (`LEAVE_ENTRY`, `MANUAL_COMP_OFF_CREDIT`, or `ATTENDANCE_COMP_OFF_CREDIT`) and `after` snapshot.
    - Edits require a non-blank audit reason and write `AuditAction.CORRECT` with full `before` and `after` snapshots.
    - Removals require a non-blank audit reason, write `AuditAction.CORRECT` with `removed: true` and the full `before` snapshot **before** deleting the row from `leave_records`, permanently preserving the audit record.
- **UI & Navigation Structure:**
  - Keeps the existing five bottom-navigation tabs (`Today`, `Attendance`, `Salary`, `EPFO`, `Profiles`) and adds a **Sessions | Leave & Comp-Off** segmented switch inside the `Attendance` tab.
  - `AttendanceScreen` surfaces a confirmed **"Credit Comp-Off"** button only on eligible, uncredited, unlocked `WORK_ON_OFF_DAY` sessions when the effective policy enables comp-off, and displays a **"Comp-Off Credited"** badge once credited.
  - `LeaveLedgerSection` provides profile and calendar-year filtering (with explicit read-only mode for archived profiles), annual quota progress and over-quota warnings, FIFO comp-off summary with expiring-soon callout, history cards with locked-cycle indicators, and Add/Edit/Remove/Audit dialogs.
- **Schema Status:** Room remains at **version 1** (`1.json` unchanged, `identityHash = 1d942cf0592c684c9e5e63855f597843`) across Phases 1–4; no database migration is required.

## Roadmap Status
- **Phase 0 (`0.1.0`):** Requirements & architecture approved.
- **Phase 1 (`0.2.0`):** Project cleanup, Room schema v1, DataStore, repositories, theme/navigation shell, and baseline JVM/Robolectric tests. *(Complete)*
- **Phase 2 (`0.3.0`):** Work Profiles, Shift Templates, Effective-Dated Policy Versions, Backdated Safeguards, Audit Trail, and verification tests. *(Complete; local Git sync deferred)*
- **Phase 3 (`0.3.0`, version held pending local sync):** Attendance Records, Restart-Safe Open Sessions, Past Session Entry, and Explicit Audit-Logged Corrections. *(Complete; workspace-verified, local Git sync deferred)*
- **Phase 4 (`0.3.0`, version held pending local sync):** Leave & Comp-Off Ledger (pure half-day calculator, FIFO comp-off consumption/expiry, transactional persistence & audit trail, Attendance tab switch & confirmed off-day comp-off crediting). *(Implemented; workspace-verified, local Git sync deferred)*
- **Next — Phase 5:** Salary Cycles, Draft Recalculation & Reconciliation.
- **Upcoming — Phase 6:** EPFO Passbook Verification Tracker.
- **Upcoming — Phase 7:** Offline Export / Import Backup & Hardening.
