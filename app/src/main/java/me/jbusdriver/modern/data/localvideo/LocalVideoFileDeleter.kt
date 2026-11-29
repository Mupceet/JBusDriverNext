package me.jbusdriver.modern.data.localvideo

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.jbusdriver.modern.KLog
import java.io.FileNotFoundException
import javax.inject.Inject
import androidx.core.net.toUri

/** 单个本地视频文件的删除结果。 */
enum class DeleteFileResult { SUCCESS, NOT_FOUND, FAILED }

/** SAF 文件删除抽象。 */
interface LocalVideoFileDeleter {
    suspend fun delete(uri: String): DeleteFileResult
}

/** 基于 DocumentsContract 的删除实现，凭 tree 持久权限直接删子文档。 */
class DocumentFileVideoFileDeleter @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : LocalVideoFileDeleter {

    override suspend fun delete(uri: String): DeleteFileResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        try {
            val deleted = DocumentsContract.deleteDocument(resolver, uri.toUri())
            when {
                deleted -> DeleteFileResult.SUCCESS
                fileExists(uri) -> {
                    KLog.w("Local video delete returned false but file exists: $uri")
                    DeleteFileResult.FAILED
                }
                else -> DeleteFileResult.NOT_FOUND
            }
        } catch (_: FileNotFoundException) {
            DeleteFileResult.NOT_FOUND
        } catch (e: SecurityException) {
            KLog.w("Local video delete denied (persisted grant may lack write): $uri -> ${e.message}")
            DeleteFileResult.FAILED
        } catch (e: Exception) {
            KLog.w("Local video delete failed: $uri -> ${e.message}")
            DeleteFileResult.FAILED
        }
    }

    private fun fileExists(uri: String): Boolean = try {
        context.contentResolver.openInputStream(uri.toUri())?.close()
        true
    } catch (_: Exception) {
        false
    }
}
