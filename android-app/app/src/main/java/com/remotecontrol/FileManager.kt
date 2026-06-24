package com.remotecontrol

import android.util.Base64
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.*

class FileManager {

    companion object {
        private const val TAG = "FileManager"
        private const val CHUNK_SIZE = 65536
    }

    data class FileEntry(
        val name: String,
        val fullPath: String,
        val isDir: Boolean,
        val size: Long,
        val modified: String,
    )

    suspend fun listDirectory(path: String): Result<List<FileEntry>> = withContext(Dispatchers.IO) {
        try {
            val dir = File(path)
            if (!dir.exists() || !dir.isDirectory) {
                return@withContext Result.failure(IOException("Not a directory: $path"))
            }
            val entries = dir.listFiles()?.map { file ->
                FileEntry(
                    name = file.name,
                    fullPath = file.absolutePath,
                    isDir = file.isDirectory,
                    size = if (file.isFile) file.length() else 0,
                    modified = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US)
                        .format(java.util.Date(file.lastModified())),
                )
            }?.sortedWith(compareByDescending<FileEntry> { it.isDir }.thenBy { it.name })
                ?: emptyList()
            Result.success(entries)
        } catch (e: Exception) {
            Log.e(TAG, "List failed: $path", e)
            Result.failure(e)
        }
    }

    suspend fun readFileChunk(path: String, offset: Int): Result<ReadResult> = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (!file.exists() || !file.isFile) {
                return@withContext Result.failure(IOException("File not found: $path"))
            }
            val totalSize = file.length()
            val actualOffset = offset.toLong()
            val size = CHUNK_SIZE.coerceAtMost((totalSize - actualOffset).toInt())
            if (size <= 0) {
                return@withContext Result.success(
                    ReadResult("", totalSize, actualOffset, isLast = true)
                )
            }

            val buffer = ByteArray(size)
            FileInputStream(file).use { stream ->
                stream.skip(actualOffset)
                stream.read(buffer)
            }
            val base64 = Base64.encodeToString(buffer, Base64.NO_WRAP)
            Result.success(
                ReadResult(base64, totalSize, actualOffset, actualOffset + size >= totalSize)
            )
        } catch (e: Exception) {
            Log.e(TAG, "Read failed: $path", e)
            Result.failure(e)
        }
    }

    data class ReadResult(
        val data: String,
        val totalSize: Long,
        val offset: Long,
        val isLast: Boolean,
    )

    suspend fun writeFile(path: String, base64Data: String, append: Boolean): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            file.parentFile?.mkdirs()
            val bytes = Base64.decode(base64Data, Base64.NO_WRAP)
            FileOutputStream(file, append).use { it.write(bytes) }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Write failed: $path", e)
            Result.failure(e)
        }
    }

    suspend fun deleteFile(path: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val file = File(path)
            if (file.isDirectory) {
                file.deleteRecursively()
            } else {
                file.delete()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Delete failed: $path", e)
            Result.failure(e)
        }
    }

    suspend fun downloadFromUrl(url: String, destination: String, onProgress: ((Long, Long) -> Unit)? = null): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val destFile = File(destination)
            destFile.parentFile?.mkdirs()
            val connection = java.net.URL(url).openConnection()
            connection.connect()
            val totalSize = connection.contentLengthLong
            val inputStream = connection.getInputStream()
            val outputStream = FileOutputStream(destFile)
            val buffer = ByteArray(8192)
            var bytesRead: Int
            var totalRead = 0L
            while (inputStream.read(buffer).also { bytesRead = it } != -1) {
                outputStream.write(buffer, 0, bytesRead)
                totalRead += bytesRead
                if (totalSize > 0) {
                    onProgress?.invoke(totalRead, totalSize)
                }
            }
            outputStream.close()
            inputStream.close()
            Result.success(Unit)
        } catch (e: Exception) {
            Log.e(TAG, "Download failed: $url", e)
            Result.failure(e)
        }
    }
}
