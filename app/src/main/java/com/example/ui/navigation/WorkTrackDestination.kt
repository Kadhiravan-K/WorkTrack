package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Today
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.Today
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

enum class WorkTrackDestination(
  val route: String,
  @StringRes val labelRes: Int,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
  val testTag: String
) {
  TODAY(
    route = "today",
    labelRes = R.string.nav_today,
    selectedIcon = Icons.Filled.Today,
    unselectedIcon = Icons.Outlined.Today,
    testTag = "nav_item_today"
  ),
  ATTENDANCE(
    route = "attendance",
    labelRes = R.string.nav_attendance,
    selectedIcon = Icons.Filled.CalendarMonth,
    unselectedIcon = Icons.Outlined.CalendarMonth,
    testTag = "nav_item_attendance"
  ),
  SALARY(
    route = "salary",
    labelRes = R.string.nav_salary,
    selectedIcon = Icons.Filled.AccountBalanceWallet,
    unselectedIcon = Icons.Outlined.AccountBalanceWallet,
    testTag = "nav_item_salary"
  ),
  EPFO(
    route = "epfo",
    labelRes = R.string.nav_epfo,
    selectedIcon = Icons.Filled.Savings,
    unselectedIcon = Icons.Outlined.Savings,
    testTag = "nav_item_epfo"
  ),
  PROFILES(
    route = "profiles",
    labelRes = R.string.nav_profiles,
    selectedIcon = Icons.Filled.Badge,
    unselectedIcon = Icons.Outlined.Badge,
    testTag = "nav_item_profiles"
  )
}

const val ROUTE_KIT = "kit"
const val ROUTE_COMMUTE = "commute"
