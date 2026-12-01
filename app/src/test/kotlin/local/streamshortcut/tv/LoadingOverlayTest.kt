package local.streamshortcut.tv

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class LoadingOverlayTest {
    private lateinit var controller: ActivityController<Activity>
    private lateinit var overlay: LoadingOverlay

    @Before
    fun attachOverlayToVisibleActivity() {
        controller = Robolectric.buildActivity(Activity::class.java).setup().visible()
        val activity = controller.get()
        overlay = LoadingOverlay(activity)
        activity.setContentView(overlay)
    }

    @After
    fun closeActivity() {
        overlay.hide()
        controller.pause().stop().destroy()
    }

    @Test
    fun loadingShowsChannelAndRotatesHelperAfterItsInterval() {
        overlay.showLoading("Example TV")
        val helpers = overlay.resources.getStringArray(R.array.loading_helpers)
        assertTrue(texts(overlay).contains("Example TV"))
        assertTrue(texts(overlay).contains(helpers[0]))

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(4_500))

        assertTrue(texts(overlay).contains(helpers[1]))
    }

    @Test
    fun pauseStopsHelperRotationAndResumeStartsItAgain() {
        overlay.showLoading("Example TV")
        overlay.pause()
        val helpers = overlay.resources.getStringArray(R.array.loading_helpers)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))
        assertTrue(texts(overlay).contains(helpers[0]))

        overlay.resume()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(4_500))
        assertTrue(texts(overlay).contains(helpers[1]))
    }

    @Test
    fun errorMessageStaysVisibleInsteadOfBeingReplacedByRotatingHelpers() {
        overlay.showLoading("Example TV")
        overlay.showError("Example failure")

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10))

        assertEquals(View.VISIBLE, overlay.visibility)
        assertTrue(texts(overlay).contains("Example failure"))
        assertTrue(texts(overlay).contains(overlay.context.getString(R.string.loading_error_title)))
    }

    @Test
    fun hideRemovesOverlayAndNewAttemptRestoresLoadingText() {
        overlay.showLoading("Old channel")
        overlay.showError("Example failure")
        overlay.hide()
        assertEquals(View.GONE, overlay.visibility)

        overlay.showLoading("New channel")

        assertEquals(View.VISIBLE, overlay.visibility)
        assertTrue(texts(overlay).contains("New channel"))
        assertTrue(texts(overlay).contains(overlay.context.getString(R.string.loading_title)))
    }

    private fun texts(view: View): List<String> {
        val result = mutableListOf<String>()
        if (view is TextView) result.add(view.text.toString())
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) result.addAll(texts(view.getChildAt(index)))
        }
        return result
    }
}
