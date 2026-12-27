package com.gwxl.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.gwxl.app.ui.WeatherScreen
import com.gwxl.app.ui.theme.GwXLTheme
import com.gwxl.app.viewmodel.WeatherViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: WeatherViewModel by viewModels()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        // Granted or denied, reload: the ViewModel uses the device location
        // when allowed and falls back to a default location otherwise.
        awaitingPermission = false
        viewModel.refresh()
    }

    /** True while the first-launch location permission dialog is up. */
    private var awaitingPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            if (hasLocationPermission()) {
                viewModel.refresh()
            } else {
                awaitingPermission = true
                locationPermissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        }

        awaitingPermission = savedInstanceState?.getBoolean(KEY_AWAITING_PERMISSION) ?: awaitingPermission

        setContent {
            GwXLTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val state by viewModel.state.collectAsState()
                    val search by viewModel.search.collectAsState()
                    val isPullRefreshing by viewModel.isPullRefreshing.collectAsState()
                    WeatherScreen(
                        state = state,
                        isPullRefreshing = isPullRefreshing,
                        onPullRefresh = { viewModel.pullRefresh() },
                        search = search,
                        onRefresh = { viewModel.refresh() },
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onPlaceSelected = viewModel::selectPlace,
                        onUseCurrentLocation = viewModel::useCurrentLocation,
                        onRemoveRecent = viewModel::removeRecent,
                        onSearchClosed = viewModel::resetSearch
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Coming back to the app (or reopening it hours later): reload if the data is stale.
        // Skipped while the first-launch permission dialog is pending, since its result
        // triggers the initial load.
        if (!awaitingPermission) viewModel.refreshIfStale()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_AWAITING_PERMISSION, awaitingPermission)
    }

    companion object {
        private const val KEY_AWAITING_PERMISSION = "awaiting_permission"
    }

    private fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }
}
