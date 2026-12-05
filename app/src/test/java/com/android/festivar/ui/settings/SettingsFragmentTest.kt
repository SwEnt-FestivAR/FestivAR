// Co-authored-by: Copilot <223556219+Copilot@users.noreply.github.com>
package com.android.festivar.ui.settings

import android.content.SharedPreferences
import android.os.Bundle
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.preference.DropDownPreference
import androidx.preference.PreferenceManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.android.festivar.R
import com.android.festivar.SettingsActivity
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric

@RunWith(AndroidJUnit4::class)
class SettingsFragmentTest {
  /** Breaks if light, dark, system or an unknown theme maps to the wrong night mode. */
  @Test
  fun themePreferenceAppliesSelectedNightMode() {
    assertEquals(AppCompatDelegate.MODE_NIGHT_NO, nightModeForTheme("light"))
    assertEquals(AppCompatDelegate.MODE_NIGHT_YES, nightModeForTheme("dark"))
    assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, nightModeForTheme("system"))
    assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, nightModeForTheme("unknown"))
  }

  /**
   * Breaks if fr or en does not give its locale, or system or an unsupported code gives a non-empty
   * list.
   */
  @Test
  fun localeFromStringElseBranch() {
    assertEquals(LocaleListCompat.forLanguageTags("fr"), localeFromString("fr"))
    assertEquals(LocaleListCompat.forLanguageTags("en"), localeFromString("en"))
    assertEquals(LocaleListCompat.getEmptyLocaleList(), localeFromString("system"))
    assertEquals(LocaleListCompat.getEmptyLocaleList(), localeFromString("de"))
  }

  /** Breaks if a theme or a language maps to the wrong night mode or locale list. */
  @Test
  fun settingsFragmentMapsThemeAndLanguagePreferences() {
    assertEquals(AppCompatDelegate.MODE_NIGHT_NO, nightModeForTheme("light"))
    assertEquals(AppCompatDelegate.MODE_NIGHT_YES, nightModeForTheme("dark"))
    assertEquals(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM, nightModeForTheme("system"))
    assertEquals(LocaleListCompat.forLanguageTags("fr"), localeFromString("fr"))
    assertEquals(LocaleListCompat.forLanguageTags("en"), localeFromString("en"))
    assertEquals(LocaleListCompat.getEmptyLocaleList(), localeFromString("system"))
  }

  /**
   * Breaks if choosing a theme does not apply its night mode, or a value that is not text is
   * accepted.
   */
  @Test
  fun changingThemePreferenceAppliesSelectedNightMode() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val fragment =
        activity.supportFragmentManager.findFragmentById(R.id.settings_container)
            as SettingsFragment
    val preference = fragment.findPreference<DropDownPreference>("theme")

    assertTrue(preference?.callChangeListener("dark") == true)
    assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())

    // Test non-string value returns false
    assertFalse(preference?.callChangeListener(123) == true)
  }

  /**
   * Breaks if choosing a language does not apply its locale, or a value that is not text is
   * accepted.
   */
  @Test
  fun changingLanguagePreferenceAppliesSelectedLocale() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val fragment =
        activity.supportFragmentManager.findFragmentById(R.id.settings_container)
            as SettingsFragment
    val preference = fragment.findPreference<DropDownPreference>("language")

    assertTrue(preference?.callChangeListener("fr") == true)
    assertEquals(LocaleListCompat.forLanguageTags("fr"), AppCompatDelegate.getApplicationLocales())

    // Test non-string value returns false
    assertFalse(preference?.callChangeListener(456) == true)
  }

  /**
   * Breaks if the saved theme and language are not applied at startup without opening the settings.
   */
  @Test
  fun savedPreferencesApplyWithoutOpeningSettings() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fr"))
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    PreferenceManager.getDefaultSharedPreferences(activity)
        .edit()
        .putString("theme", "dark")
        .putString("language", "fr")
        .commit()

    applySavedSettings(activity)

    assertEquals(AppCompatDelegate.MODE_NIGHT_YES, AppCompatDelegate.getDefaultNightMode())
    assertEquals(LocaleListCompat.forLanguageTags("fr"), AppCompatDelegate.getApplicationLocales())
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
  }

  /** Breaks if app locales reset to the system do not store system as the language. */
  @Test
  fun resetToSystemClearsStoredLanguagePreferenceAndAppliesSystemLocale() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    PreferenceManager.getDefaultSharedPreferences(activity)
        .edit()
        .putString("language", "fr")
        .commit()
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())

    applySavedSettings(activity)

    val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
    assertEquals("system", prefs.getString("language", null))
    assertEquals(LocaleListCompat.getEmptyLocaleList(), AppCompatDelegate.getApplicationLocales())
  }

  /** Breaks if the settings fragment crashes when the saved preferences are empty. */
  @Test
  fun settingsFragmentWithNullPreferencesInSharedPreferences() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    PreferenceManager.getDefaultSharedPreferences(activity).edit().clear().commit()

    val fragment =
        activity.supportFragmentManager.findFragmentById(R.id.settings_container)
            as SettingsFragment
    fragment.onCreatePreferences(null, null)
  }

  /** Breaks if the language preference does not show the active app locale when created. */
  @Test
  fun settingsFragmentSyncsWithAppLocalesOnCreate() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("fr"))
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val fragment =
        activity.supportFragmentManager.findFragmentById(R.id.settings_container)
            as SettingsFragment
    val preference = fragment.findPreference<DropDownPreference>("language")

    assertEquals("fr", preference?.value)

    // Reset application locales
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
  }

  /** Breaks if applying the saved settings does not store the active app locale as the language. */
  @Test
  fun applySavedSettingsSyncsSystemLocaleToPreferences() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    PreferenceManager.getDefaultSharedPreferences(activity).edit().clear().commit()

    applySavedSettings(activity)

    val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
    assertEquals("en", prefs.getString("language", null))

    // Reset application locales
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
  }

  /** Breaks if the language preference is not system when the app locales are empty. */
  @Test
  fun settingsFragmentDefaultsToSystemWhenLocalesAreEmpty() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val fragment =
        activity.supportFragmentManager.findFragmentById(R.id.settings_container)
            as SettingsFragment
    val preference = fragment.findPreference<DropDownPreference>("language")

    assertEquals("system", preference?.value)
  }

  /** Breaks if the language preference does not show a non-empty app locale when created. */
  @Test
  fun settingsFragmentReflectsNonEmptyLocalesOnCreate() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("en"))
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val fragment =
        activity.supportFragmentManager.findFragmentById(R.id.settings_container)
            as SettingsFragment
    val preference = fragment.findPreference<DropDownPreference>("language")

    assertEquals("en", preference?.value)
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
  }

  /** Breaks if a saved system language sets an app locale instead of keeping them empty. */
  @Test
  fun applySavedSettingsWithSystemOrDefaultLanguage() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    PreferenceManager.getDefaultSharedPreferences(activity)
        .edit()
        .putString("language", "system")
        .commit()
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())

    applySavedSettings(activity)

    assertEquals(LocaleListCompat.getEmptyLocaleList(), AppCompatDelegate.getApplicationLocales())
  }

  /** Breaks if the settings fragment crashes when it has no language preference. */
  @Test
  fun settingsFragmentWithNullLanguagePreference() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val fragment = NullLanguageSettingsFragment()
    activity.supportFragmentManager
        .beginTransaction()
        .replace(R.id.settings_container, fragment)
        .commitNow()
  }

  /** Breaks if an unsupported app locale is stored as the language. */
  @Test
  fun applySavedSettingsWithUnsupportedLocale() {
    AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("de"))
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    PreferenceManager.getDefaultSharedPreferences(activity).edit().clear().commit()

    applySavedSettings(activity)

    val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
    assertFalse(prefs.contains("language"))

    AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
  }

  /** Breaks if a locale without a language code crashes the fragment or is not shown as system. */
  @Test
  fun settingsFragmentWithNullLocaleLanguage() {
    mockkStatic(AppCompatDelegate::class)
    val mockLocaleList = mockk<LocaleListCompat>(relaxed = true)
    val mockLocale = mockk<Locale>(relaxed = true)
    every { AppCompatDelegate.getApplicationLocales() } returns mockLocaleList
    every { mockLocaleList.isEmpty } returns false
    every { mockLocaleList.get(0) } returns mockLocale
    every { mockLocale.language } returns (null as String?)

    try {
      val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
      val fragment =
          activity.supportFragmentManager.findFragmentById(R.id.settings_container)
              as SettingsFragment
      val preference = fragment.findPreference<DropDownPreference>("language")
      assertEquals("system", preference?.value)
    } finally {
      unmockkStatic(AppCompatDelegate::class)
    }
  }

  /** Breaks if applying the saved settings crashes when the stored language is null. */
  @Test
  fun applySavedSettingsWithNullPreferenceString() {
    val activity = Robolectric.buildActivity(SettingsActivity::class.java).setup().get()
    val mockPrefs = mockk<SharedPreferences>(relaxed = true)
    every { mockPrefs.getString("theme", "system") } returns "system"
    every { mockPrefs.contains("language") } returns true
    every { mockPrefs.getString("language", "system") } returns null

    mockkStatic(PreferenceManager::class)
    try {
      every { PreferenceManager.getDefaultSharedPreferences(any()) } returns mockPrefs
      applySavedSettings(activity)
    } finally {
      unmockkStatic(PreferenceManager::class)
    }
  }

  /** Breaks if applying the saved settings crashes on a locale without a language code. */
  @Test
  fun applySavedSettingsWithNullLocaleLanguage() {
    mockkStatic(AppCompatDelegate::class)
    val mockLocaleList = mockk<LocaleListCompat>(relaxed = true)
    val mockLocale = mockk<Locale>(relaxed = true)
    every { AppCompatDelegate.getApplicationLocales() } returns mockLocaleList
    every { mockLocaleList.isEmpty } returns false
    every { mockLocaleList.get(0) } returns mockLocale
    every { mockLocale.language } returns (null as String?)

    try {
      applySavedSettings(Robolectric.buildActivity(SettingsActivity::class.java).setup().get())
    } finally {
      unmockkStatic(AppCompatDelegate::class)
    }
  }
}

class NullLanguageSettingsFragment : SettingsFragment() {
  override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
    preferenceScreen = preferenceManager.createPreferenceScreen(requireContext())
  }
}
