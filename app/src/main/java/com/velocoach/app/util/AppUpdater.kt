package com.velocoach.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.velocoach.app.BuildConfig
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Mise à jour intégrée : l'app interroge les releases GitHub du dépôt et,
 * si une version plus récente existe, télécharge l'APK puis ouvre
 * l'installateur Android. Fonctionne sans Google Play (installation directe).
 *
 * Les releases CI sont taguées « build-<n> » où <n> correspond au versionCode
 * de l'APK (numéro de run GitHub Actions, croissant à chaque compilation).
 */
object AppUpdater {

    private const val REPO = "Rhum-2/VeloCoach"
    private const val API_LATEST = "https://api.github.com/repos/$REPO/releases/latest"

    /** Info sur une version plus récente disponible. */
    data class UpdateInfo(
        val tag: String,
        val versionCode: Int,
        val apkUrl: String,
        val notes: String
    )

    fun currentVersionCode(): Int = BuildConfig.VERSION_CODE

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    /** « build-42 » → 42. */
    fun parseVersionCode(tag: String): Int? =
        Regex("build-(\\d+)").find(tag)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * Interroge GitHub (releases/latest). Renvoie l'info si une version plus
     * récente que l'installée existe, sinon null (à jour).
     * Lève une exception si GitHub est injoignable (l'appelant l'affiche
     * comme erreur au lieu de prétendre faussement que l'app est à jour).
     */
    fun fetchLatest(): UpdateInfo? {
        val body = httpGet(API_LATEST)
            ?: throw RuntimeException("GitHub injoignable — vérifie ta connexion")
        val release = JSONObject(body)
        val tag = release.optString("tag_name")
        val versionCode = parseVersionCode(tag) ?: return null
        if (versionCode <= BuildConfig.VERSION_CODE) return null
        val assets = release.optJSONArray("assets") ?: return null
        var apkUrl: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name").endsWith(".apk")) {
                apkUrl = asset.optString("browser_download_url")
                break
            }
        }
        apkUrl ?: return null
        return UpdateInfo(tag, versionCode, apkUrl, release.optString("body"))
    }

    /** Télécharge l'APK dans le cache et renvoie le fichier. */
    fun downloadApk(context: Context, info: UpdateInfo): File {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val file = File(dir, "velocoach-${info.versionCode}.apk")
        // Nettoie les anciennes versions téléchargées.
        dir.listFiles()?.forEach { if (it.absolutePath != file.absolutePath) it.delete() }

        val connection = URL(info.apkUrl).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 60_000
            connection.instanceFollowRedirects = true
            if (connection.responseCode !in 200..299) {
                throw RuntimeException("Téléchargement impossible (HTTP ${connection.responseCode})")
            }
            connection.inputStream.use { input ->
                file.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
            }
        } finally {
            connection.disconnect()
        }
        if (file.length() < 100_000) {
            file.delete()
            throw RuntimeException("Fichier téléchargé invalide")
        }
        return file
    }

    /** Ouvre l'installateur Android sur l'APK téléchargé. */
    fun install(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "com.velocoach.app.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_ACTIVITY_NEW_TASK
            )
        }
        context.startActivity(intent)
    }

    private fun httpGet(url: String): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 15_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "VeloCoach-App")
            if (connection.responseCode !in 200..299) return null
            connection.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            connection.disconnect()
        }
    }
}
