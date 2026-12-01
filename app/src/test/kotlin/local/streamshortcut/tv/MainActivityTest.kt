package local.streamshortcut.tv

import android.app.AlertDialog
import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.VideoView
import android.webkit.WebView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlertDialog
import java.time.Duration

/** Channel screens, saved preferences, player startup, and Android lifecycle behaviour. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35], qualifiers = "land-xhdpi")
class MainActivityTest {
    private var controller: ActivityController<FixtureMainActivity>? = null

    @Before
    fun clearSavedPreferences() {
        val application = RuntimeEnvironment.getApplication()
        application.getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE)
            .edit().clear().commit()
        application.getSharedPreferences("FixtureMainActivity", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @After
    fun closeActivity() {
        ShadowAlertDialog.getLatestAlertDialog()?.dismiss()
        controller?.pause()?.stop()?.destroy()
    }

    @Test
    fun firstLaunchOffersRomanianAndEnglish() {
        launchActivity()

        val dialog: AlertDialog = ShadowAlertDialog.getLatestAlertDialog()
        assertTrue(dialog.isShowing)
        assertEquals("Română", dialog.listView.adapter.getItem(0))
        assertEquals("English", dialog.listView.adapter.getItem(1))
    }

    @Test
    fun savedEnglishShowsChannelMenuWithoutFirstLaunchChooser() {
        saveLanguage("en")
        val activity = launchActivity()

        assertTrue(visibleTexts(activity).contains("Settings"))
        assertFalse(ShadowAlertDialog.getLatestAlertDialog()?.isShowing == true)
    }

    @Test
    fun savedRomanianUsesRomanianMenuStrings() {
        saveLanguage("ro")
        val activity = launchActivity()

        assertTrue(visibleTexts(activity).contains("Setări"))
        assertTrue(visibleTexts(activity).contains("Televiziune în direct din România"))
    }

    @Test
    fun searchCanFilterTheRealCatalogueAndClearTheFilter() {
        saveLanguage("en")
        val activity = launchActivity()
        val search = descendants(activity.window.decorView).filterIsInstance<EditText>().single()

        search.setText("  SaMpLe LiVe  ")
        assertTrue(visibleTexts(activity).contains("Sample Live"))
        assertFalse(visibleTexts(activity).contains("Sample Web"))

        search.setText("no-channel-has-this-name")
        assertTrue(visibleTexts(activity).contains("No channels found. Try another name."))

        search.setText("")
        assertTrue(visibleTexts(activity).contains("Sample Web"))
    }

    @Test
    fun firstLaunchLanguageChoiceIsSaved() {
        val activity = launchActivity()
        val chooser = ShadowAlertDialog.getLatestAlertDialog()

        shadowOf(chooser).clickOnItem(1)

        assertEquals("en", AppLanguage.selected(activity))
        assertFalse(chooser.isShowing)
    }

    @Test
    fun settingsCanChangeLanguageAfterFirstLaunch() {
        saveLanguage("en")
        val activity = launchActivity()
        val settingsButton = descendants(activity.window.decorView)
            .filterIsInstance<TextView>().single { view -> view.text == "Settings" }
        settingsButton.performClick()
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)

        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)

        assertEquals("ro", AppLanguage.selected(activity))
    }

    @Test
    fun holdingOkOnMenuTileOpensOptionsWithoutStartingPlayback() {
        saveLanguage("en")
        val activity = launchActivity()
        val tile = watchButton(activity, "sample-web")
        tile.requestFocus()

        sendSelectPress(tile, durationMillis = 800)

        val dialog = ShadowAlertDialog.getLatestAlertDialog()
        assertEquals("Sample Web", shadowOf(dialog).title)
        assertEquals("Add to favourites", dialog.listView.adapter.getItem(0))
        assertEquals("about:blank", shadowOf(webPlayer(activity)).lastLoadedUrl)
    }

    @Test
    fun favouritePersistsAcrossActivityRecreationAndCanBeRemoved() {
        saveLanguage("en")
        val activity = launchActivity()
        watchButton(activity, "sample-web").performLongClick()
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)

        assertTrue(activity.getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE)
            .getStringSet("favourites", emptySet()).orEmpty().contains("sample-web"))

        val activityController = requireNotNull(controller)
        activityController.recreate()
        val recreated = activityController.get()
        val menu = descendants(recreated.window.decorView).filterIsInstance<ChannelMenu>().single()
        val catalogue = loadCatalogue(recreated)
        val channel = catalogue.single { it.id == "sample-web" }
        assertTrue(menu.isFavourite(channel))

        menu.toggleFavourite(channel)
        assertFalse(menu.isFavourite(channel))
        assertFalse(recreated.getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE)
            .getStringSet("favourites", emptySet()).orEmpty().contains("sample-web"))
    }

    @Test
    fun selectingWebChannelLoadsItsSavedSourceAndChangingSourcePersistsIt() {
        saveLanguage("en")
        val activity = launchActivity()
        activity.getPreferences(Context.MODE_PRIVATE).edit().putInt("source:sample-web", 1).commit()

        watchButton(activity, "sample-web").performClick()
        assertEquals("https://channels.example/sample", shadowOf(webPlayer(activity)).lastLoadedUrl)

        openPlaybackOptions(activity)
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(1)
        shadowOf(ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(0)

        assertEquals("https://channels.example/sample-hd", shadowOf(webPlayer(activity)).lastLoadedUrl)
        assertEquals(0, activity.getPreferences(Context.MODE_PRIVATE).getInt("source:sample-web", -1))
    }

    @Test
    fun nativeChannelUsesNativePlayerAndBackStopsIt() {
        saveLanguage("en")
        val activity = launchActivity()

        watchButton(activity, "sample-live").performClick()

        val nativePlayer = descendants(activity.window.decorView).filterIsInstance<VideoView>().single()
        assertEquals("https://streams.example/live.m3u8", shadowOf(nativePlayer).videoURIString)
        assertEquals(View.VISIBLE, nativePlayer.visibility)
        assertEquals(View.GONE, webPlayer(activity).visibility)

        @Suppress("DEPRECATION")
        activity.onBackPressed()

        assertEquals(View.GONE, nativePlayer.visibility)
        assertTrue(visibleTexts(activity).contains("Settings"))
    }

    @Test
    fun playerIframeLoadsWithOriginalPageAsRefererAndPlayingHidesLoadingScreen() {
        saveLanguage("en")
        val activity = launchActivity()
        watchButton(activity, "sample-web").performClick()
        val web = webPlayer(activity)
        val shadowWeb = shadowOf(web)

        advancePlaybackPoll()
        shadowWeb.lastEvaluatedJavascriptCallback.onReceiveValue("\"https://player.example/embed\"")

        assertEquals("https://player.example/embed", shadowWeb.lastLoadedUrl)
        assertEquals("https://channels.example/sample-hd", shadowWeb.lastAdditionalHttpHeaders["Referer"])

        advancePlaybackPoll()
        shadowWeb.lastEvaluatedJavascriptCallback.onReceiveValue("\"playing\"")

        assertEquals(View.GONE, loadingOverlay(activity).visibility)
    }

    @Test
    fun callbackFromAbandonedChannelCannotLoadItsPlayerOverTheNextChannel() {
        saveLanguage("en")
        val activity = launchActivity()
        watchButton(activity, "sample-web").performClick()
        advancePlaybackPoll()
        val oldCallback = shadowOf(webPlayer(activity)).lastEvaluatedJavascriptCallback

        @Suppress("DEPRECATION")
        activity.onBackPressed()
        watchButton(activity, "sample-extra").performClick()
        oldCallback.onReceiveValue("\"https://old-player.example/embed\"")

        assertEquals("https://channels.example/extra", shadowOf(webPlayer(activity)).lastLoadedUrl)
    }

    @Test
    fun streamTimeoutShowsErrorAndTapRetriesTheSameSource() {
        saveLanguage("en")
        val activity = launchActivity()
        watchButton(activity, "sample-live").performClick()

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(46))

        assertTrue(visibleTexts(activity).contains("No signal this time"))
        sendSelectPress(activity.window.decorView, durationMillis = 100, activity = activity)
        assertTrue(visibleTexts(activity).contains("Tuning in"))
    }

    @Test
    fun playbackSourceAndSearchSurviveActivityRecreation() {
        saveLanguage("en")
        val activity = launchActivity()
        val search = descendants(activity.window.decorView).filterIsInstance<EditText>().single()
        search.setText("Sample Web")
        watchButton(activity, "sample-web").performClick()

        val activityController = requireNotNull(controller)
        activityController.recreate()
        val recreated = activityController.get()

        assertEquals("https://channels.example/sample-hd", shadowOf(webPlayer(recreated)).lastLoadedUrl)
        @Suppress("DEPRECATION")
        recreated.onBackPressed()
        val restoredSearch = descendants(recreated.window.decorView).filterIsInstance<EditText>().single()
        assertEquals("Sample Web", restoredSearch.text.toString())
    }

    private fun watchButton(activity: MainActivity, channelId: String): View {
        return descendants(activity.window.decorView).first { view -> view.tag == channelId && view.isClickable }
    }

    private fun webPlayer(activity: MainActivity): WebView {
        return descendants(activity.window.decorView).filterIsInstance<WebView>().single()
    }

    private fun loadingOverlay(activity: MainActivity): LoadingOverlay {
        return descendants(activity.window.decorView).filterIsInstance<LoadingOverlay>().single()
    }

    private fun openPlaybackOptions(activity: MainActivity) {
        activity.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_O))
    }

    private fun advancePlaybackPoll() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    private fun sendSelectPress(view: View, durationMillis: Long, activity: MainActivity? = null) {
        val started = SystemClock.uptimeMillis()
        val down = KeyEvent(started, started, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)
        val up = KeyEvent(started, started + durationMillis, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0)
        if (activity != null) {
            activity.dispatchKeyEvent(down)
            activity.dispatchKeyEvent(up)
        } else {
            view.dispatchKeyEvent(down)
            view.dispatchKeyEvent(up)
        }
    }

    private fun loadCatalogue(context: Context): List<Channel> {
        return ChannelCatalogue.parse(TestCatalogue.json())
    }

    private fun launchActivity(): MainActivity {
        val activityController = Robolectric.buildActivity(FixtureMainActivity::class.java)
        controller = activityController
        return activityController.setup().visible().get()
    }

    private fun saveLanguage(code: String) {
        RuntimeEnvironment.getApplication()
            .getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE)
            .edit().putString("language", code).commit()
    }

    private fun visibleTexts(activity: MainActivity): List<String> {
        return descendants(activity.window.decorView).filterIsInstance<TextView>()
            .filter { view -> view.isShown }.map { view -> view.text.toString() }
    }

    private fun descendants(view: View): List<View> {
        val result = mutableListOf(view)
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                result.addAll(descendants(view.getChildAt(index)))
            }
        }
        return result
    }
}
