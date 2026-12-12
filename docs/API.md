# Site Tracker API

REST API for tracking construction sites and the issues reported on them.

- **Base URL:** `http://localhost:3000` (backend)
- **Format:** JSON requests and responses (`Content-Type: application/json`)
- **Auth:** a JWT stored in an `httpOnly` cookie named `token`, set by signup/login and cleared by logout. Send it back with every request (browsers and Postman do this automatically).
- **Mobile auth:** send the header `X-Client: mobile` on signup/login to also receive the token in the response body (`{ "data": User, "token": "..." }`), then send `Authorization: Bearer <token>` on every request. Web clients never get the token in the body, so it stays out of reach of scripts.

## Access levels

| Level | Who | Can do |
|---|---|---|
| Guest | no cookie | read sites and issues, sign up, log in |
| User | logged in | everything a guest can, plus create sites, report issues, manage own data |
| Owner | creator of a site | edit/delete that site; change or delete any issue on it |
| Author | creator of an issue | edit/delete that issue |
| Admin | `role = ADMIN` | edit/delete any site or issue |

## Response conventions

Success with a body:

```json
{ "data": { } }
```

Lists add pagination info:

```json
{ "data": [ ], "meta": { "page": 1, "limit": 10, "total": 42, "totalPages": 5 } }
```

Errors always use one shape:

```json
{ "error": { "message": "Validation failed", "details": [ { "field": "email", "message": "Invalid email address" } ] } }
```

`details` is present only for validation errors (400).

| Status | Meaning |
|---|---|
| 200 | OK |
| 201 | Created |
| 204 | Deleted / logged out (no body) |
| 400 | Validation failed or malformed JSON |
| 401 | Not logged in, bad credentials, or wrong current password |
| 403 | Logged in but not allowed (not the owner/author) |
| 404 | Resource or route not found |
| 409 | Duplicate (email already registered) |
| 500 | Unexpected server error |

## Data models

**User** `{ id, email, name, role: USER|ADMIN, createdAt }` (the password hash is never returned)

**Site** `{ id, name, address|null, city|null, latitude|null, longitude|null, status: ACTIVE|PAUSED|COMPLETED, createdAt, updatedAt, ownerId, owner: {id, name}, _count: {issues} }`

**Issue** `{ id, title, description|null, severity: LOW|MEDIUM|HIGH, status: OPEN|IN_PROGRESS|RESOLVED, createdAt, updatedAt, siteId, authorId, author: {id, name}, site: {id, name, ownerId} }`

Relations: a User owns many Sites; a Site has many Issues; a User authors many Issues. Deleting a user deletes their sites and issues; deleting a site deletes its issues.

## Common list query parameters

Every list endpoint accepts:

| Param | Default | Notes |
|---|---|---|
| `page` | 1 | integer >= 1 |
| `limit` | 10 | 1 to 50 |
| `sort` | `createdAt` | field whitelist per endpoint (below); anything else gives 400 |
| `order` | `desc` | `asc` or `desc` |
| `search` | none | case-insensitive substring match |

## Endpoints

| # | Method | Path | Auth | Success |
|---|---|---|---|---|
| 1 | GET | `/health` | none | 200 |
| 2 | POST | `/api/auth/signup` | none | 201 |
| 3 | POST | `/api/auth/login` | none | 200 |
| 4 | POST | `/api/auth/logout` | none | 204 |
| 5 | GET | `/api/auth/me` | user | 200 |
| 6 | PATCH | `/api/users/me` | user | 200 |
| 7 | DELETE | `/api/users/me` | user | 204 |
| 8 | GET | `/api/sites` | none | 200 |
| 9 | GET | `/api/sites/stats` | user | 200 |
| 10 | GET | `/api/sites/:id` | none | 200 |
| 11 | POST | `/api/sites` | user | 201 |
| 12 | PUT | `/api/sites/:id` | owner / admin | 200 |
| 13 | DELETE | `/api/sites/:id` | owner / admin | 204 |
| 14 | GET | `/api/sites/:siteId/issues` | none | 200 |
| 15 | POST | `/api/sites/:siteId/issues` | user | 201 |
| 16 | GET | `/api/issues` | user | 200 |
| 17 | GET | `/api/issues/:id` | none | 200 |
| 18 | PUT | `/api/issues/:id` | author / site owner / admin | 200 |
| 19 | DELETE | `/api/issues/:id` | author / site owner / admin | 204 |

### Auth

**POST `/api/auth/signup`**: create an account and log in (sets the cookie). New accounts are always `USER`.

```json
{ "email": "alice@example.com", "name": "Alice", "password": "at-least-8-chars" }
```

201 returns `{ "data": User }`. 400 invalid input, 409 email already registered.

**POST `/api/auth/login`**: `{ "email", "password" }`. 200 returns `{ "data": User }` and sets the cookie. 401 `Invalid email or password` (same message for unknown email and wrong password).

**POST `/api/auth/logout`**: clears the cookie. 204.

**GET `/api/auth/me`**: the current user. 200 `{ "data": User }`, 401 for guests.

### Users

**PATCH `/api/users/me`**: update own profile. Provide `name` and/or `newPassword`. Changing the password requires the correct `currentPassword`.

```json
{ "name": "New Name" }
{ "currentPassword": "old-password", "newPassword": "new-password-8+" }
```

200 `{ "data": User }`. 400 nothing to update / invalid, 401 wrong current password.

**DELETE `/api/users/me`**: delete own account together with own sites and issues. 204.

### Sites

**GET `/api/sites`**: public list.

| Param | Notes |
|---|---|
| `search` | matches name, address or city |
| `status` | `ACTIVE`, `PAUSED`, `COMPLETED` |
| `city` | exact city, case-insensitive |
| `mine` | `true` returns only the logged-in user's sites (400 for guests) |
| `sort` | `createdAt`, `name`, `city`, `status` |
| `page`, `limit`, `order` | see common params |

Example: `GET /api/sites?search=tower&status=ACTIVE&sort=name&order=asc&page=1&limit=9`

**GET `/api/sites/stats`**: counts for the logged-in user.

```json
{ "data": { "sites": { "ACTIVE": 2, "PAUSED": 1, "COMPLETED": 0 }, "totalSites": 3, "openIssues": 4 } }
```

`openIssues` counts unresolved issues on the user's sites.

**GET `/api/sites/:id`**: one site. 404 if missing, 400 if the id is not a positive integer.

**POST `/api/sites`**: body `{ "name" (required), "address", "city", "status", "latitude", "longitude" }`. Coordinates (-90..90, -180..180) are optional but must be sent together; the mobile app uses them to load live weather. 201 `{ "data": Site }`; the owner is the logged-in user.

**PUT `/api/sites/:id`**: partial update of the same fields (at least one). 403 unless owner or admin.

**DELETE `/api/sites/:id`**: 204; also deletes the site's issues. 403 unless owner or admin.

### Issues

**GET `/api/sites/:siteId/issues`**: public list of a site's issues.

| Param | Notes |
|---|---|
| `status` | `OPEN`, `IN_PROGRESS`, `RESOLVED` |
| `severity` | `LOW`, `MEDIUM`, `HIGH` |
| `search` | matches title or description |
| `sort` | `createdAt`, `severity`, `status`, `title` |

**POST `/api/sites/:siteId/issues`**: any logged-in user can report an issue. Body `{ "title" (required), "description", "severity" }`. 201 `{ "data": Issue }`, 404 if the site does not exist.

**GET `/api/issues`**: the logged-in user's issues. Same filters as above plus `scope`:

- `scope=reported` (default): issues I wrote
- `scope=mysites`: issues on sites I own

**GET `/api/issues/:id`**: one issue (public).

**PUT `/api/issues/:id`**: partial update of `title`, `description`, `severity`, `status`. 403 unless author, owner of the site, or admin.

**DELETE `/api/issues/:id`**: 204. Same permission as update.
