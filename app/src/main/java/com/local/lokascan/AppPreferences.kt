package com.local.lokascan

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Immutable
import java.util.Locale

enum class AppLanguage(val code: String, val nativeName: String) {
    ID("id", "Bahasa Indonesia"),
    EN("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ID
    }
}

enum class AppThemeMode(val key: String) {
    AUTO("auto"),
    LIGHT("light"),
    DARK("dark"),
    DEEP_DARK("deep_dark");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: AUTO
    }
}

const val DEFAULT_SAVE_LOCATION_LABEL = "Documents/LokaScan"

@Immutable
sealed interface PdfSaveLocation {
    data object DefaultDocuments : PdfSaveLocation
    data class CustomFolder(val treeUri: String, val displayName: String) : PdfSaveLocation
}

fun PdfSaveLocation.displayLabel(): String = when (this) {
    PdfSaveLocation.DefaultDocuments -> DEFAULT_SAVE_LOCATION_LABEL
    is PdfSaveLocation.CustomFolder -> displayName.ifBlank { DEFAULT_SAVE_LOCATION_LABEL }
}

fun formatTreeDocumentLabel(
    treeDocumentId: String?,
    language: AppLanguage = AppLanguage.EN,
): String {
    val raw = treeDocumentId?.trim().orEmpty()
    if (raw.isEmpty()) return "Folder"
    val colonIndex = raw.indexOf(':')
    if (colonIndex < 0) {
        return raw.trim('/').ifBlank { "Folder" }
    }
    val volume = raw.substring(0, colonIndex).trim()
    val relativePath = raw.substring(colonIndex + 1).trim().trim('/')
    return when {
        relativePath.isNotEmpty() -> relativePath
        volume.equals("primary", ignoreCase = true) ->
            if (language == AppLanguage.ID) "Penyimpanan internal" else "Internal Storage"
        volume.isNotEmpty() -> volume
        else -> "Folder"
    }
}

object AppPreferences {
    private const val PREFS_NAME = "lokascan_prefs"
    private const val KEY_LANGUAGE = "app_language"
    private const val KEY_THEME_MODE = "app_theme_mode"
    private const val KEY_SAVE_LOCATION_URI = "pdf_save_location_uri"
    private const val KEY_SAVE_LOCATION_NAME = "pdf_save_location_name"

    fun getLanguage(context: Context): AppLanguage {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, null))
    }

    fun setLanguage(context: Context, language: AppLanguage) {
        Locale.setDefault(Locale.forLanguageTag(language.code))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.code)
            .commit()
    }

    fun getThemeMode(context: Context): AppThemeMode {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return AppThemeMode.fromKey(prefs.getString(KEY_THEME_MODE, null))
    }

    fun setThemeMode(context: Context, themeMode: AppThemeMode) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_THEME_MODE, themeMode.key)
            .apply()
    }

    fun getSaveLocation(context: Context): PdfSaveLocation {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val treeUri = prefs.getString(KEY_SAVE_LOCATION_URI, null)?.trim().orEmpty()
        if (treeUri.isEmpty()) return PdfSaveLocation.DefaultDocuments
        val displayName = prefs.getString(KEY_SAVE_LOCATION_NAME, null)?.trim().orEmpty()
            .ifBlank { "Folder" }
        return PdfSaveLocation.CustomFolder(treeUri = treeUri, displayName = displayName)
    }

    fun setDefaultSaveLocation(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_SAVE_LOCATION_URI)
            .remove(KEY_SAVE_LOCATION_NAME)
            .apply()
    }

    fun setCustomSaveLocation(context: Context, treeUri: String, displayName: String) {
        val cleanUri = treeUri.trim()
        if (cleanUri.isEmpty()) {
            setDefaultSaveLocation(context)
            return
        }
        val cleanName = displayName.trim().ifBlank { "Folder" }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVE_LOCATION_URI, cleanUri)
            .putString(KEY_SAVE_LOCATION_NAME, cleanName)
            .apply()
    }

    fun createLocalizedContext(base: Context, language: AppLanguage): Context {
        val locale = Locale.forLanguageTag(language.code)
        Locale.setDefault(locale)
        val config = Configuration(base.resources.configuration).apply {
            setLocales(LocaleList(locale))
            setLayoutDirection(locale)
        }
        return base.createConfigurationContext(config)
    }
}
