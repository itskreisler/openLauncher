package io.github.bonfiglioalessio.openlauncher.data.backup

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import io.github.bonfiglioalessio.openlauncher.data.db.OpenLauncherDatabase
import io.github.bonfiglioalessio.openlauncher.data.model.FavoriteApp
import io.github.bonfiglioalessio.openlauncher.data.model.FolderApp
import io.github.bonfiglioalessio.openlauncher.data.model.HomeFolder
import io.github.bonfiglioalessio.openlauncher.data.model.StoredHomeWidget
import io.github.bonfiglioalessio.openlauncher.data.model.TodoTask
import io.github.bonfiglioalessio.openlauncher.data.repository.HomeFolderRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class BackupRestoreStorageTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val db = Room.inMemoryDatabaseBuilder(
        RuntimeEnvironment.getApplication(),
        OpenLauncherDatabase::class.java,
    ).allowMainThreadQueries().build()

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `restoring settings resets what the backup lacks and leaves widgets alone`() =
        runTest(UnconfinedTestDispatcher()) {
            val file = tempFolder.newFile("prefs_${System.nanoTime()}.preferences_pb")
            val repo = PrefsRepository(
                PreferenceDataStoreFactory.create(scope = backgroundScope, produceFile = { file }),
            )
            val widget = StoredHomeWidget(appWidgetId = 5, packageName = "com.weather.app", userSerialNumber = 0L)
            repo.setLeftHandMode(true)
            repo.setWallpaperDimPercent(40)
            repo.setAppHidden("com.old.app|0", hidden = true)
            repo.addHomeWidget(widget)

            repo.replaceValues(RESTORED_PREF_KEYS, mapOf(Pair(PrefsRepository.TEXT_SIZE_SCALE, 120)))

            val prefs = repo.homePrefs.first()
            assertEquals(false, prefs.leftHandMode)
            assertEquals(0, prefs.wallpaperDimPercent)
            assertEquals(1.2f, prefs.textSizeScale, 0.001f)
            assertTrue(repo.hiddenAppKeys.first().isEmpty())
            assertEquals(listOf(widget), prefs.homeWidgets)
        }

    @Test
    fun `restoring Home replaces favorites and folders, and to-dos get new ids`() = runTest {
        val favoriteDao = db.favoriteDao()
        val folderDao = db.folderDao()
        val todoDao = db.todoTaskDao()
        val repo = HomeFolderRepository(db, favoriteDao, folderDao)
        favoriteDao.insertAll(listOf(FavoriteApp(position = 0, packageName = "com.old.app", displayName = "Old")))
        val oldFolder = folderDao.insertFolder(HomeFolder(name = "Old", position = 1))
        folderDao.upsertFolderApps(listOf(FolderApp(folderId = oldFolder, position = 0, packageName = "com.old.two", displayName = "Two")))
        todoDao.insert(TodoTask(text = "Old task"))

        repo.replaceHomeLayout(
            favorites = listOf(FavoriteApp(position = 1, packageName = "com.new.app", displayName = "New")),
            folders = listOf(
                RestoredFolder(
                    name = "Games",
                    position = 0,
                    apps = listOf(FolderApp(folderId = 0, position = 0, packageName = "com.game.app", displayName = "Game")),
                ),
            ),
        )
        todoDao.replaceAll(listOf(TodoTask(id = 99, text = "New task", createdAt = 5L)))

        assertEquals(listOf("com.new.app"), favoriteDao.getAllFavoritesOnce().map { it.packageName })
        val folder = folderDao.getAllFoldersOnce().single()
        assertEquals("Games" to 0, folder.name to folder.position)
        assertEquals(listOf("com.game.app"), folderDao.getAllFolderAppsOnce().map { it.packageName })
        assertEquals(folder.id, folderDao.getAllFolderAppsOnce().single().folderId)
        val todo = todoDao.getAllOnce().single()
        assertEquals("New task", todo.text)
        assertTrue(todo.id != 99L)
    }
}
