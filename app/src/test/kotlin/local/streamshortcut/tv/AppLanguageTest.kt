package local.streamshortcut.tv

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class AppLanguageTest {
    private lateinit var context: Context

    @Before
    fun clearSavedPreferences() {
        context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun firstLaunchHasNoSelectionAndDisplaysEnglishUntilUserChooses() {
        assertEquals("", AppLanguage.selected(context))
        assertEquals("en", AppLanguage.wrap(context).resources.configuration.locales[0].language)
    }

    @Test
    fun bothSupportedLanguagesSurviveReadingBackFromPreferences() {
        for (code in listOf("ro", "en")) {
            AppLanguage.save(context, code)

            assertEquals(code, AppLanguage.selected(context))
            assertEquals(code, AppLanguage.wrap(context).resources.configuration.locales[0].language)
        }
    }

    @Test
    fun unsupportedSavedLanguageTriggersFirstLaunchChoiceAgain() {
        context.getSharedPreferences("romanian-online-tv", Context.MODE_PRIVATE)
            .edit().putString("language", "fr").commit()

        assertEquals("", AppLanguage.selected(context))
        assertEquals("en", AppLanguage.wrap(context).resources.configuration.locales[0].language)
    }

    @Test
    fun tryingToSaveUnsupportedLanguageDoesNotReplaceExistingChoice() {
        AppLanguage.save(context, "ro")

        assertThrows(IllegalArgumentException::class.java) { AppLanguage.save(context, "fr") }

        assertEquals("ro", AppLanguage.selected(context))
    }

    @Test
    fun languageWrappingDoesNotChangeTheOriginalContextConfiguration() {
        val originalLanguage = context.resources.configuration.locales[0].language
        AppLanguage.save(context, "ro")

        val localizedContext = AppLanguage.wrap(context)

        assertEquals("ro", localizedContext.resources.configuration.locales[0].language)
        assertEquals(originalLanguage, context.resources.configuration.locales[0].language)
    }
}
