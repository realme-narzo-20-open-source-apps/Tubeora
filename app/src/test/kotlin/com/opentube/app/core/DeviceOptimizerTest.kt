package com.opentube.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceOptimizerTest {

  @Test
  fun narzo20Profile_capsResolutionTo720pAndAvoidsSoftwareAv1() {
    val profile = DeviceOptimizer.buildDeviceProfile(
      model = "RMX2193",
      hardware = "mt6768",
      totalRamMb = 3776L,
      screenWidthPx = 720,
      screenHeightPx = 1600,
      codecSupport = HardwareCodecSupport(avc = true, hevc = true, vp9 = true, av1 = false),
    )

    assertTrue(profile.isLowOrMidRamProfile)
    assertEquals(720, profile.recommendedMaxHeight)
    assertTrue(profile.avoidSoftwareAv1)
    assertTrue(profile.preferHardwareAvc)
    assertEquals(24 * 1024 * 1024, profile.exoTargetBufferBytes)
    assertEquals(0.14, profile.coilMemoryCachePercent, 0.001)
    assertTrue(profile.displayLabel.contains("Narzo 20"))
  }

  @Test
  fun flagshipProfile_allows1080pAndHardwareAv1() {
    val profile = DeviceOptimizer.buildDeviceProfile(
      model = "Pixel 9",
      hardware = "tensor",
      totalRamMb = 12288L,
      screenWidthPx = 1080,
      screenHeightPx = 2400,
      codecSupport = HardwareCodecSupport(avc = true, hevc = true, vp9 = true, av1 = true),
    )

    assertFalse(profile.isLowOrMidRamProfile)
    assertEquals(1080, profile.recommendedMaxHeight)
    assertFalse(profile.avoidSoftwareAv1)
    assertEquals(40 * 1024 * 1024, profile.exoTargetBufferBytes)
  }
}
