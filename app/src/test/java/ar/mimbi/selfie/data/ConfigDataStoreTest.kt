package ar.mimbi.selfie.data

import android.content.Context
import android.os.Environment
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConfigDataStoreTest {

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        context.dataStore.edit { it.clear() }
    }

    @After
    fun tearDown() = runTest {
        context.dataStore.edit { it.clear() }
    }

    @Test
    fun testDefaultConfigWhenDataStoreIsEmpty() = runTest {
        val config = configDataStore.appConfigFlow.first()
        assertNull(config.frontPath)
        assertNull(config.captureBoxPath)
        assertEquals(3, config.countdownSeconds)
        assertEquals(Environment.DIRECTORY_PICTURES + "/selfie", config.destinationPath)
        assertNull(config.inputResolution)
        assertEquals(PreviewFit.FILL, config.previewFit)
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
        assertEquals(DecorationFit.STRETCH, config.decorationFit)
        assertEquals(CoverFit.STRETCH, config.coverFit)
        assertEquals(AppOrientation.PORTRAIT, config.appOrientation)
        assertEquals(CameraFacing.FRONT, config.cameraFacing)
        assertFalse(config.showCameraSwitchButton)
        assertFalse(config.showPrintButton)
        assertEquals(1, config.maxPrintCount)
        assertEquals(0, config.printReq)
        assertTrue(config.allowMultipleCopies)
        assertFalse(config.autoReturnToWelcome)
        assertEquals(10, config.autoReturnSeconds)
        assertEquals(AppLanguage.getDefault(), config.appLanguage)

        assertNull(configDataStore.getActiveTemplateId())
        assertNull(configDataStore.activeTemplateIdFlow.first())
    }

    @Test
    fun testMissingFixedAspectKeyDefaultsToR9_16() = runTest {
        context.dataStore.edit { preferences ->
            preferences[ConfigDataStore.COUNTDOWN_SECONDS] = 5
        }
        val config = configDataStore.appConfigFlow.first()
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
    }

    @Test
    fun testSaveConfigAndLoadRoundTrip() = runTest {
        val initialConfig = AppConfig(
            frontPath = "/path/to/front.jpg",
            captureBoxPath = "/path/to/box.png",
            countdownSeconds = 5,
            destinationPath = "/custom/destination",
            inputResolution = "1920x1080",
            previewFit = PreviewFit.FILL,
            fixedAspect = FixedAspect.R4_3,
            decorationFit = DecorationFit.COVER,
            coverFit = CoverFit.COVER,
            appOrientation = AppOrientation.LANDSCAPE,
            cameraFacing = CameraFacing.BACK,
            showCameraSwitchButton = true,
            showPrintButton = true,
            maxPrintCount = 10,
            printReq = 4,
            allowMultipleCopies = false,
            autoReturnToWelcome = true,
            autoReturnSeconds = 15,
            appLanguage = AppLanguage.SPANISH
        )

        configDataStore.saveConfig(initialConfig)

        val loadedConfig = configDataStore.appConfigFlow.first()
        assertEquals("/path/to/front.jpg", loadedConfig.frontPath)
        assertEquals("/path/to/box.png", loadedConfig.captureBoxPath)
        assertEquals(5, loadedConfig.countdownSeconds)
        assertEquals("/custom/destination", loadedConfig.destinationPath)
        assertEquals("1920x1080", loadedConfig.inputResolution)
        assertEquals(PreviewFit.FILL, loadedConfig.previewFit)
        assertEquals(FixedAspect.R4_3, loadedConfig.fixedAspect)
        assertEquals(DecorationFit.COVER, loadedConfig.decorationFit)
        assertEquals(CoverFit.COVER, loadedConfig.coverFit)
        assertEquals(AppOrientation.LANDSCAPE, loadedConfig.appOrientation)
        assertEquals(CameraFacing.BACK, loadedConfig.cameraFacing)
        assertTrue(loadedConfig.showCameraSwitchButton)
        assertTrue(loadedConfig.showPrintButton)
        assertEquals(10, loadedConfig.maxPrintCount)
        assertEquals(4, loadedConfig.printReq)
        assertFalse(loadedConfig.allowMultipleCopies)
        assertTrue(loadedConfig.autoReturnToWelcome)
        assertEquals(15, loadedConfig.autoReturnSeconds)
        assertEquals(AppLanguage.SPANISH, loadedConfig.appLanguage)
    }

    @Test
    fun testSaveConfigNullRemoval() = runTest {
        val configWithValues = AppConfig(
            frontPath = "/front.png",
            captureBoxPath = "/box.png",
            inputResolution = "1280x720"
        )
        configDataStore.saveConfig(configWithValues)

        val loaded1 = configDataStore.appConfigFlow.first()
        assertEquals("/front.png", loaded1.frontPath)
        assertEquals("/box.png", loaded1.captureBoxPath)
        assertEquals("1280x720", loaded1.inputResolution)

        val configWithNulls = AppConfig(
            frontPath = null,
            captureBoxPath = null,
            inputResolution = null
        )
        configDataStore.saveConfig(configWithNulls)

        val loaded2 = configDataStore.appConfigFlow.first()
        assertNull(loaded2.frontPath)
        assertNull(loaded2.captureBoxPath)
        assertNull(loaded2.inputResolution)
    }

    @Test
    fun testInvalidEnumStringsFallbackToDefaults() = runTest {
        context.dataStore.edit { preferences ->
            preferences[stringPreferencesKey("preview_fit")] = "INVALID_FIT"
            preferences[stringPreferencesKey("fixed_aspect")] = "INVALID_ASPECT"
            preferences[stringPreferencesKey("decoration_fit")] = "INVALID_DECORATION"
            preferences[stringPreferencesKey("cover_fit")] = "INVALID_COVER"
            preferences[stringPreferencesKey("app_orientation")] = "INVALID_ORIENTATION"
        }

        val config = configDataStore.appConfigFlow.first()
        assertEquals(PreviewFit.FILL, config.previewFit)
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
        assertEquals(DecorationFit.STRETCH, config.decorationFit)
        assertEquals(CoverFit.STRETCH, config.coverFit)
        assertEquals(AppOrientation.PORTRAIT, config.appOrientation)
    }

    @Test
    fun testInvalidFixedAspectEnumStringDefaultsToR9_16() = runTest {
        context.dataStore.edit { preferences ->
            preferences[ConfigDataStore.FIXED_ASPECT] = "NON_EXISTENT_ASPECT"
        }

        val config = configDataStore.appConfigFlow.first()
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
    }

    @Test
    fun testFlowReadFailureEmitsDefaultAppConfigWithR9_16() = runTest {
        val failingDataStore = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow {
                throw IOException("DataStore read error")
            }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                throw IOException("DataStore write error")
            }
        }
        val failingConfigDataStore = ConfigDataStore(failingDataStore)
        val config = failingConfigDataStore.appConfigFlow.first()
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
    }

    @Test
    fun testIncrementPrintReqAccumulates() = runTest {
        assertEquals(0, configDataStore.appConfigFlow.first().printReq)

        configDataStore.incrementPrintReq(2)
        assertEquals(2, configDataStore.appConfigFlow.first().printReq)

        configDataStore.incrementPrintReq(3)
        assertEquals(5, configDataStore.appConfigFlow.first().printReq)
    }

    @Test
    fun testActiveTemplateIdGetSetAndFlow() = runTest {
        assertNull(configDataStore.getActiveTemplateId())
        assertNull(configDataStore.activeTemplateIdFlow.first())

        configDataStore.setActiveTemplateId(42)

        assertEquals(42, configDataStore.getActiveTemplateId())
        assertEquals(42, configDataStore.activeTemplateIdFlow.first())
    }

    @Test
    fun testDataStoreCorruptionFallback() = runTest {
        val tempFile = File.createTempFile("test_corrupt", ".preferences_pb")
        try {
            tempFile.writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03, 0xFF.toByte(), 0xFE.toByte()))

            val corruptDataStore = PreferenceDataStoreFactory.create(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                produceFile = { tempFile }
            )
            val isolatedConfigDataStore = ConfigDataStore(corruptDataStore)

            val config = isolatedConfigDataStore.appConfigFlow.first()
            assertEquals(3, config.countdownSeconds)
            assertEquals(PreviewFit.FILL, config.previewFit)

            val updatedConfig = AppConfig(countdownSeconds = 7, previewFit = PreviewFit.FIT)
            isolatedConfigDataStore.saveConfig(updatedConfig)

            val reLoadedConfig = isolatedConfigDataStore.appConfigFlow.first()
            assertEquals(7, reLoadedConfig.countdownSeconds)
            assertEquals(PreviewFit.FIT, reLoadedConfig.previewFit)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun testSaveConfigPasswordProtectedWithoutHashSavesAsFalse() = runTest {
        val invalidPasswordConfig = AppConfig(
            isPasswordProtected = true,
            passwordHash = null,
            passwordSalt = null
        )
        configDataStore.saveConfig(invalidPasswordConfig)

        val loadedConfig = configDataStore.appConfigFlow.first()
        assertFalse(
            "isPasswordProtected should be false when passwordHash is null",
            loadedConfig.isPasswordProtected
        )
    }
}


