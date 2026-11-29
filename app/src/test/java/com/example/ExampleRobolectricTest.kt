package com.example

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `app name is WorkTrack and manifest declares zero network permissions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("WorkTrack", context.getString(R.string.app_name))

    val packageInfo = context.packageManager.getPackageInfo(
      context.packageName,
      PackageManager.GET_PERMISSIONS
    )
    val requestedPermissions = packageInfo.requestedPermissions?.toList().orEmpty()
    assertFalse("Offline app must not request INTERNET", requestedPermissions.contains(Manifest.permission.INTERNET))
    assertFalse(
      "Offline app must not request ACCESS_NETWORK_STATE",
      requestedPermissions.contains(Manifest.permission.ACCESS_NETWORK_STATE)
    )
    assertFalse(
      "Notifications must stay deferred in Phase 1",
      requestedPermissions.contains(Manifest.permission.POST_NOTIFICATIONS)
    )
  }
}
