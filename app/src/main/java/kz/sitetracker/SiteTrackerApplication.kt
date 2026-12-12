package kz.sitetracker

import android.app.Application
import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kz.sitetracker.data.AuthRepository
import kz.sitetracker.data.ConditionsRepository
import kz.sitetracker.data.IssueRepository
import kz.sitetracker.data.OpenMeteoCoordinateResolver
import kz.sitetracker.data.Session
import kz.sitetracker.data.SiteRepository
import kz.sitetracker.data.local.AppDatabase
import kz.sitetracker.data.remote.NetworkModule
import kz.sitetracker.data.session.PrefsSessionStore
import kz.sitetracker.data.session.SessionStore
import kz.sitetracker.sync.AppNotifier
import kz.sitetracker.sync.SyncCoordinator
import kz.sitetracker.sync.SyncScheduler

/** Hand-written dependency container: one place that builds the layers (remote, local, repositories). */
class AppContainer(context: Context) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val database = AppDatabase.create(context)
    val sessionStore: SessionStore = PrefsSessionStore(context)

    private val api = NetworkModule.createSiteTrackerApi(
        baseUrl = BuildConfig.API_BASE_URL,
        token = sessionStore::token,
        onSessionRejected = { authRepository.onTokenRejected() }
    )
    private val resolver = OpenMeteoCoordinateResolver(NetworkModule.createGeocodingApi())

    val authRepository: AuthRepository = AuthRepository(api, database.profileDao(), database.pendingIssueDao(), sessionStore, appScope)
    val siteRepository = SiteRepository(api, database.siteDao(), resolver)
    val issueRepository = IssueRepository(api, database.issueDao(), database.pendingIssueDao(), database.siteDao())
    val conditionsRepository = ConditionsRepository(
        NetworkModule.createOpenMeteoApi(), resolver, database.siteDao(), database.weatherDao()
    )

    /** Runs one sync as soon as there is a connection (used right after a report is queued offline). */
    val syncSoon: () -> Unit = { SyncScheduler.syncSoon(context.applicationContext) }

    val notifier = AppNotifier(context.applicationContext)
    val syncCoordinator = SyncCoordinator(authRepository, siteRepository, issueRepository, conditionsRepository, sessionStore)
}

class SiteTrackerApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.notifier.createChannels()
        // Background sync exists only while someone is signed in.
        container.appScope.launch {
            container.authRepository.session
                .filterNotNull()
                .map { it is Session.Authenticated }
                .distinctUntilChanged()
                .collect { signedIn ->
                    if (signedIn) {
                        SyncScheduler.schedulePeriodic(this@SiteTrackerApplication)
                        SyncScheduler.syncSoon(this@SiteTrackerApplication)
                    } else {
                        SyncScheduler.cancelPeriodic(this@SiteTrackerApplication)
                    }
                }
        }
    }
}
