package ar.mimbi.selfie.data.db

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseMigrationTest {

    private val testDb = "migration-test"

    @get:Rule
    val helper: MigrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun testMigrationVersions() {
        assertEquals(8, AppDatabase.MIGRATION_8_9.startVersion)
        assertEquals(9, AppDatabase.MIGRATION_8_9.endVersion)

        assertEquals(9, AppDatabase.MIGRATION_9_10.startVersion)
        assertEquals(10, AppDatabase.MIGRATION_9_10.endVersion)

        assertEquals(10, AppDatabase.MIGRATION_10_11.startVersion)
        assertEquals(11, AppDatabase.MIGRATION_10_11.endVersion)
    }

    @Test
    fun testMigration8To11PreservesDataAndDropsOldTables() {
        // Create v8 database
        var db = helper.createDatabase(testDb, 8)
        db.execSQL(
            """
            INSERT INTO print_pages (id, templateId, templateVersion, templateSnapshotJson, pageNumber, slotCount, createdAt, readyAt, status, wasPartial, statusMessage, lastPrintJobId, printedAt)
            VALUES (1, 1, 1, '{}', 1, 2, 1000, 1005, 'READY', 0, NULL, NULL, NULL)
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO print_items (id, pageId, slotIndex, photoUri, sequence, status)
            VALUES (10, 1, 0, 'file:///photo1.jpg', 1, 'READY')
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO print_templates (id, description, slotsJson, version, isActive, quality, colorMode, widthCm, heightCm, isFullWidth, pageType)
            VALUES (1, 'Old Template', '[]', 1, 1, 'Alta', 'Color', 21.0, 29.7, 1, 'A4')
            """.trimIndent(),
        )
        db.execSQL(
            """
            INSERT INTO printer_configs (id, selectedPrinterId, printerType, settingsJson)
            VALUES ('default', 'printer-1', 'CUPS', '{}')
            """.trimIndent(),
        )
        db.close()

        // Migrate v8 -> v11
        db = helper.runMigrationsAndValidate(
            testDb,
            11,
            true,
            AppDatabase.MIGRATION_8_9,
            AppDatabase.MIGRATION_9_10,
            AppDatabase.MIGRATION_10_11,
        )

        // Verify data in print_pages and print_items survived
        val pageCursor = db.query("SELECT * FROM print_pages WHERE id = 1")
        assertTrue(pageCursor.moveToFirst())
        assertEquals("READY", pageCursor.getString(pageCursor.getColumnIndexOrThrow("status")))
        pageCursor.close()

        val itemCursor = db.query("SELECT * FROM print_items WHERE id = 10")
        assertTrue(itemCursor.moveToFirst())
        assertEquals("file:///photo1.jpg", itemCursor.getString(itemCursor.getColumnIndexOrThrow("photoUri")))
        itemCursor.close()

        // Verify print_templates and printer_configs tables were dropped
        val tablesCursor = db.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name IN ('print_templates', 'printer_configs')",
        )
        assertFalse(tablesCursor.moveToFirst())
        tablesCursor.close()
    }

    @Test
    fun testMigration9To10CreatesIndices() {
        var db = helper.createDatabase(testDb, 9)
        db.close()

        db = helper.runMigrationsAndValidate(
            testDb,
            10,
            true,
            AppDatabase.MIGRATION_9_10,
        )

        val indexCursor = db.query(
            """
            SELECT name FROM sqlite_master WHERE type='index' AND name IN (
                'index_print_items_pageId',
                'index_print_pages_status',
                'index_print_pages_templateId_templateVersion_status'
            )
            """.trimIndent(),
        )
        val indexNames = mutableSetOf<String>()
        while (indexCursor.moveToNext()) {
            indexNames.add(indexCursor.getString(0))
        }
        indexCursor.close()

        assertTrue(indexNames.contains("index_print_items_pageId"))
        assertTrue(indexNames.contains("index_print_pages_status"))
        assertTrue(indexNames.contains("index_print_pages_templateId_templateVersion_status"))
    }

    @Test
    fun testMigration10To11DropsPrinterConfigsTable() {
        var db = helper.createDatabase(testDb, 10)
        db.execSQL(
            """
            INSERT INTO printer_configs (id, selectedPrinterId, printerType, settingsJson)
            VALUES ('default', 'printer-1', 'CUPS', '{}')
            """.trimIndent(),
        )
        db.close()

        db = helper.runMigrationsAndValidate(
            testDb,
            11,
            true,
            AppDatabase.MIGRATION_10_11,
        )

        val tableCursor = db.query(
            "SELECT name FROM sqlite_master WHERE type='table' AND name = 'printer_configs'",
        )
        assertFalse(tableCursor.moveToFirst())
        tableCursor.close()
    }
}
