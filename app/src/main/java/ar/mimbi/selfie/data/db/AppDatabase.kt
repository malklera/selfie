package ar.mimbi.selfie.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ar.mimbi.selfie.printing.persistence.PrintItemDao
import ar.mimbi.selfie.printing.persistence.PrintItemEntity
import ar.mimbi.selfie.printing.persistence.PrintPageDao
import ar.mimbi.selfie.printing.persistence.PrintPageEntity
import ar.mimbi.selfie.printing.persistence.PrinterConfigEntity

/**
 *
 */
@Database(
    entities = [
        ErrorLog::class,
        PrintPageEntity::class,
        PrintItemEntity::class,
        PrinterConfigEntity::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    /**
     *
     */
    abstract fun errorLogDao(): ErrorLogDao
    /**
     *
     */
    abstract fun printPageDao(): PrintPageDao
    /**
     *
     */
    abstract fun printItemDao(): PrintItemDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        // Templates now live in code (DefaultTemplates). Drop their old table,
        // keeping the print queue intact.
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(
                /**
                 *
                 */
                db: SupportSQLiteDatabase) {
                db.execSQL("DROP TABLE IF EXISTS `print_templates`")
            }
        }

        /**
         *
         */
        val MIGRATION_9_10: Migration = object : Migration(9, 10) {
            override fun migrate(
                /**
                 *
                 */
                db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_print_items_pageId` ON `print_items` (`pageId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_print_pages_status` ON `print_pages` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_print_pages_templateId_templateVersion_status` ON `print_pages` (`templateId`, `templateVersion`, `status`)")
            }
        }

        /**
         *
         */
        fun getDatabase(
            /**
             *
             */
            context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "selfie_database"
                )
                    .addMigrations(MIGRATION_8_9, MIGRATION_9_10)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
