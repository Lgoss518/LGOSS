package com.lgoss.streamapp.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result = withContext(Dispatchers.IO) {
        val streamId = inputData.getString("id") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val urlString = inputData.getString("url") ?: return@withContext androidx.work.ListenableWorker.Result.failure()
        val type = inputData.getString("type") ?: "series"
        val extension = inputData.getString("extension") ?: "mp4"

        val db = LGOSSDatabase.get(applicationContext)
        val dao = db.dao()

        val downloadDirName = if (type == "movie") "LGOSS/Movies" else "LGOSS/Series"
        val downloadDir = File(applicationContext.getExternalFilesDir(null), downloadDirName)
        if (!downloadDir.exists()) downloadDir.mkdirs()
        val file = File(downloadDir, "$streamId.$extension")

        var downloadedSize = if (file.exists()) file.length() else 0L

        try {
            val url = URL(urlString)
            val connection = url.openConnection() as HttpURLConnection
            
            if (downloadedSize > 0) {
                connection.setRequestProperty("Range", "bytes=$downloadedSize-")
            }
            
            connection.connect()

            val responseCode = connection.responseCode
            val isResuming = responseCode == HttpURLConnection.HTTP_PARTIAL
            
            if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HttpURLConnection.HTTP_PARTIAL) {
                dao.updateDownloadProgress(streamId, "FAILED", 0, downloadedSize, 0L, 0L)
                return@withContext androidx.work.ListenableWorker.Result.failure()
            }

            val totalSize = if (isResuming) {
                downloadedSize + connection.contentLength
            } else {
                connection.contentLength.toLong()
            }

            val input: InputStream = connection.inputStream
            val output = FileOutputStream(file, isResuming)

            val buffer = ByteArray(16384)
            var bytesRead: Int
            var lastUpdate = 0L
            val startTime = System.currentTimeMillis()
            val initialDownloaded = downloadedSize

            while (input.read(buffer).also { bytesRead = it } != -1) {
                if (isStopped) {
                    output.close()
                    input.close()
                    dao.updateDownloadProgress(streamId, "PAUSED", if (totalSize > 0) ((downloadedSize * 100) / totalSize).toInt() else 0, downloadedSize, totalSize, 0L)
                    return@withContext androidx.work.ListenableWorker.Result.retry()
                }
                output.write(buffer, 0, bytesRead)
                downloadedSize += bytesRead
                
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastUpdate > 1000) {
                    val progress = if (totalSize > 0) ((downloadedSize * 100) / totalSize).toInt() else 0
                    val elapsed = currentTime - startTime
                    val speed = if (elapsed > 0) ((downloadedSize - initialDownloaded) * 1000) / elapsed else 0L
                    
                    dao.updateDownloadProgress(streamId, "DOWNLOADING", progress, downloadedSize, totalSize, speed)
                    setProgress(workDataOf(
                        "progress" to progress,
                        "speed" to speed,
                        "downloaded" to downloadedSize,
                        "total" to totalSize
                    ))
                    lastUpdate = currentTime
                }
            }

            output.close()
            input.close()

            val item = dao.getDownloadById(streamId)
            if (item != null) {
                dao.updateDownload(item.copy(
                    status = "COMPLETED",
                    progress = 100,
                    downloadedSize = totalSize,
                    totalSize = totalSize,
                    filePath = file.absolutePath,
                    speed = 0L
                ))
            }

            androidx.work.ListenableWorker.Result.success()
        } catch (e: Exception) {
            dao.updateDownloadProgress(streamId, "FAILED", 0, downloadedSize, 0L, 0L)
            androidx.work.ListenableWorker.Result.failure()
        }
    }
}
