package com.example

import com.example.ui.screens.parseClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ParseClockTest {
  @Test
  fun parsesClockStrings() {
    assertEquals(90_000L, parseClock("1:30"))
    assertEquals(90_000L, parseClock("90"))
    assertEquals(3_723_000L, parseClock("1:02:03"))
    assertNull(parseClock("1:75"))
    assertNull(parseClock("abc"))
    assertNull(parseClock(""))
  }
}
