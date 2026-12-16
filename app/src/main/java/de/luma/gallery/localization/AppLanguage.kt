package de.luma.gallery.localization

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.app.LocaleManager
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import de.luma.gallery.R
import java.util.Locale


enum class AppLanguage(val tag: String, val labelRes: Int, val nativeLabel:String?=null) {
    SYSTEM("", R.string.language_system), GERMAN("de", R.string.language_german), ENGLISH("en", R.string.language_english);

    fun select() { appContext?.let { storeLanguage(it, tag) }; AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag)) }

    companion object {
        @Volatile internal var appContext: Context? = null
        fun attach(context: Context) { appContext = context.applicationContext }
        val supported=entries.filter {it!=SYSTEM}.map {it.tag}.toSet()
        fun languageKey(locale:Locale)=when(locale.language) {"iw"->"he";"in"->"id";"no"->"nb";else->locale.language}
        fun supportedLocale(locale:Locale)=supported.any {languageKey(Locale.forLanguageTag(it))==languageKey(locale)}
        fun current():AppLanguage {
            val locale=AppCompatDelegate.getApplicationLocales()[0] ?: return SYSTEM
            return entries.firstOrNull {it.tag.isNotEmpty() && languageKey(Locale.forLanguageTag(it.tag))==languageKey(locale)} ?: SYSTEM
        }
    }
}


fun localizedResources(context: Context): Resources {
    val locales = if (Build.VERSION.SDK_INT >= 33)
        LocaleListCompat.wrap(context.getSystemService(LocaleManager::class.java).applicationLocales)
    else AppCompatDelegate.getApplicationLocales().let { current ->
        if (!current.isEmpty) { storeLanguage(context, current.toLanguageTags()); current }
        else LocaleListCompat.forLanguageTags(storedLanguage(context))
    }
    val configuration = Configuration(context.resources.configuration)
    if (!locales.isEmpty) configuration.setLocales(android.os.LocaleList.forLanguageTags(locales.toLanguageTags()))
    val supported = (0 until configuration.locales.size()).asSequence().map { configuration.locales[it] }
        .firstOrNull { AppLanguage.supportedLocale(it) } ?: Locale.ENGLISH

    if (configuration.locales[0] == supported && configuration.locales.size() == 1) return if (locales.isEmpty)
        context.resources else context.createConfigurationContext(configuration).resources
    configuration.setLocale(supported)
    return context.createConfigurationContext(configuration).resources
}


val Resources.appLocale: Locale
    get() = (0 until configuration.locales.size()).asSequence().map { configuration.locales[it] }
        .firstOrNull { AppLanguage.supportedLocale(it) } ?: Locale.ENGLISH

private const val LANGUAGE_PREFS = "gimbo-language"
internal fun storedLanguage(context: Context): String = context.applicationContext.getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE).getString("tag", "").orEmpty()
internal fun storeLanguage(context: Context, tag: String) {
    if (storedLanguage(context) != tag) context.applicationContext.getSharedPreferences(LANGUAGE_PREFS, Context.MODE_PRIVATE).edit().putString("tag", tag).apply()
}
