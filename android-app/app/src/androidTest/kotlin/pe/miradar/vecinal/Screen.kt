package pe.miradar.vecinal

import android.Manifest
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import java.io.File

typealias AppRule = AndroidComposeTestRule<ActivityScenarioRule<MainActivity>, MainActivity>

fun grantPermissions(): GrantPermissionRule = GrantPermissionRule.grant(
    *listOfNotNull(
        Manifest.permission.ACCESS_FINE_LOCATION,
        Manifest.permission.ACCESS_COARSE_LOCATION,
        Manifest.permission.POST_NOTIFICATIONS.takeIf { Build.VERSION.SDK_INT >= 33 },
    ).toTypedArray(),
)

@OptIn(ExperimentalTestApi::class)
fun AppRule.waitFor(text: String, seconds: Long = 20) =
    waitUntilAtLeastOneExists(hasText(text, substring = true), seconds * 1000)

fun AppRule.tap(text: String) {
    onNodeWithText(text).performClick()
}

fun AppRule.scrollAndTap(text: String) {
    onNodeWithText(text).performScrollTo().performClick()
}

fun AppRule.fill(label: String, value: String) {
    onNode(hasText(label) and hasSetTextAction()).performScrollTo().performTextInput(value)
}

/** Guarda la pantalla para revisarla a ojo después. */
fun AppRule.shoot(name: String, settleMs: Long = 1500): Bitmap {
    waitForIdle()
    Thread.sleep(settleMs)
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val full = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
    val small = Bitmap.createScaledBitmap(full, 480, 480 * full.height / full.width, true)
    val folder = File(instrumentation.targetContext.filesDir, "capturas").apply { mkdirs() }
    File(folder, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 70, it) }
    return small
}

/** Puntos del color dado entre la barra de arriba y los botones de abajo. */
fun Bitmap.countOnMap(color: Int): Int =
    (height / 5 until height * 7 / 10).sumOf { y -> (0 until width).count { x -> getPixel(x, y) == color } }
