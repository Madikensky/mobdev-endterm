package kz.sitetracker.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        SiteEntity::class,
        IssueEntity::class,
        PendingIssueEntity::class,
        UserEntity::class,
        CurrentWeatherEntity::class,
        ForecastDayEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun siteDao(): SiteDao
    abstract fun issueDao(): IssueDao
    abstract fun pendingIssueDao(): PendingIssueDao
    abstract fun profileDao(): ProfileDao
    abstract fun weatherDao(): WeatherDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "site_tracker.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
