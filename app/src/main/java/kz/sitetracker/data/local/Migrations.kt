package kz.sitetracker.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** v1 -> v2: adds the weather cache tables. Existing sites and inspections are untouched. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        MIGRATION_1_2_SQL.forEach(db::execSQL)
    }
}

/** Kept as plain strings so a unit test can verify them against the exported schema (schemas/2.json). */
val MIGRATION_1_2_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `weather_current` (`siteId` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `observedAt` TEXT NOT NULL, `temperature` REAL NOT NULL, `feelsLike` REAL NOT NULL, `humidity` INTEGER NOT NULL, `precipitation` REAL NOT NULL, `windSpeed` REAL NOT NULL, `windGusts` REAL NOT NULL, `weatherCode` INTEGER NOT NULL, `elevation` REAL, PRIMARY KEY(`siteId`), FOREIGN KEY(`siteId`) REFERENCES `sites`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE TABLE IF NOT EXISTS `forecast_days` (`siteId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `weatherCode` INTEGER NOT NULL, `temperatureMax` REAL NOT NULL, `temperatureMin` REAL NOT NULL, `precipitationSum` REAL NOT NULL, `windGustsMax` REAL NOT NULL, PRIMARY KEY(`siteId`, `epochDay`), FOREIGN KEY(`siteId`) REFERENCES `sites`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
)

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        (MIGRATION_2_3_DROPS + MIGRATION_2_3_SQL).forEach(db::execSQL)
    }
}

/**
 * v2 -> v3: the app now mirrors our own backend. Sites are keyed by their server id and issues replace the old local
 * "inspections", so those tables change shape. In v2 they only held pre-release local test data and a re-downloadable
 * cache (weather), so they are dropped (children first) and recreated; the server is the source of truth and the
 * first refresh refills them.
 */
val MIGRATION_2_3_DROPS = listOf(
    "DROP TABLE IF EXISTS `forecast_days`",
    "DROP TABLE IF EXISTS `weather_current`",
    "DROP TABLE IF EXISTS `inspections`",
    "DROP TABLE IF EXISTS `sites`"
)

/** Kept as plain strings so a unit test can verify them against the exported schema (schemas/3.json). */
val MIGRATION_2_3_SQL = listOf(
    "CREATE TABLE IF NOT EXISTS `sites` (`id` INTEGER NOT NULL, `name` TEXT NOT NULL, `address` TEXT, `city` TEXT, `latitude` REAL, `longitude` REAL, `status` TEXT NOT NULL, `ownerId` INTEGER NOT NULL, `ownerName` TEXT NOT NULL, `issueCount` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `issues` (`id` INTEGER NOT NULL, `siteId` INTEGER NOT NULL, `siteName` TEXT NOT NULL, `siteOwnerId` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT, `severity` TEXT NOT NULL, `status` TEXT NOT NULL, `authorId` INTEGER NOT NULL, `authorName` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`siteId`) REFERENCES `sites`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE INDEX IF NOT EXISTS `index_issues_siteId` ON `issues` (`siteId`)",
    "CREATE TABLE IF NOT EXISTS `pending_issues` (`localId` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `authorId` INTEGER NOT NULL, `siteId` INTEGER NOT NULL, `title` TEXT NOT NULL, `description` TEXT, `severity` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `error` TEXT)",
    "CREATE INDEX IF NOT EXISTS `index_pending_issues_authorId` ON `pending_issues` (`authorId`)",
    "CREATE TABLE IF NOT EXISTS `profile` (`id` INTEGER NOT NULL, `email` TEXT NOT NULL, `name` TEXT NOT NULL, `role` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))",
    "CREATE TABLE IF NOT EXISTS `weather_current` (`siteId` INTEGER NOT NULL, `fetchedAt` INTEGER NOT NULL, `latitude` REAL NOT NULL, `longitude` REAL NOT NULL, `observedAt` TEXT NOT NULL, `temperature` REAL NOT NULL, `feelsLike` REAL NOT NULL, `humidity` INTEGER NOT NULL, `precipitation` REAL NOT NULL, `windSpeed` REAL NOT NULL, `windGusts` REAL NOT NULL, `weatherCode` INTEGER NOT NULL, `elevation` REAL, PRIMARY KEY(`siteId`), FOREIGN KEY(`siteId`) REFERENCES `sites`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
    "CREATE TABLE IF NOT EXISTS `forecast_days` (`siteId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, `weatherCode` INTEGER NOT NULL, `temperatureMax` REAL NOT NULL, `temperatureMin` REAL NOT NULL, `precipitationSum` REAL NOT NULL, `windGustsMax` REAL NOT NULL, PRIMARY KEY(`siteId`, `epochDay`), FOREIGN KEY(`siteId`) REFERENCES `sites`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
)
