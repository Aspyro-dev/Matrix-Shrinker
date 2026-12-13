package dev.aspyro.shrinker

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.content.FileProvider
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w392dp-h852dp-xxhdpi")
class StudioTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun startupAndOptions() {
        ui.onNodeWithText("Choose a video").assertIsDisplayed()
        ui.onNodeWithText("5 MB").performClick()
        ui.onNodeWithText("Video & audio").performClick()
        ui.onNodeWithText("Mute").performClick()
        ui.onNodeWithText("540p").performClick()
        ui.onNodeWithText("24 fps").performClick()
        ui.onNodeWithText("Apply settings").performScrollTo().performClick()
        ui.runOnIdle {
            assertEquals(Options(5 * MB, Audio.MUTE, 540, 24), ui.activity.studio.options)
            assertEquals(ui.activity.studio.options, Studio(ui.activity.application).options)
        }
    }

    @Test fun customLimitsUseDecimalMegabytes() {
        ui.onNodeWithText("Custom").performClick()
        val field = ui.onNode(hasSetTextAction())
        field.performTextReplacement("10")
        ui.onNodeWithText("Apply limit").assertIsNotEnabled()
        field.performTextReplacement("6,8")
        ui.onNodeWithText("Apply limit").performClick()
        ui.runOnIdle { assertEquals(6_800_000L, ui.activity.studio.options.target) }
    }

    @Test fun usageIsValidatedAndVisible() {
        ui.onNodeWithContentDescription("Data usage").performClick()
        ui.onNodeWithText("Enter account usage").performScrollTo().performClick()
        val fields = ui.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("75")
        fields[1].performTextInput("25")
        ui.onNodeWithText("Replace local totals").assertIsNotEnabled()
        fields[1].performTextReplacement("300")
        ui.onNodeWithText("Replace local totals").performScrollTo().performClick()
        ui.onNodeWithText("25").assertExists()
        ui.onNodeWithText("200").assertExists()
    }

    @Test fun onlyConfirmedSendsAreCountedOnceAndRespectedOnReshare() {
        ui.runOnIdle {
            val model = ui.activity.studio
            val file = File(ui.activity.cacheDir, "exports/sample.mp4").apply { writeBytes(ByteArray(500_000)) }
            model.output = Clip(file, file.name, Source(file.length(), 500, 300, 240, false, true), null)
            assertTrue(model.beginShare())
            model.confirm(false)
            assertTrue(model.entries.isEmpty())
            assertTrue(model.beginShare())
            model.confirm(true)
            model.confirm(true)
            assertEquals(625_000L, model.entries.single().period)
            assertEquals(model.entries, Studio(ui.activity.application).entries)
            model.replaceUsage(99_500_000L, 400 * MB)
            assertFalse(model.beginShare())
        }
    }

    @Test fun onlyExportsAreShareableAndReadOnly() {
        val ctx = ui.activity
        val file = File(ctx.cacheDir, "exports/sample.mp4")
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        val intent = ctx.shareIntent(uri)
        assertEquals("content", uri.scheme)
        assertEquals(Intent.ACTION_SEND, intent.action)
        assertEquals("video/mp4", intent.type)
        assertEquals(uri, intent.clipData?.getItemAt(0)?.uri)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, intent.flags)
        assertThrows(IllegalArgumentException::class.java) {
            FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(ctx.cacheDir, "imports/private.mp4"))
        }
        assertFalse(intent.data == Uri.fromFile(file))
    }

    @Test @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun narrowLayoutScrollsToUsage() {
        ui.onNodeWithText("Estimated data left").performScrollTo().performClick()
        ui.onNodeWithText("Data usage").assertIsDisplayed()
    }
}
