package io.github.bonfiglioalessio.openlauncher.data.repository

import androidx.room.withTransaction
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.FolderDao
import io.github.bonfiglioalessio.openlauncher.data.db.OpenLauncherDatabase
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.FavoriteApp
import io.github.bonfiglioalessio.openlauncher.data.model.FolderApp
import io.github.bonfiglioalessio.openlauncher.data.model.HomeFolder
import io.github.bonfiglioalessio.openlauncher.data.model.normalizeFolderName
import io.github.bonfiglioalessio.openlauncher.data.backup.RestoredFolder
import io.github.bonfiglioalessio.openlauncher.ui.home.HomeEditDraft
import io.github.bonfiglioalessio.openlauncher.ui.home.HomeEditEntry
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HomeFolderRepository @Inject constructor(
    private val database: OpenLauncherDatabase,
    private val favoriteDao: FavoriteDao,
    private val folderDao: FolderDao,
) {
    suspend fun toggleTopLevelFavorite(app: AppInfo) {
        if (app.isPrivateSpace) return
        val userStr = app.userSerialNumber.toString()
        val targetKey = app.appKey
        database.withTransaction {
            val current = favoriteDao.getAllFavoritesOnce()
            val exists = current.any {
                "${it.packageName}|${it.userHandleString.ifBlank { "0" }}" == targetKey
            }
            if (exists) {
                favoriteDao.deleteByPackageAndUser(app.packageName, userStr)
            } else {
                val nextPos = maxOf(
                    favoriteDao.maxFavoritePosition() ?: -1,
                    folderDao.maxFolderPosition() ?: -1,
                ) + 1
                favoriteDao.insertOrReplace(
                    FavoriteApp(
                        position = nextPos,
                        packageName = app.packageName,
                        activityClassName = app.activityClassName,
                        displayName = app.appLabel,
                        userHandleString = userStr,
                    )
                )
            }
        }
    }

    suspend fun createFolder(
        name: String,
        initialApps: List<AppInfo>,
        fallbackName: String,
    ): Long {
        val validApps = initialApps
            .asSequence()
            .filterNot { it.isPrivateSpace }
            .distinctBy { it.appKey }
            .toList()
        return database.withTransaction {
            val nextPos = maxOf(
                favoriteDao.maxFavoritePosition() ?: -1,
                folderDao.maxFolderPosition() ?: -1,
            ) + 1
            val folderId = folderDao.insertFolder(
                HomeFolder(
                    name = normalizeFolderName(name, fallbackName),
                    position = nextPos,
                )
            )
            if (validApps.isNotEmpty()) {
                val folderAppRows = validApps.mapIndexed { idx, app ->
                    FolderApp(
                        folderId = folderId,
                        position = idx,
                        packageName = app.packageName,
                        activityClassName = app.activityClassName,
                        displayName = app.appLabel,
                        userHandleString = app.userSerialNumber.toString(),
                    )
                }
                folderDao.upsertFolderApps(folderAppRows)
                validApps.forEach { app ->
                    favoriteDao.deleteByPackageAndUser(app.packageName, app.userSerialNumber.toString())
                }
            }
            folderId
        }
    }

    suspend fun moveAppToFolder(app: AppInfo, folderId: Long) {
        if (app.isPrivateSpace) return
        val userStr = app.userSerialNumber.toString()
        database.withTransaction {
            if (folderDao.getFolderById(folderId) == null) return@withTransaction
            val existing = folderDao.getAppsForFolder(folderId)
            if (existing.none { it.appKey == app.appKey }) {
                val nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
                folderDao.upsertFolderApps(
                    listOf(
                        FolderApp(
                            folderId = folderId,
                            position = nextPos,
                            packageName = app.packageName,
                            activityClassName = app.activityClassName,
                            displayName = app.appLabel,
                            userHandleString = userStr,
                        )
                    )
                )
            }
            favoriteDao.deleteByPackageAndUser(app.packageName, userStr)
        }
    }

    suspend fun toggleAppInFolder(app: AppInfo, folderId: Long): Boolean {
        if (app.isPrivateSpace) return false
        val userStr = app.userSerialNumber.toString()
        return database.withTransaction {
            if (folderDao.getFolderById(folderId) == null) return@withTransaction false
            val existing = folderDao.getAppsForFolder(folderId)
            if (existing.any { it.appKey == app.appKey }) {
                folderDao.deleteAppFromFolder(folderId, app.packageName, userStr)
                compactFolderAppsInTx(folderId)
                false
            } else {
                val nextPos = (existing.maxOfOrNull { it.position } ?: -1) + 1
                folderDao.upsertFolderApps(
                    listOf(
                        FolderApp(
                            folderId = folderId,
                            position = nextPos,
                            packageName = app.packageName,
                            activityClassName = app.activityClassName,
                            displayName = app.appLabel,
                            userHandleString = userStr,
                        )
                    )
                )
                favoriteDao.deleteByPackageAndUser(app.packageName, userStr)
                true
            }
        }
    }

    suspend fun removeAppFromFolder(folderId: Long, packageName: String, userSerialNumber: Long) {
        val userStr = userSerialNumber.toString()
        database.withTransaction {
            folderDao.deleteAppFromFolder(folderId, packageName, userStr)
            compactFolderAppsInTx(folderId)
        }
    }

    suspend fun updateFolder(
        folderId: Long,
        name: String,
        apps: List<FolderApp>,
        fallbackName: String,
        privateKeys: Set<String> = emptySet(),
    ) {
        database.withTransaction {
            if (folderDao.getFolderById(folderId) == null) return@withTransaction
            folderDao.updateFolderName(folderId, normalizeFolderName(name, fallbackName))

            val seenKeys = HashSet<String>(apps.size)
            val normalized = ArrayList<FolderApp>(apps.size)
            for (item in apps) {
                val userStr = item.userHandleString.ifBlank { "0" }
                val key = "${item.packageName}|$userStr"
                if (key in privateKeys || !seenKeys.add(key)) continue
                normalized.add(
                    item.copy(
                        folderId = folderId,
                        position = normalized.size,
                        userHandleString = userStr,
                    )
                )
            }

            folderDao.deleteAllAppsInFolder(folderId)
            if (normalized.isNotEmpty()) {
                folderDao.upsertFolderApps(normalized)
                normalized.forEach { app ->
                    favoriteDao.deleteByPackageAndUser(app.packageName, app.userHandleString)
                }
            }
        }
    }

    suspend fun deleteFolder(folderId: Long) {
        database.withTransaction {
            folderDao.deleteAllAppsInFolder(folderId)
            folderDao.deleteFolder(folderId)
        }
    }

    suspend fun ungroupFolder(folderId: Long, privateKeys: Set<String> = emptySet()) {
        database.withTransaction {
            val allFavs = favoriteDao.getAllFavoritesOnce()
            val allFolders = folderDao.getAllFoldersOnce()
            val target = allFolders.firstOrNull { it.id == folderId } ?: return@withTransaction
            val contained = folderDao.getAppsForFolder(folderId)

            val remainingFolders = allFolders.filter { it.id != folderId }
            val existingTopKeys = allFavs.mapTo(HashSet()) {
                "${it.packageName}|${it.userHandleString.ifBlank { "0" }}"
            }

            val expandedFavs = ArrayList<FavoriteApp>(contained.size)
            for (item in contained) {
                val userStr = item.userHandleString.ifBlank { "0" }
                val key = "${item.packageName}|$userStr"
                if (key in privateKeys || !existingTopKeys.add(key)) continue
                expandedFavs.add(
                    FavoriteApp(
                        position = 0,
                        packageName = item.packageName,
                        activityClassName = item.activityClassName,
                        displayName = item.displayName,
                        userHandleString = userStr,
                    )
                )
            }

            val mixed = ArrayList<Pair<Int, Any>>(allFavs.size + allFolders.size)
            allFavs.forEach { mixed.add(it.position to it) }
            remainingFolders.forEach { mixed.add(it.position to it) }
            mixed.add(target.position to expandedFavs)
            mixed.sortBy { it.first }

            val finalFavs = ArrayList<FavoriteApp>(allFavs.size + expandedFavs.size)
            val finalFolders = ArrayList<Pair<Long, Int>>(remainingFolders.size)
            var nextPos = 0
            for ((_, item) in mixed) {
                when (item) {
                    is FavoriteApp -> {
                        finalFavs.add(item.copy(position = nextPos))
                        nextPos += 1
                    }
                    is HomeFolder -> {
                        finalFolders.add(item.id to nextPos)
                        nextPos += 1
                    }
                    is List<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        (item as List<FavoriteApp>).forEach { fav ->
                            finalFavs.add(fav.copy(position = nextPos))
                            nextPos += 1
                        }
                    }
                }
            }

            folderDao.deleteAllAppsInFolder(folderId)
            folderDao.deleteFolder(folderId)
            favoriteDao.deleteAll()
            if (finalFavs.isNotEmpty()) {
                favoriteDao.insertAll(finalFavs)
            }
            for ((id, pos) in finalFolders) {
                folderDao.updateFolderPosition(id, pos)
            }
        }
    }

    suspend fun saveHomeLayout(
        draft: HomeEditDraft,
        folderFallbackName: String,
        privateKeys: Set<String> = emptySet(),
    ) {
        database.withTransaction {
            val existingFolderIds = folderDao.getAllFoldersOnce().mapTo(HashSet()) { it.id }
            val keptFolderIds = draft.entries
                .filterIsInstance<HomeEditEntry.Folder>()
                .mapNotNullTo(HashSet()) { if (it.id > 0L) it.id else null }

            for (removedId in (existingFolderIds - keptFolderIds)) {
                folderDao.deleteAllAppsInFolder(removedId)
                folderDao.deleteFolder(removedId)
            }

            val newFavorites = ArrayList<FavoriteApp>(draft.entries.size)
            val seenFavKeys = HashSet<String>(draft.entries.size)

            draft.entries.forEachIndexed { index, entry ->
                when (entry) {
                    is HomeEditEntry.App -> {
                        val userStr = entry.favorite.userHandleString.ifBlank { "0" }
                        val key = "${entry.favorite.packageName}|$userStr"
                        if (key !in privateKeys && seenFavKeys.add(key)) {
                            newFavorites.add(
                                entry.favorite.copy(
                                    position = index,
                                    userHandleString = userStr,
                                )
                            )
                        }
                    }
                    is HomeEditEntry.Folder -> {
                        val cleanName = normalizeFolderName(entry.name, folderFallbackName)
                        val persistedId = if (entry.id <= 0L) {
                            folderDao.insertFolder(HomeFolder(name = cleanName, position = index))
                        } else {
                            folderDao.updateFolderName(entry.id, cleanName)
                            folderDao.updateFolderPosition(entry.id, index)
                            entry.id
                        }
                        val rawApps = draft.folderApps[entry.id].orEmpty()
                        val seenInFolder = HashSet<String>(rawApps.size)
                        val normalizedApps = ArrayList<FolderApp>(rawApps.size)
                        for (appItem in rawApps) {
                            val userStr = appItem.userHandleString.ifBlank { "0" }
                            val key = "${appItem.packageName}|$userStr"
                            if (key in privateKeys || !seenInFolder.add(key)) continue
                            normalizedApps.add(
                                appItem.copy(
                                    folderId = persistedId,
                                    position = normalizedApps.size,
                                    userHandleString = userStr,
                                )
                            )
                        }
                        folderDao.deleteAllAppsInFolder(persistedId)
                        if (normalizedApps.isNotEmpty()) {
                            folderDao.upsertFolderApps(normalizedApps)
                        }
                    }
                }
            }

            favoriteDao.deleteAll()
            if (newFavorites.isNotEmpty()) {
                favoriteDao.insertAll(newFavorites)
            }
        }
    }

    /** Replaces the whole Home (favorites and folders) with a restored backup, in one transaction. */
    suspend fun replaceHomeLayout(
        favorites: List<FavoriteApp>,
        folders: List<RestoredFolder>,
    ) {
        database.withTransaction {
            folderDao.deleteAllFolderApps()
            folderDao.deleteAllFolders()
            favoriteDao.deleteAll()
            if (favorites.isNotEmpty()) favoriteDao.insertAll(favorites)
            for (folder in folders) {
                val folderId = folderDao.insertFolder(HomeFolder(name = folder.name, position = folder.position))
                if (folder.apps.isNotEmpty()) {
                    folderDao.upsertFolderApps(folder.apps.map { it.copy(folderId = folderId) })
                }
            }
        }
    }

    suspend fun pruneRemovedApp(
        packageName: String,
        userSerialNumber: Long,
        isProfilePaused: Boolean,
    ) {
        if (isProfilePaused) return
        val userStr = userSerialNumber.toString()
        database.withTransaction {
            folderDao.deleteAppsByPackageAndUser(packageName, userStr)
            favoriteDao.deleteByPackageAndUser(packageName, userStr)
        }
    }

    private suspend fun compactFolderAppsInTx(folderId: Long) {
        val remaining = folderDao.getAppsForFolder(folderId)
            .sortedBy { it.position }
            .mapIndexed { idx, app -> app.copy(position = idx) }
        folderDao.deleteAllAppsInFolder(folderId)
        if (remaining.isNotEmpty()) {
            folderDao.upsertFolderApps(remaining)
        }
    }
}
