package com.lito.brief.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.lito.brief.core.model.InstalledVersion
import com.lito.brief.core.model.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class UpdateManager(context: Context) {

    private val appContext = context.applicationContext
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(0, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    fun installedVersion(): InstalledVersion {
        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            info.versionCode
        }
        return InstalledVersion(code, info.versionName.orEmpty())
    }

    fun canInstallPackages(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            appContext.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${appContext.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun downloadedFile(info: UpdateInfo): File? {
        val target = File(updatesDir(), fileName(info))
        return target.takeIf { it.exists() }
    }

    suspend fun download(info: UpdateInfo, onProgress: (Long, Long) -> Unit = { _, _ -> }): File =
        withContext(Dispatchers.IO) {
            val dir = updatesDir()
            dir.mkdirs()
            cleanup(dir, keep = null)
            val target = File(dir, fileName(info))
            val part = File(dir, target.name + ".part")
            part.delete()

            val request = Request.Builder()
                .url(info.url)
                .header("User-Agent", "BRIEF-Android/2.2")
                .build()
            try {
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body ?: error("Пустой ответ сервера")
                    val total = body.contentLength().takeIf { it > 0 } ?: info.size
                    body.byteStream().use { input ->
                        FileOutputStream(part).use { output ->
                            val buffer = ByteArray(256 * 1024)
                            var done = 0L
                            var reported = 0L
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                done += read
                                if (done - reported >= 512 * 1024 || (total > 0 && done >= total)) {
                                    onProgress(done, total)
                                    reported = done
                                }
                            }
                            output.flush()
                        }
                    }
                }
                if (info.size > 0 && part.length() != info.size) {
                    error("Размер файла не совпал: ${part.length()} из ${info.size}")
                }
                if (info.sha256.isNotBlank() && !sha256(part).equals(info.sha256, true)) {
                    error("Контрольная сумма не совпала")
                }
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                cleanup(dir, keep = target)
                target
            } catch (error: Exception) {
                part.delete()
                throw error
            }
        }

    fun install(file: File) {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        appContext.startActivity(intent)
    }

    private fun updatesDir(): File =
        File(appContext.getExternalFilesDir(null) ?: appContext.filesDir, "updates")

    private fun fileName(info: UpdateInfo): String {
        val safe = info.versionName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "update" }
        return "brief-$safe-${info.versionCode}.apk"
    }

    private fun cleanup(dir: File, keep: File?) {
        dir.listFiles()?.forEach { file ->
            if (file.isFile && file.absolutePath != keep?.absolutePath &&
                (file.name.endsWith(".apk") || file.name.endsWith(".part"))
            ) {
                file.delete()
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
