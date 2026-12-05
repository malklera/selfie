package ar.mimbi.selfie.data.db

import org.junit.Assert.assertEquals
import org.junit.Test

class AppDatabaseMigrationTest {

    @Test
    fun testMigration9To10Versions() {
        assertEquals(9, AppDatabase.MIGRATION_9_10.startVersion)
        assertEquals(10, AppDatabase.MIGRATION_9_10.endVersion)
    }

    @Test
    fun testMigration10To11Versions() {
        assertEquals(10, AppDatabase.MIGRATION_10_11.startVersion)
        assertEquals(11, AppDatabase.MIGRATION_10_11.endVersion)
    }
}
