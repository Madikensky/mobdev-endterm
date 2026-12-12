# Site Tracker (Android)

Android app for tracking **construction sites** and the **safety issues** reported on them, with live weather and a work-safety verdict for every site. Kotlin + Jetpack Compose, own REST backend (Node/Express/Prisma/PostgreSQL) included in `backend/`.

The same backend serves the Site Tracker web client, so one account works on both.

## Features

- **Sites**: list with search, pull-to-refresh, detail, create / edit / delete (owner or admin only).
- **Issues**: report an issue on any site (title, description, severity), change its status (OPEN / IN_PROGRESS / RESOLVED), delete.
- **Conditions**: current weather and a 7-day forecast per site (Open-Meteo, no API key) with a "safe / caution / unsafe to work" verdict.
- **Dashboard**: your sites by status and open issues on them, your reports, reports waiting to be sent.
- **Profile**: data loaded from the server, edit name, change password, log out, delete account, notification status, manual sync.

### Guest vs authenticated

| | Guest | Authenticated |
|---|---|---|
| Browse sites and issues, search | yes | yes |
| Weather and forecast | yes | yes |
| Offline reading of cached data | yes | yes |
| Add / edit / delete own sites | no | yes |
| Report issues, change issue status | no | yes (permissions as on the server) |
| Dashboard, profile, sync, notifications | no (sign-in prompt) | yes |

Restricted screens are protected in the UI (guests are sent to log in) and on the server (401/403 are handled with readable messages). An expired token logs the user out and shows a message.

### Offline, network, notifications, background work

- **Room is the single source of truth**: UI observes `Flow`s from Room; the network only refreshes the cache (on screen start when data is older than a minute, pull-to-refresh, and background sync). Sites, issues, weather and the profile stay readable offline and survive restarts. Database version 3 with real migrations (`1→2`, `2→3`, schemas exported in `app/schemas`).
- **Offline feature**: issues created without a connection are saved in an outbox table, shown as "Waiting to send", and sent automatically when the network is back (or on "Sync now"). A server refusal marks the item as failed with Retry / Discard.
- **Network states**: every screen has loading / empty / error (with retry) / offline-banner states; errors are parsed from the API's error envelope; weather requests are cached for 30 minutes.
- **Notifications** (channels: issues, safety, sync): new issue on one of your sites, a site becoming unsafe for work, offline reports sent / failed. Tapping opens the site. `POST_NOTIFICATIONS` is requested with an explanation after sign-in and can be re-enabled in Profile.
- **WorkManager**: hourly periodic sync (needs network, battery not low, exponential backoff, retries transient failures up to 4 times) plus a one-shot sync when an offline report is queued. The first sync never notifies, so there is no flood.

## Architecture

MVVM + Repository, manual DI (`AppContainer`).

```
ui/ (Compose screens, ViewModels with StateFlow, UiState)  ->  data/ repositories  ->  Room (local)  +  Retrofit (remote)
```

- Separate layers of models: DTOs (`data/remote`), Room entities (`data/local`), domain models (`data/Models.kt`) with explicit mappers.
- `collectAsStateWithLifecycle` everywhere; `UiState` sealed interface.
- Retrofit + kotlinx.serialization + OkHttp, Coroutines/Flow, WorkManager, Navigation Compose, Material 3 (custom "construction site" theme, Barlow fonts under the SIL OFL).
- Weather and geocoding: [Open-Meteo](https://open-meteo.com/) (free, non-commercial use).
- Token is kept in app-private SharedPreferences, `allowBackup` is off; cleartext HTTP is allowed in debug builds only.

## Setup

### 1. Backend

Requires Docker.

```bash
cp .env.example .env      # then edit: set your own DB_PASSWORD and a long random JWT_SECRET
docker compose --env-file .env up --build
```

The API listens on `http://localhost:3000` (see `docs/API.md`). Migrations are applied on start. There is **no demo user**: create accounts through the app's *Create account* screen.

Without Docker: Node 20+, PostgreSQL 16, set `DATABASE_URL`, `JWT_SECRET`, `PORT` in `backend/.env`, then `cd backend && npm ci && npx prisma migrate deploy && npm start`.

`.env` is git-ignored; never commit real secrets.

### 2. Android app

Requires JDK 17 and Android Studio (or the Android SDK).

1. Open the project in Android Studio and let Gradle sync.
2. Default API address is `http://10.0.2.2:3000/` (emulator → your computer). For a physical phone add to `local.properties`:
   `api.baseUrl=http://<your-computer-LAN-IP>:3000/`
3. Run the `app` configuration, or `./gradlew :app:installDebug`.

### Tests

```bash
./gradlew :app:testDebugUnitTest          # JVM: repositories, API (MockWebServer), validation, roles, migrations schema
./gradlew :app:connectedDebugAndroidTest  # device/emulator: Room DAOs, migrations, repositories + outbox
```

## Screenshots

| Sites (guest) | Site detail (guest) | Dashboard (guest) | Profile (guest) |
|---|---|---|---|
| <img src="docs/screenshots/guest-sites.png" width="220"> | <img src="docs/screenshots/guest-site-detail.png" width="220"> | <img src="docs/screenshots/guest-dashboard.png" width="220"> | <img src="docs/screenshots/guest-profile.png" width="220"> |

| Create account | Log in | Profile | Dashboard |
|---|---|---|---|
| <img src="docs/screenshots/signup.png" width="220"> | <img src="docs/screenshots/login.png" width="220"> | <img src="docs/screenshots/profile.png" width="220"> | <img src="docs/screenshots/dashboard.png" width="220"> |

| Sites | Site detail | New site (validation) | Report issue (validation) |
|---|---|---|---|
| <img src="docs/screenshots/sites.png" width="220"> | <img src="docs/screenshots/site-detail.png" width="220"> | <img src="docs/screenshots/site-form.png" width="220"> | <img src="docs/screenshots/report-issue.png" width="220"> |

| Conditions | 7-day forecast | Offline: report waiting to send |  |
|---|---|---|---|
| <img src="docs/screenshots/conditions.png" width="220"> | <img src="docs/screenshots/forecast.png" width="220"> | <img src="docs/screenshots/offline-queued.png" width="220"> |  |
