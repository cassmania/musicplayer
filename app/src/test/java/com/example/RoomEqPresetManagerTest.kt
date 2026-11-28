package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.MacAmpDatabase
import com.example.data.MusicRepository
import com.example.data.SettingsStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RoomEqPresetManagerTest {
  private lateinit var context: Context
  private lateinit var db: MacAmpDatabase
  private lateinit var repository: MusicRepository

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    MacAmpDatabase.clearInstanceForTesting()
    db =
      Room.inMemoryDatabaseBuilder(context, MacAmpDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    repository = MusicRepository(context, db, SettingsStore(context))
  }

  @After
  fun tearDown() {
    db.close()
    MacAmpDatabase.clearInstanceForTesting()
  }

  @Test
  fun saveUpdateRenameAndDeleteEqProfile_persistsAndStreamsViaRoomFlow() = runTest {
    val rawBands = listOf(22f, 6.5f, 3f, 0f, -2.5f, 1f, 4f, 6f, 8.5f, -20f)
    val saved =
      repository.saveUserEqPreset(
        name = "  Late Night Warmth  ",
        bands10 = rawBands,
        bassBoost = 1200,
        virtualizer = 450,
        reverbIndex = 3,
        is10BandMode = true,
      )

    assertTrue(saved.isUserCustom)
    assertEquals("Late Night Warmth", saved.nameEn)
    assertEquals(15f, saved.bands10[0], 0.001f)
    assertEquals(-15f, saved.bands10[9], 0.001f)
    assertEquals(1000, saved.bassBoost)
    assertEquals(450, saved.virtualizer)
    assertEquals(3, saved.reverbIndex)
    assertTrue(saved.is10BandPreferred)

    val listAfterCreate = repository.userEqPresetsFlow.first()
    assertEquals(1, listAfterCreate.size)
    assertEquals(saved.id, listAfterCreate.first().id)

    val updated =
      repository.saveUserEqPreset(
        name = "Late Night Warmth",
        bands10 = List(10) { 2f },
        bassBoost = 300,
        virtualizer = 600,
        reverbIndex = 2,
        is10BandMode = false,
        existingId = saved.id,
      )
    assertEquals(saved.id, updated.id)
    assertFalse(updated.is10BandPreferred)

    val listAfterUpdate = repository.userEqPresetsFlow.first()
    assertEquals(1, listAfterUpdate.size)
    assertEquals(300, listAfterUpdate.first().bassBoost)
    assertEquals(2f, listAfterUpdate.first().bands10[4], 0.001f)

    assertFalse(repository.renameUserEqPreset(saved.id, "   "))
    assertTrue(repository.renameUserEqPreset(saved.id, "Studio Midnight"))
    val listAfterRename = repository.userEqPresetsFlow.first()
    assertEquals("Studio Midnight", listAfterRename.first().nameEn)

    repository.deleteUserEqPreset(saved.id)
    assertTrue(repository.userEqPresetsFlow.first().isEmpty())
  }

  @Test
  fun singletonDatabase_opensVersion7WithUserEqPresetsTable() = runTest {
    val singletonDb = MacAmpDatabase.getInstance(context)
    val snapshot = singletonDb.eqPresetDao().getAllUserPresetsSnapshot()
    assertTrue(snapshot.isEmpty())
  }
}
