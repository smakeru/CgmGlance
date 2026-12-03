package ro.smakeru.cgmglance.wear

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.ContextThemeWrapper
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Tests both the legacy starting window and the Android 12+ platform splash resources. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WearLaunchThemeTest {
    private fun themed(): Context =
        ContextThemeWrapper(RuntimeEnvironment.getApplication(), R.style.Theme_CgmGlance_Wear)

    private fun resourceFor(
        context: Context,
        attr: Int,
    ): Int {
        val values = context.obtainStyledAttributes(intArrayOf(attr))
        return try {
            values.getResourceId(0, 0)
        } finally {
            values.recycle()
        }
    }

    @Test
    @Config(sdk = [30], qualifiers = "notnight")
    fun `legacy launch has a black background and centered 48dp icon even in light mode`() {
        val context = themed()
        val background = context.getDrawable(resourceFor(context, android.R.attr.windowBackground))!!
        val bitmap = Bitmap.createBitmap(240, 240, Bitmap.Config.ARGB_8888)
        background.setBounds(0, 0, 240, 240)
        background.draw(Canvas(bitmap))
        assertEquals(Color.BLACK, bitmap.getPixel(0, 0))
        assertTrue(bitmap.getPixel(120, 120) != Color.BLACK)
        val density = context.resources.displayMetrics.density
        assertEquals(Color.BLACK, bitmap.getPixel((120 + 25 * density).toInt(), 120))
        assertEquals(
            Color.BLACK,
            context.obtainStyledAttributes(intArrayOf(android.R.attr.colorBackground)).let {
                try {
                    it.getColor(0, Color.WHITE)
                } finally {
                    it.recycle()
                }
            },
        )
    }

    @Test
    @Config(sdk = [33], qualifiers = "notnight")
    fun `modern launch explicitly supplies black splash and brand icon`() {
        val context = themed()
        assertEquals(R.drawable.wear_splash_icon, resourceFor(context, android.R.attr.windowSplashScreenAnimatedIcon))
        val attrs = context.obtainStyledAttributes(intArrayOf(android.R.attr.windowSplashScreenBackground))
        try {
            assertEquals(Color.BLACK, attrs.getColor(0, Color.WHITE))
        } finally {
            attrs.recycle()
        }
    }
}
