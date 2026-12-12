package dev.orestegabo.sequovendor

import android.content.SharedPreferences
import dev.orestegabo.sequovendor.feature.settings.AndroidAppPreferencesStore
import dev.orestegabo.sequovendor.feature.settings.AppLanguage
import dev.orestegabo.sequovendor.feature.settings.AppThemePreference
import java.lang.reflect.Proxy
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AndroidAppPreferencesStoreTest {
    @Test
    fun savedAppearanceAndLanguageSurviveRecreatingTheAdapter() = runBlocking {
        val values = mutableMapOf<String, String>()
        val store = AndroidAppPreferencesStore(testPreferences(values))

        AppLanguage.entries.forEach { language ->
            store.saveLanguage(language)
            AppThemePreference.entries.forEach { theme ->
                store.saveThemePreference(theme)

                val restored = AndroidAppPreferencesStore(testPreferences(values))
                assertEquals(language, restored.getLanguage())
                assertEquals(theme, restored.getThemePreference())
                assertEquals(mapOf("language" to language.name, "theme" to theme.name), values)
            }
        }
    }

    @Test
    fun readsExistingKeysAndIgnoresUnrecognizedValues() = runBlocking {
        val values = mutableMapOf("language" to "French", "theme" to "Dark")
        val store = AndroidAppPreferencesStore(testPreferences(values))
        assertEquals(AppLanguage.French, store.getLanguage())
        assertEquals(AppThemePreference.Dark, store.getThemePreference())

        values["language"] = "invalid"
        values["theme"] = "invalid"
        assertNull(store.getLanguage())
        assertNull(store.getThemePreference())
    }

    private fun testPreferences(values: MutableMap<String, String>): SharedPreferences =
        testProxy<SharedPreferences> { method, arguments ->
            when (method) {
                "getString" -> values[arguments[0] as String] ?: arguments[1]
                "edit" -> {
                    val pending = mutableMapOf<String, String>()
                    testProxy<SharedPreferences.Editor> { editorMethod, editorArguments ->
                        when (editorMethod) {
                            "putString" -> {
                                pending[editorArguments[0] as String] = editorArguments[1] as String
                                this
                            }
                            "apply" -> values.putAll(pending)
                            else -> error("Unexpected SharedPreferences.Editor method $editorMethod")
                        }
                    }
                }
                else -> error("Unexpected SharedPreferences method $method")
            }
        }

    private inline fun <reified T : Any> testProxy(
        crossinline invoke: Any.(String, Array<out Any?>) -> Any?,
    ): T {
        val proxy = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { instance, method, args ->
            invoke(instance, method.name, args ?: emptyArray())
        }
        return requireNotNull(T::class.java.cast(proxy))
    }
}
