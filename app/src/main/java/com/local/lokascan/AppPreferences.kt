package com.local.lokascan

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Immutable
import java.net.URLDecoder
import java.net.URLEncoder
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
const val DEFAULT_IMAGE_SAVE_LOCATION_LABEL = "Pictures/LokaScan"
const val MAX_RECENT_EXPORTS = 50
const val MAX_HOME_FEATURES = 8
private const val RECENT_EXPORTS_CHARSET = "UTF-8"
private const val HOME_FEATURES_EMPTY_SENTINEL = "NONE"

enum class HomeFeature(val key: String) {
    WATERMARK("watermark"),
    ID_CARD("id_card"),
    PDF_TO_IMAGES("pdf_to_images"),
    EXTRACT_TEXT("extract_text"),
    MERGE_PDF("merge_pdf"),
    REORDER_PDF("reorder_pdf"),
    COMPRESS_PDF("compress_pdf"),
    PDF_TO_WORD("pdf_to_word"),
    PROTECT_PDF("protect_pdf"),
    SIGN_PDF("sign_pdf"),
    UNLOCK_PDF("unlock_pdf"),
    SPLIT_PDF("split_pdf"),
    REDACT_PDF("redact_pdf"),
    SANITIZE_PDF("sanitize_pdf"),
    PAGE_NUMBERS_PDF("page_numbers_pdf");

    companion object {
        fun fromKey(key: String?): HomeFeature? =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) }
    }
}

val DEFAULT_HOME_FEATURES: List<HomeFeature> = HomeFeature.entries.take(MAX_HOME_FEATURES)
val DEFAULT_AVAILABLE_FEATURES: List<HomeFeature> = HomeFeature.entries.drop(MAX_HOME_FEATURES)

fun resolveAvailableFeatures(
    pinned: List<HomeFeature>,
    savedOrder: List<HomeFeature>,
): List<HomeFeature> {
    val pinnedSet = pinned.toSet()
    val ordered = savedOrder.filter { it !in pinnedSet }.distinct()
    val remaining = HomeFeature.entries.filter { it !in pinnedSet && it !in ordered }
    return ordered + remaining
}

fun encodeFeatureOrder(items: List<HomeFeature>): String =
    items.distinct().joinToString(separator = ",") { it.key }

fun decodeFeatureOrder(raw: String?): List<HomeFeature> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(",")
        .mapNotNull { HomeFeature.fromKey(it) }
        .distinct()
}

fun encodeHomeFeatures(items: List<HomeFeature>): String {
    val deduped = items.distinct().take(MAX_HOME_FEATURES)
    if (deduped.isEmpty()) return HOME_FEATURES_EMPTY_SENTINEL
    return deduped.joinToString(separator = ",") { it.key }
}

fun decodeHomeFeatures(raw: String?): List<HomeFeature> {
    if (raw == null) return DEFAULT_HOME_FEATURES
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return DEFAULT_HOME_FEATURES
    if (trimmed.equals(HOME_FEATURES_EMPTY_SENTINEL, ignoreCase = true)) return emptyList()
    val parsed = trimmed.split(",")
        .mapNotNull { HomeFeature.fromKey(it) }
        .distinct()
        .take(MAX_HOME_FEATURES)
    return if (parsed.isEmpty()) DEFAULT_HOME_FEATURES else parsed
}

fun addHomeFeature(
    existing: List<HomeFeature>,
    feature: HomeFeature,
    maxItems: Int = MAX_HOME_FEATURES,
): List<HomeFeature> {
    if (maxItems <= 0 || feature in existing || existing.size >= maxItems) return existing
    return existing + feature
}

fun removeHomeFeature(
    existing: List<HomeFeature>,
    feature: HomeFeature,
): List<HomeFeature> = existing.filterNot { it == feature }

fun moveHomeFeature(
    existing: List<HomeFeature>,
    feature: HomeFeature,
    delta: Int,
): List<HomeFeature> {
    if (delta == 0) return existing
    val index = existing.indexOf(feature)
    if (index < 0) return existing
    val targetIndex = (index + delta).coerceIn(0, existing.lastIndex)
    if (targetIndex == index) return existing
    val mutable = existing.toMutableList()
    mutable.add(targetIndex, mutable.removeAt(index))
    return mutable.toList()
}

fun reorderHomeFeature(
    existing: List<HomeFeature>,
    fromIndex: Int,
    toIndex: Int,
): List<HomeFeature> {
    if (existing.isEmpty()) return existing
    if (fromIndex !in existing.indices) return existing
    val clampedTarget = toIndex.coerceIn(0, existing.lastIndex)
    if (fromIndex == clampedTarget) return existing
    val mutable = existing.toMutableList()
    mutable.add(clampedTarget, mutable.removeAt(fromIndex))
    return mutable.toList()
}

fun insertHomeFeatureAt(
    existing: List<HomeFeature>,
    feature: HomeFeature,
    targetIndex: Int?,
    maxItems: Int = MAX_HOME_FEATURES,
): List<HomeFeature> {
    if (maxItems <= 0 || feature in existing || existing.size >= maxItems) return existing
    val mutable = existing.toMutableList()
    val insertAt = (targetIndex ?: mutable.size).coerceIn(0, mutable.size)
    mutable.add(insertAt, feature)
    return mutable.toList()
}

fun replaceHomeFeatureAt(
    existing: List<HomeFeature>,
    feature: HomeFeature,
    targetIndex: Int,
    maxItems: Int = MAX_HOME_FEATURES,
): List<HomeFeature> {
    if (maxItems <= 0 || feature in existing || targetIndex !in existing.indices || targetIndex >= maxItems) {
        return existing
    }
    val mutable = existing.take(maxItems).toMutableList()
    mutable[targetIndex] = feature
    return mutable.toList()
}

@Immutable
data class RecentExport(
    val uri: String,
    val fileName: String,
    val locationLabel: String,
    val pageCount: Int,
    val savedAtMillis: Long,
    val mimeType: String = MIME_PDF,
)

fun prependRecentExport(
    existing: List<RecentExport>,
    entry: RecentExport,
    maxItems: Int = MAX_RECENT_EXPORTS,
): List<RecentExport> {
    if (maxItems <= 0) return emptyList()
    val cleanUri = entry.uri.trim()
    if (cleanUri.isEmpty()) return existing.take(maxItems)
    val normalizedEntry = if (cleanUri == entry.uri) entry else entry.copy(uri = cleanUri)
    return buildList(minOf(existing.size + 1, maxItems)) {
        add(normalizedEntry)
        val seen = hashSetOf(cleanUri)
        for (item in existing) {
            if (size >= maxItems) break
            if (seen.add(item.uri)) {
                add(item)
            }
        }
    }
}

fun filterRecentExports(
    items: List<RecentExport>,
    query: String,
): List<RecentExport> {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return items
    return items.filter { item ->
        item.fileName.contains(trimmed, ignoreCase = true) ||
            item.locationLabel.contains(trimmed, ignoreCase = true)
    }
}

fun encodeRecentExports(items: List<RecentExport>): String {
    if (items.isEmpty()) return ""
    return items.mapNotNull { item ->
        val cleanUri = item.uri.trim()
        if (cleanUri.isEmpty()) return@mapNotNull null
        listOf(
            URLEncoder.encode(cleanUri, RECENT_EXPORTS_CHARSET),
            URLEncoder.encode(item.fileName, RECENT_EXPORTS_CHARSET),
            URLEncoder.encode(item.locationLabel, RECENT_EXPORTS_CHARSET),
            item.pageCount.coerceAtLeast(0).toString(),
            item.savedAtMillis.coerceAtLeast(0L).toString(),
            URLEncoder.encode(item.mimeType.trim().ifBlank { MIME_PDF }, RECENT_EXPORTS_CHARSET),
        ).joinToString(separator = "\t")
    }.joinToString(separator = "\n")
}

fun decodeRecentExports(raw: String?): List<RecentExport> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.lineSequence().mapNotNull { line ->
        if (line.isBlank()) return@mapNotNull null
        val parts = line.split('\t')
        if (parts.size < 5) return@mapNotNull null
        val uri = runCatching { URLDecoder.decode(parts[0], RECENT_EXPORTS_CHARSET) }
            .getOrNull()?.trim()
        if (uri.isNullOrEmpty()) return@mapNotNull null
        val fileName = runCatching { URLDecoder.decode(parts[1], RECENT_EXPORTS_CHARSET) }
            .getOrNull() ?: return@mapNotNull null
        val locationLabel = runCatching { URLDecoder.decode(parts[2], RECENT_EXPORTS_CHARSET) }
            .getOrNull() ?: return@mapNotNull null
        val pageCount = parts[3].trim().toIntOrNull()?.takeIf { it >= 0 }
            ?: return@mapNotNull null
        val savedAtMillis = parts[4].trim().toLongOrNull()?.takeIf { it >= 0L }
            ?: return@mapNotNull null
        val mimeType = parts.getOrNull(5)
            ?.let { encodedMime ->
                runCatching { URLDecoder.decode(encodedMime, RECENT_EXPORTS_CHARSET) }.getOrNull()
            }
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: MIME_PDF
        RecentExport(
            uri = uri,
            fileName = fileName,
            locationLabel = locationLabel,
            pageCount = pageCount,
            savedAtMillis = savedAtMillis,
            mimeType = mimeType,
        )
    }.toList()
}

@Immutable
sealed interface PdfSaveLocation {
    data object DefaultDocuments : PdfSaveLocation
    data class CustomFolder(val treeUri: String, val displayName: String) : PdfSaveLocation
}

fun PdfSaveLocation.displayLabel(): String = when (this) {
    PdfSaveLocation.DefaultDocuments -> DEFAULT_SAVE_LOCATION_LABEL
    is PdfSaveLocation.CustomFolder -> displayName.ifBlank { DEFAULT_SAVE_LOCATION_LABEL }
}

@Immutable
sealed interface ImageSaveLocation {
    data object DefaultPictures : ImageSaveLocation
    data class CustomFolder(val treeUri: String, val displayName: String) : ImageSaveLocation
}

fun ImageSaveLocation.displayLabel(): String = when (this) {
    ImageSaveLocation.DefaultPictures -> DEFAULT_IMAGE_SAVE_LOCATION_LABEL
    is ImageSaveLocation.CustomFolder -> displayName.ifBlank { DEFAULT_IMAGE_SAVE_LOCATION_LABEL }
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
    private const val KEY_IMAGE_SAVE_LOCATION_URI = "image_save_location_uri"
    private const val KEY_IMAGE_SAVE_LOCATION_NAME = "image_save_location_name"
    private const val KEY_RECENT_EXPORTS = "recent_exports"
    private const val KEY_HOME_FEATURES = "home_features"
    private const val KEY_HIDDEN_FEATURES_ORDER = "hidden_features_order"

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
        val fallbackLabel = createLocalizedContext(context, getLanguage(context))
            .getString(R.string.fallback_folder_label)
        val displayName = prefs.getString(KEY_SAVE_LOCATION_NAME, null)?.trim().orEmpty()
            .ifBlank { fallbackLabel }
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
        val fallbackLabel = createLocalizedContext(context, getLanguage(context))
            .getString(R.string.fallback_folder_label)
        val cleanName = displayName.trim().ifBlank { fallbackLabel }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SAVE_LOCATION_URI, cleanUri)
            .putString(KEY_SAVE_LOCATION_NAME, cleanName)
            .apply()
    }

    fun getImageSaveLocation(context: Context): ImageSaveLocation {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val treeUri = prefs.getString(KEY_IMAGE_SAVE_LOCATION_URI, null)?.trim().orEmpty()
        if (treeUri.isEmpty()) return ImageSaveLocation.DefaultPictures
        val fallbackLabel = createLocalizedContext(context, getLanguage(context))
            .getString(R.string.fallback_folder_label)
        val displayName = prefs.getString(KEY_IMAGE_SAVE_LOCATION_NAME, null)?.trim().orEmpty()
            .ifBlank { fallbackLabel }
        return ImageSaveLocation.CustomFolder(treeUri = treeUri, displayName = displayName)
    }

    fun setDefaultImageSaveLocation(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_IMAGE_SAVE_LOCATION_URI)
            .remove(KEY_IMAGE_SAVE_LOCATION_NAME)
            .apply()
    }

    fun setCustomImageSaveLocation(context: Context, treeUri: String, displayName: String) {
        val cleanUri = treeUri.trim()
        if (cleanUri.isEmpty()) {
            setDefaultImageSaveLocation(context)
            return
        }
        val fallbackLabel = createLocalizedContext(context, getLanguage(context))
            .getString(R.string.fallback_folder_label)
        val cleanName = displayName.trim().ifBlank { fallbackLabel }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_IMAGE_SAVE_LOCATION_URI, cleanUri)
            .putString(KEY_IMAGE_SAVE_LOCATION_NAME, cleanName)
            .apply()
    }

    fun getRecentExports(context: Context): List<RecentExport> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return decodeRecentExports(prefs.getString(KEY_RECENT_EXPORTS, null))
    }

    fun saveRecentExports(context: Context, items: List<RecentExport>) {
        val encoded = encodeRecentExports(items.take(MAX_RECENT_EXPORTS))
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (encoded.isEmpty()) {
                    remove(KEY_RECENT_EXPORTS)
                } else {
                    putString(KEY_RECENT_EXPORTS, encoded)
                }
            }
            .apply()
    }

    fun addRecentExport(context: Context, entry: RecentExport): List<RecentExport> {
        val updated = prependRecentExport(getRecentExports(context), entry, MAX_RECENT_EXPORTS)
        saveRecentExports(context, updated)
        return updated
    }

    fun removeRecentExport(context: Context, uri: String): List<RecentExport> {
        val cleanUri = uri.trim()
        val updated = getRecentExports(context).filterNot { it.uri == cleanUri }
        saveRecentExports(context, updated)
        return updated
    }

    fun clearRecentExports(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_RECENT_EXPORTS)
            .apply()
    }

    fun getHomeFeatures(context: Context): List<HomeFeature> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return decodeHomeFeatures(prefs.getString(KEY_HOME_FEATURES, null))
    }

    fun saveHomeFeatures(context: Context, items: List<HomeFeature>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HOME_FEATURES, encodeHomeFeatures(items))
            .apply()
    }

    fun resetHomeFeatures(context: Context): List<HomeFeature> {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_HOME_FEATURES)
            .remove(KEY_HIDDEN_FEATURES_ORDER)
            .apply()
        return DEFAULT_HOME_FEATURES
    }

    fun getHiddenFeaturesOrder(context: Context): List<HomeFeature> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return decodeFeatureOrder(prefs.getString(KEY_HIDDEN_FEATURES_ORDER, null))
    }

    fun saveHiddenFeaturesOrder(context: Context, items: List<HomeFeature>) {
        val encoded = encodeFeatureOrder(items)
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .apply {
                if (encoded.isEmpty()) {
                    remove(KEY_HIDDEN_FEATURES_ORDER)
                } else {
                    putString(KEY_HIDDEN_FEATURES_ORDER, encoded)
                }
            }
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
