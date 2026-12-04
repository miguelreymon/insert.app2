package com.example

import com.example.data.RomManager
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun romRetentionLimit_is500Mb() {
    assertEquals(500L * 1024L * 1024L, RomManager.MAX_PERMANENT_ROM_BYTES)
  }

  @Test
  fun dashboardJson_isPresentAndNonEmpty() {
    val file = File("src/main/assets/dashboard/dashboard_data.json")
    assertTrue("dashboard_data.json should exist", file.exists() && file.length() > 1000L)
  }
}
