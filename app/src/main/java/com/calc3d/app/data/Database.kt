package com.calc3d.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface FilamentDao {
    @Query("SELECT * FROM filaments ORDER BY archived, brand, material, colorName")
    fun observeAll(): Flow<List<Filament>>
    @Query("SELECT * FROM filaments") suspend fun all(): List<Filament>
    @Query("SELECT * FROM filaments WHERE colorId = :colorId") suspend fun byColor(colorId: Long): List<Filament>
    @Query("SELECT * FROM filaments WHERE id = :id") suspend fun get(id: Long): Filament?
    @Upsert suspend fun upsert(f: Filament): Long
    @Delete suspend fun delete(f: Filament)
    @Query("UPDATE filaments SET remainingG = MAX(0, remainingG - :grams) WHERE id = :id")
    suspend fun consume(id: Long, grams: Double)
    @Query("DELETE FROM filaments") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Filament>)
}

@Dao
interface ColorDao {
    @Query("SELECT * FROM colors") fun observeAll(): Flow<List<FilamentColor>>
    @Query("SELECT * FROM colors") suspend fun all(): List<FilamentColor>
    @Query("SELECT * FROM colors WHERE id = :id") suspend fun get(id: Long): FilamentColor?
    @Upsert suspend fun upsert(c: FilamentColor): Long
    @Delete suspend fun delete(c: FilamentColor)
    @Query("DELETE FROM colors") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<FilamentColor>)
}

@Dao
interface BrandDao {
    @Query("SELECT * FROM brands ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<Brand>>
    @Query("SELECT * FROM brands") suspend fun all(): List<Brand>
    @Insert suspend fun insert(b: Brand): Long
    @Delete suspend fun delete(b: Brand)
    @Query("DELETE FROM brands") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Brand>)
}

@Dao
interface PrinterDao {
    @Query("SELECT * FROM printers ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<Printer>>
    @Query("SELECT * FROM printers") suspend fun all(): List<Printer>
    @Upsert suspend fun upsert(p: Printer): Long
    @Delete suspend fun delete(p: Printer)
    @Query("UPDATE printers SET isDefault = 0") suspend fun clearDefault()
    @Query("DELETE FROM printers") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Printer>)
}

@Dao
interface PrintJobDao {
    @Query("SELECT * FROM print_jobs ORDER BY createdAt DESC") fun observeAll(): Flow<List<PrintJob>>
    @Query("SELECT * FROM print_jobs") suspend fun all(): List<PrintJob>
    @Insert suspend fun insert(j: PrintJob): Long
    @Delete suspend fun delete(j: PrintJob)
    @Query("UPDATE print_jobs SET printerId = :to WHERE printerId = :from") suspend fun move(from: Long, to: Long)
    @Query("DELETE FROM print_jobs") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<PrintJob>)
}

@Dao
interface CollectionDao {
    @Query("SELECT * FROM collections ORDER BY description COLLATE NOCASE") fun observeAll(): Flow<List<ProjectCollection>>
    @Query("SELECT * FROM collections") suspend fun all(): List<ProjectCollection>
    @Upsert suspend fun upsert(c: ProjectCollection): Long
    @Delete suspend fun delete(c: ProjectCollection)
    @Query("UPDATE projects SET collectionId = 0, collectionOrigin = 0 WHERE collectionId = :id") suspend fun detachProjects(id: Long)
    @Query("DELETE FROM collections") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<ProjectCollection>)
}

@Dao
interface AccessoryDao {
    @Query("SELECT * FROM accessories ORDER BY name COLLATE NOCASE") fun observeAll(): Flow<List<Accessory>>
    @Query("SELECT * FROM accessories") suspend fun all(): List<Accessory>
    @Upsert suspend fun upsert(a: Accessory): Long
    @Delete suspend fun delete(a: Accessory)
    @Query("DELETE FROM accessories") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Accessory>)
}

@Dao
interface ProjectDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC") fun observeAll(): Flow<List<Project>>
    @Query("SELECT * FROM projects") suspend fun all(): List<Project>
    @Query("SELECT * FROM projects WHERE id = :id") suspend fun get(id: Long): Project?
    @Query("SELECT * FROM projects WHERE id = :id") fun observe(id: Long): Flow<Project?>
    @Upsert suspend fun upsert(p: Project): Long
    @Delete suspend fun delete(p: Project)
    @Query("SELECT COUNT(*) FROM projects WHERE imported = 1") suspend fun importedCount(): Int
    @Query("DELETE FROM projects") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Project>)
}

@Dao
interface QuoteDao {
    @Query("SELECT * FROM quotes ORDER BY updatedAt DESC") fun observeAll(): Flow<List<Quote>>
    @Query("SELECT * FROM quotes") suspend fun all(): List<Quote>
    @Query("SELECT * FROM quotes WHERE id = :id") suspend fun get(id: Long): Quote?
    @Query("SELECT * FROM quotes WHERE id = :id") fun observe(id: Long): Flow<Quote?>
    @Upsert suspend fun upsert(q: Quote): Long
    @Delete suspend fun delete(q: Quote)
    @Query("DELETE FROM quotes") suspend fun clear()
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(l: List<Quote>)
}

@Database(entities = [Filament::class, FilamentColor::class, Brand::class, ProjectCollection::class, Printer::class, PrintJob::class, Accessory::class, Project::class, Quote::class], version = 9, exportSchema = true)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun filaments(): FilamentDao
    abstract fun colors(): ColorDao
    abstract fun brands(): BrandDao
    abstract fun collections(): CollectionDao
    abstract fun printers(): PrinterDao
    abstract fun printJobs(): PrintJobDao
    abstract fun accessories(): AccessoryDao
    abstract fun projects(): ProjectDao
    abstract fun quotes(): QuoteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(ctx: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, AppDatabase::class.java, "calc3d.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9)
                .build().also { instance = it }
        }
    }
}

/** v1 -> v2: grupos de cor, marcas e ligação rolo -> cor. Os grupos são preenchidos pelo Repository.ensureColors(). */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `colors` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `material` TEXT NOT NULL, `finish` TEXT NOT NULL, `name` TEXT NOT NULL, `hex` TEXT NOT NULL, `lowStockG` REAL NOT NULL, `archived` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `brands` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL)")
        db.execSQL("ALTER TABLE `filaments` ADD COLUMN `colorId` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `filaments` ADD COLUMN `purchasedAt` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `filaments` ADD COLUMN `note` TEXT NOT NULL DEFAULT ''")
    }
}

/** v2 -> v3: versões (Print Files) por item do portfólio. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `projects` ADD COLUMN `versionsJson` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `projects` ADD COLUMN `selectedVersion` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v3 -> v4: coleções de projetos. */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `collections` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `description` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("ALTER TABLE `projects` ADD COLUMN `collectionId` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v4 -> v5: impressoras, registro de impressões e impressora do pedido. A impressora padrão é criada no Repository. */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `printers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `watts` REAL NOT NULL, `pricePaid` REAL NOT NULL, `isDefault` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `print_jobs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `printerId` INTEGER NOT NULL, `name` TEXT NOT NULL, `projectId` INTEGER NOT NULL, `quoteId` INTEGER NOT NULL, `pieces` INTEGER NOT NULL, `hours` REAL NOT NULL, `cost` REAL NOT NULL, `revenue` REAL NOT NULL, `createdAt` INTEGER NOT NULL)")
        db.execSQL("ALTER TABLE `quotes` ADD COLUMN `printerId` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v5 -> v6: coleções lembram o link do MakerWorld para sincronizar. */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `collections` ADD COLUMN `sourceUrl` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `collections` ADD COLUMN `lastSyncAt` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v6 -> v7: estoque de insumos e acessórios. */
val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `accessories` ADD COLUMN `stockQty` REAL")
        db.execSQL("ALTER TABLE `accessories` ADD COLUMN `lowStock` REAL NOT NULL DEFAULT 0")
    }
}

/** v7 -> v8: expectativa de entrega do orçamento. */
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `quotes` ADD COLUMN `deliveryAt` INTEGER NOT NULL DEFAULT 0")
    }
}

/** v8 -> v9: quem pôs o projeto na coleção. Os criados pela sincronização ficam como "a confirmar" (-1). */
val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `projects` ADD COLUMN `collectionOrigin` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("UPDATE `projects` SET `collectionOrigin` = -1 WHERE `tags` = 'makerworld' AND `collectionId` IN (SELECT `id` FROM `collections` WHERE `sourceUrl` <> '')")
    }
}
