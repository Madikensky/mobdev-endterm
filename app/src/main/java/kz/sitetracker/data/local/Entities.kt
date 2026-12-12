package kz.sitetracker.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kz.sitetracker.data.Issue
import kz.sitetracker.data.IssueStatus
import kz.sitetracker.data.PendingIssue
import kz.sitetracker.data.Role
import kz.sitetracker.data.Severity
import kz.sitetracker.data.Site
import kz.sitetracker.data.SiteStatus
import kz.sitetracker.data.User
import java.time.Instant

/** Local copy of a site on the server; [id] is the server id. Refreshed by the repository, never edited by the UI directly. */
@Entity(tableName = "sites")
data class SiteEntity(
    @PrimaryKey val id: Int,
    val name: String,
    val address: String?,
    val city: String?,
    val latitude: Double?,
    val longitude: Double?,
    val status: String,
    val ownerId: Int,
    val ownerName: String,
    val issueCount: Int,
    val createdAt: Long,
    val updatedAt: Long
)

/** Local copy of an issue on the server. Deleting its site removes it. */
@Entity(
    tableName = "issues",
    foreignKeys = [
        ForeignKey(
            entity = SiteEntity::class,
            parentColumns = ["id"],
            childColumns = ["siteId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("siteId")]
)
data class IssueEntity(
    @PrimaryKey val id: Int,
    val siteId: Int,
    val siteName: String,
    val siteOwnerId: Int,
    val title: String,
    val description: String?,
    val severity: String,
    val status: String,
    val authorId: Int,
    val authorName: String,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * Outbox: issues the user wrote while offline. They live only on this device until the sync sends them.
 * No foreign key on purpose: the site may disappear on the server meanwhile, and the user must still see why.
 */
@Entity(tableName = "pending_issues", indices = [Index("authorId")])
data class PendingIssueEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val authorId: Int,
    val siteId: Int,
    val title: String,
    val description: String?,
    val severity: String,
    val createdAt: Long,
    val error: String?
)

/** The signed-in user as last confirmed by the server; a single row, removed on logout. Lets the profile work offline. */
@Entity(tableName = "profile")
data class UserEntity(
    @PrimaryKey val id: Int,
    val email: String,
    val name: String,
    val role: String,
    val createdAt: Long,
    val fetchedAt: Long
)

fun SiteEntity.toDomain() = Site(
    id = id,
    name = name,
    address = address,
    city = city,
    latitude = latitude,
    longitude = longitude,
    status = SiteStatus.parse(status),
    ownerId = ownerId,
    ownerName = ownerName,
    issueCount = issueCount,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

fun IssueEntity.toDomain() = Issue(
    id = id,
    title = title,
    description = description,
    severity = Severity.parse(severity),
    status = IssueStatus.parse(status),
    siteId = siteId,
    siteName = siteName,
    siteOwnerId = siteOwnerId,
    authorId = authorId,
    authorName = authorName,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt)
)

fun PendingIssueEntity.toDomain() = PendingIssue(
    localId = localId,
    siteId = siteId,
    title = title,
    description = description,
    severity = Severity.parse(severity),
    createdAt = Instant.ofEpochMilli(createdAt),
    error = error
)

fun UserEntity.toDomain() = User(
    id = id,
    email = email,
    name = name,
    role = Role.parse(role),
    createdAt = Instant.ofEpochMilli(createdAt)
)
