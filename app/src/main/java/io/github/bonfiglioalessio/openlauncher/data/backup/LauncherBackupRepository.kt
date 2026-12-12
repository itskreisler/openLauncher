package io.github.bonfiglioalessio.openlauncher.data.backup

import android.content.Context
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.FolderDao
import io.github.bonfiglioalessio.openlauncher.data.db.TodoTaskDao
import io.github.bonfiglioalessio.openlauncher.data.repository.AppRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomeFolderRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.util.AppLocale
import io.github.bonfiglioalessio.openlauncher.util.AppLogger
import io.github.bonfiglioalessio.openlauncher.util.BUILTIN_OUTLINE_ICON_PACK
import io.github.bonfiglioalessio.openlauncher.util.IconPackManager
import io.github.bonfiglioalessio.openlauncher.util.customFontFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton

sealed interface BackupReadResult {
    data class Valid(val backup: LauncherBackup) : BackupReadResult
    data object NotABackup : BackupReadResult
    data object NewerVersion : BackupReadResult
    data object ReadFailed : BackupReadResult
}

/**
 * Writes and reads backup files through the system file picker (Storage Access Framework):
 * no storage permission and no network. Search history, notifications, widgets and
 * Private Space apps are never part of a backup.
 */
@Singleton
class LauncherBackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefsRepository: PrefsRepository,
    private val favoriteDao: FavoriteDao,
    private val folderDao: FolderDao,
    private val todoTaskDao: TodoTaskDao,
    private val homeFolderRepository: HomeFolderRepository,
    private val appRepository: AppRepository,
) {
    suspend fun export(uri: Uri, includeTodos: Boolean): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val profiles = appRepository.profileSerials()
            val backup = LauncherBackup(
                appVersion = runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull(),
                language = AppLocale.selectedTag(context),
                settings = exportSettings(prefsRepository.snapshot(), profiles),
                home = exportHome(
                    favorites = favoriteDao.getAllFavoritesOnce(),
                    folders = folderDao.getAllFoldersOnce(),
                    folderApps = folderDao.getAllFolderAppsOnce(),
                    profiles = profiles,
                ),
                todos = if (includeTodos) exportTodos(todoTaskDao.getAllOnce()) else null,
            )
            val bytes = encodeLauncherBackup(backup).toByteArray(Charsets.UTF_8)
            val stream = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("No output stream for the picked file")
            stream.use { it.write(bytes) }
        }.onFailure { AppLogger.w(TAG, "Backup export failed", it) }.isSuccess
    }

    suspend fun read(uri: Uri): BackupReadResult = withContext(Dispatchers.IO) {
        val text = runCatching { readCapped(uri) }
            .onFailure { AppLogger.w(TAG, "Backup read failed", it) }
            .getOrNull()
            ?: return@withContext BackupReadResult.ReadFailed
        when (val decoded = decodeLauncherBackup(text)) {
            is BackupDecodeResult.Success -> BackupReadResult.Valid(decoded.backup)
            BackupDecodeResult.NotABackup -> BackupReadResult.NotABackup
            BackupDecodeResult.NewerVersion -> BackupReadResult.NewerVersion
        }
    }

    /**
     * Replaces the current setup with [backup]. Everything is validated against this install
     * before the first write; the caller applies [RestorePlan.language], which needs the activity.
     */
    suspend fun restore(backup: LauncherBackup, folderFallbackName: String): RestorePlan =
        withContext(Dispatchers.IO) {
            val installed = appRepository.getAppList()
                .filterNot { it.isPrivateSpace }
                .associateBy { it.appKey }
            val iconPacks = IconPackManager.queryInstalledIconPacks(context.packageManager)
                .mapTo(HashSet()) { it.packageName }
            val target = RestoreTarget(
                profiles = appRepository.profileSerials(),
                installedApps = installed,
                isIconPackAvailable = { it == BUILTIN_OUTLINE_ICON_PACK || it in iconPacks },
                hasCustomFont = customFontFile(context).exists(),
                availableLanguages = AppLocale.availableTags(context).toSet() + AppLocale.SYSTEM,
                folderFallbackName = folderFallbackName,
            )
            val plan = planRestore(backup, target)
            prefsRepository.replaceValues(RESTORED_PREF_KEYS, plan.prefValues)
            homeFolderRepository.replaceHomeLayout(plan.favorites, plan.folders)
            plan.todos?.let { todoTaskDao.replaceAll(it) }
            plan
        }

    private fun readCapped(uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri)
            ?: error("No input stream for the picked file")
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                // Not a backup: refuse it before it can take a lot of memory.
                if (out.size() > MAX_BACKUP_BYTES) return ""
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private companion object {
        const val TAG = "LauncherBackup"
    }
}
