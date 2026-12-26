package com.example

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AuroraDatabase
import com.example.data.AuroraRepository
import com.example.data.EncryptedSettingsStore
import com.example.data.ModelSlotEntity
import com.example.projects.ProjectTeamRunner
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [36])
class AuroraV21RobolectricTest {

    private lateinit var db: AuroraDatabase
    private lateinit var repo: AuroraRepository

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db = Room.inMemoryDatabaseBuilder(ctx, AuroraDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = AuroraRepository(db.auroraDao())
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun settingsStore_persistsV21OrchestrationInfStepsAndSounds() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val store = EncryptedSettingsStore(ctx)
        store.update {
            it.copy(
                infiniteSteps = true,
                stepDelayMs = 1000L,
                messageSoundPreset = "game_fanfare",
                grokBotEnabled = true,
                skydiveEnabled = true,
                visionModel = "vision-test-model",
                fallbackModel = "fallback-test-model",
                omniBlobVariantSeed = 1234567L,
            )
        }
        val reloaded = EncryptedSettingsStore(ctx).settings.value
        assertTrue(reloaded.infiniteSteps)
        assertEquals(1000L, reloaded.stepDelayMs)
        assertEquals("game_fanfare", reloaded.messageSoundPreset)
        assertTrue(reloaded.grokBotEnabled)
        assertTrue(reloaded.skydiveEnabled)
        assertEquals("vision-test-model", reloaded.visionModel)
        assertEquals("fallback-test-model", reloaded.fallbackModel)
        assertEquals(1234567L, reloaded.omniBlobVariantSeed)
    }

    @Test
    fun roomV4_projectBotsEnforce5SubAnd1NanoLimitAndShareLogs() = runBlocking {
        val pid = ProjectTeamRunner.createProjectWithDefaultSquad(
            repository = repo,
            name = "projectGame",
            goal = "Build a neon arcade game",
            useGameStudioDefaults = true,
        )
        val initialBots = repo.getProjectBots(pid)
        assertEquals(4, initialBots.size)
        val dev = initialBots.first { it.name == "Dev" }

        // Main model Dev can summon exactly 5 SubModels
        var firstSub: com.example.data.ProjectBotEntity? = null
        for (i in 1..5) {
            val res = ProjectTeamRunner.summonSubBot(repo, pid, "Sub$i", "Helper", "Task $i", dev.name, parentTier = dev.tier)
            assertTrue("Expected Sub$i to succeed", res.isSuccess)
            if (i == 1) firstSub = res.getOrNull()
        }
        val sixth = ProjectTeamRunner.summonSubBot(repo, pid, "Sub6", "Helper", "Task 6", dev.name, parentTier = dev.tier)
        assertFalse("6th SubModel should be rejected", sixth.isSuccess)

        // SubModel can summon exactly 1 NanoModel
        val sub = firstSub!!
        assertEquals(1, sub.tier)
        val nano1 = ProjectTeamRunner.summonSubBot(repo, pid, "Nano1", "Micro", "Tiny task", sub.name, parentTier = sub.tier)
        assertTrue(nano1.isSuccess)
        assertEquals(2, nano1.getOrNull()!!.tier)
        val nano2 = ProjectTeamRunner.summonSubBot(repo, pid, "Nano2", "Micro", "Too many", sub.name, parentTier = sub.tier)
        assertFalse("2nd NanoModel should be rejected", nano2.isSuccess)

        // NanoModel cannot summon anything further
        val childOfNano = ProjectTeamRunner.summonSubBot(repo, pid, "Leaf", "Leaf", "No", nano1.getOrNull()!!.name, parentTier = 2)
        assertFalse(childOfNano.isSuccess)

        val logs = repo.getProjectLogs(pid)
        assertTrue("Expected shared team logs to record all summons", logs.size >= 7)

        // ModelSlotEntity CRUD check
        val slotId = repo.addModelSlot(ModelSlotEntity(slotName = "Coder", role = "Coder", baseUrl = "https://api.example.com/v1", modelId = "coder-1", blobVariantSeed = 777L))
        assertTrue(slotId > 0)
        assertEquals(1, repo.getAllModelSlots().size)
    }

    @Test
    fun roomV4_dailyContextPersistsAndClears() = runBlocking {
        repo.appendDailyContext("user", "First event")
        repo.appendDailyContext("tool", "Second event")
        assertEquals(2, repo.getDailyContextEntries().size)
        repo.clearDailyContext()
        assertEquals(0, repo.getDailyContextEntries().size)
    }
}
