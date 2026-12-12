package kz.sitetracker.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
abstract class SiteDao {

    @Query("SELECT * FROM sites ORDER BY name COLLATE NOCASE")
    abstract fun observeAll(): Flow<List<SiteEntity>>

    @Query("SELECT * FROM sites WHERE id = :id")
    abstract fun observeById(id: Int): Flow<SiteEntity?>

    @Query("SELECT * FROM sites ORDER BY name COLLATE NOCASE")
    abstract suspend fun getAll(): List<SiteEntity>

    @Query("SELECT * FROM sites WHERE id = :id")
    abstract suspend fun getById(id: Int): SiteEntity?

    @Query("SELECT id FROM sites")
    abstract suspend fun ids(): List<Int>

    @Upsert
    abstract suspend fun upsert(site: SiteEntity)

    @Upsert
    abstract suspend fun upsertAll(sites: List<SiteEntity>)

    @Query("DELETE FROM sites WHERE id NOT IN (:keep)")
    abstract suspend fun deleteNotIn(keep: List<Int>)

    @Query("DELETE FROM sites")
    abstract suspend fun deleteAll()

    @Query("DELETE FROM sites WHERE id = :id")
    abstract suspend fun deleteById(id: Int)

    /** Makes the cache equal to the server's list without wiping rows that stay (their weather and issues survive). */
    @Transaction
    open suspend fun replaceAll(sites: List<SiteEntity>) {
        if (sites.isEmpty()) deleteAll() else {
            upsertAll(sites)
            deleteNotIn(sites.map { it.id })
        }
    }
}

@Dao
abstract class IssueDao {

    @Query("SELECT * FROM issues WHERE siteId = :siteId ORDER BY createdAt DESC, id DESC")
    abstract fun observeForSite(siteId: Int): Flow<List<IssueEntity>>

    @Query("SELECT * FROM issues ORDER BY createdAt DESC, id DESC")
    abstract fun observeAll(): Flow<List<IssueEntity>>

    @Query("SELECT id FROM issues WHERE siteOwnerId = :ownerId")
    abstract suspend fun idsOnSitesOwnedBy(ownerId: Int): List<Int>

    @Upsert
    abstract suspend fun upsert(issue: IssueEntity)

    @Upsert
    abstract suspend fun upsertAll(issues: List<IssueEntity>)

    @Query("DELETE FROM issues WHERE siteId = :siteId AND id NOT IN (:keep)")
    abstract suspend fun deleteForSiteNotIn(siteId: Int, keep: List<Int>)

    @Query("DELETE FROM issues WHERE siteId = :siteId")
    abstract suspend fun deleteForSite(siteId: Int)

    @Query("DELETE FROM issues WHERE id = :id")
    abstract suspend fun deleteById(id: Int)

    @Transaction
    open suspend fun replaceForSite(siteId: Int, issues: List<IssueEntity>) {
        if (issues.isEmpty()) deleteForSite(siteId) else {
            upsertAll(issues)
            deleteForSiteNotIn(siteId, issues.map { it.id })
        }
    }
}

@Dao
abstract class PendingIssueDao {

    @Query("SELECT * FROM pending_issues WHERE authorId = :authorId ORDER BY localId")
    abstract fun observe(authorId: Int): Flow<List<PendingIssueEntity>>

    @Query("SELECT * FROM pending_issues WHERE authorId = :authorId AND siteId = :siteId ORDER BY localId DESC")
    abstract fun observeForSite(authorId: Int, siteId: Int): Flow<List<PendingIssueEntity>>

    @Query("SELECT * FROM pending_issues WHERE authorId = :authorId AND error IS NULL ORDER BY localId")
    abstract suspend fun sendable(authorId: Int): List<PendingIssueEntity>

    @Insert
    abstract suspend fun insert(issue: PendingIssueEntity): Long

    @Query("UPDATE pending_issues SET error = :error WHERE localId = :localId")
    abstract suspend fun setError(localId: Long, error: String?)

    @Query("DELETE FROM pending_issues WHERE localId = :localId")
    abstract suspend fun delete(localId: Long)

    @Query("DELETE FROM pending_issues WHERE authorId = :authorId")
    abstract suspend fun deleteForAuthor(authorId: Int)
}

@Dao
abstract class ProfileDao {

    @Query("SELECT * FROM profile LIMIT 1")
    abstract fun observe(): Flow<UserEntity?>

    @Query("SELECT * FROM profile LIMIT 1")
    abstract suspend fun get(): UserEntity?

    @Upsert
    abstract suspend fun upsert(user: UserEntity)

    @Query("DELETE FROM profile")
    abstract suspend fun clear()
}

@Dao
abstract class WeatherDao {

    @Transaction
    @Query("SELECT * FROM weather_current")
    abstract fun observeAll(): Flow<List<CachedConditions>>

    @Transaction
    @Query("SELECT * FROM weather_current WHERE siteId = :siteId")
    abstract fun observe(siteId: Int): Flow<CachedConditions?>

    @Query("SELECT siteId, fetchedAt, latitude, longitude FROM weather_current")
    abstract suspend fun stamps(): List<CacheStamp>

    @Upsert
    abstract suspend fun upsertCurrent(current: CurrentWeatherEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertDays(days: List<ForecastDayEntity>)

    @Query("DELETE FROM forecast_days WHERE siteId = :siteId")
    abstract suspend fun deleteDays(siteId: Int)

    /** Replaces the cached weather of one site atomically, so readers never see a half-written forecast. */
    @Transaction
    open suspend fun replace(current: CurrentWeatherEntity, days: List<ForecastDayEntity>) {
        upsertCurrent(current)
        deleteDays(current.siteId)
        insertDays(days)
    }
}
