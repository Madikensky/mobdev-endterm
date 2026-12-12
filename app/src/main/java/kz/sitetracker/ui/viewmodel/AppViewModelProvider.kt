package kz.sitetracker.ui.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kz.sitetracker.AppContainer
import kz.sitetracker.SiteTrackerApplication

object AppViewModelProvider {
    val Factory: ViewModelProvider.Factory = viewModelFactory {
        initializer { SitesViewModel(container().siteRepository) }
        initializer {
            SiteDetailViewModel(
                createSavedStateHandle(),
                container().siteRepository,
                container().issueRepository,
                container().conditionsRepository,
                container().authRepository,
                container().syncSoon
            )
        }
        initializer { SiteFormViewModel(createSavedStateHandle(), container().siteRepository) }
        initializer {
            IssueFormViewModel(
                createSavedStateHandle(),
                container().issueRepository,
                container().siteRepository,
                container().authRepository,
                container().syncSoon
            )
        }
        initializer { ConditionsViewModel(container().conditionsRepository, container().siteRepository) }
        initializer { SiteForecastViewModel(createSavedStateHandle(), container().conditionsRepository) }
        initializer { DashboardViewModel(container().authRepository, container().siteRepository, container().issueRepository) }
        initializer {
            ProfileViewModel(
                container().authRepository,
                container().issueRepository,
                container().syncCoordinator,
                container().syncSoon
            )
        }
        initializer { LoginViewModel(container().authRepository) }
        initializer { SignupViewModel(container().authRepository) }
    }
}

private fun CreationExtras.container(): AppContainer =
    (this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as SiteTrackerApplication).container
