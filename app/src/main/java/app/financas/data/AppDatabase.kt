package app.financas.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        AccountEntity::class,
        CardEntity::class,
        CategoryEntity::class,
        PersonEntity::class,
        RecurringEntity::class,
        AccountTransactionEntity::class,
        CardPurchaseEntity::class,
        CardInstallmentEntity::class,
        PurchaseSplitEntity::class,
        SettlementEntity::class,
        InvoicePaymentEntity::class,
    ],
    version = 2,
    exportSchema = false,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): FinanceDao

    companion object {
        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "financas.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** v2: tipo (entrada/saída) nas recorrentes e faturas pagas. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `recurring` ADD COLUMN `type` TEXT NOT NULL DEFAULT 'OUT'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `invoice_payments` (`cardId` INTEGER NOT NULL, `invoice` INTEGER NOT NULL, " +
                        "`paidOn` INTEGER NOT NULL, PRIMARY KEY(`cardId`, `invoice`), " +
                        "FOREIGN KEY(`cardId`) REFERENCES `cards`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
            }
        }
    }
}
