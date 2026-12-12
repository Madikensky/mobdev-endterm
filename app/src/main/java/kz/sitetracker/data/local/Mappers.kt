package kz.sitetracker.data.local

import kz.sitetracker.data.remote.IssueDto
import kz.sitetracker.data.remote.SiteDto
import kz.sitetracker.data.remote.UserDto
import java.time.Instant

/** Server timestamps are ISO-8601; a malformed one must not take the whole list down. */
private fun String.toEpochMillis(): Long = runCatching { Instant.parse(this).toEpochMilli() }.getOrDefault(0L)

fun SiteDto.toEntity() = SiteEntity(
    id = id,
    name = name,
    address = address,
    city = city,
    latitude = latitude,
    longitude = longitude,
    status = status,
    ownerId = ownerId,
    ownerName = owner?.name.orEmpty(),
    issueCount = count?.issues ?: 0,
    createdAt = createdAt.toEpochMillis(),
    updatedAt = updatedAt.toEpochMillis()
)

fun IssueDto.toEntity() = IssueEntity(
    id = id,
    siteId = siteId,
    siteName = site?.name.orEmpty(),
    siteOwnerId = site?.ownerId ?: 0,
    title = title,
    description = description,
    severity = severity,
    status = status,
    authorId = authorId,
    authorName = author?.name.orEmpty(),
    createdAt = createdAt.toEpochMillis(),
    updatedAt = updatedAt.toEpochMillis()
)

fun UserDto.toEntity(fetchedAt: Long) = UserEntity(
    id = id,
    email = email,
    name = name,
    role = role,
    createdAt = createdAt.toEpochMillis(),
    fetchedAt = fetchedAt
)
