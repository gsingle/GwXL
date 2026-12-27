package com.gwxl.app.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.location.Geocoder
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.gwxl.app.data.LocationStore
import com.gwxl.app.data.SavedPlace
import com.gwxl.app.data.SearchUiState
import com.gwxl.app.data.WeatherRepository
import com.gwxl.app.data.WeatherUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale

class WeatherViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = WeatherRepository()
    private val locationStore = LocationStore(application)
    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(application)

    private val _state = MutableStateFlow(WeatherUiState())
    val state: StateFlow<WeatherUiState> = _state.asStateFlow()

    // Fallback location (geographic center of the contiguous US) if location is unavailable
    private val fallbackLat = 39.8283
    private val fallbackLon = -98.5795

    private var refreshJob: Job? = null
    private var searchJob: Job? = null

    /** elapsedRealtime of the last refresh attempt (success or failure); 0 = none yet. */
    private var lastAttemptAt = 0L
    /** elapsedRealtime of the last successful weather fetch; 0 = none yet. */
    private var lastSuccessAt = 0L
    private var refreshGeneration = 0

    /** True while a pull-down refresh is running (drives the pull-to-refresh spinner). */
    private val _isPullRefreshing = MutableStateFlow(false)
    val isPullRefreshing: StateFlow<Boolean> = _isPullRefreshing.asStateFlow()
    private val _search = MutableStateFlow(SearchUiState(recents = locationStore.recents()))
    val search: StateFlow<SearchUiState> = _search.asStateFlow()

    /**
     * Called when the app comes to the foreground. Reloads the active location if the
     * last successful fetch is more than [STALE_AFTER_MS] old (or never succeeded and the
     * last attempt is older than that), unless a refresh is already running. The initial
     * load on cold start counts as an attempt, so this never double-fetches at launch.
     */
    fun refreshIfStale() {
        if (refreshJob?.isActive == true) return
        if (lastAttemptAt == 0L) {
            // Nothing loaded yet (e.g. the process was killed and the activity restored).
            refresh()
            return
        }
        val now = SystemClock.elapsedRealtime()
        val reference = if (lastSuccessAt != 0L) lastSuccessAt else lastAttemptAt
        if (now - reference > STALE_AFTER_MS) refresh()
    }

    /** Pull-down refresh: always fetches right away, regardless of data age. */
    fun pullRefresh() {
        _isPullRefreshing.value = true
        refresh()
    }

    fun refresh() {
        lastAttemptAt = SystemClock.elapsedRealtime()
        val generation = ++refreshGeneration
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
          try {
            _state.value = _state.value.copy(isLoading = true, error = null)
            try {
                val picked = locationStore.selected()
                val lat: Double
                val lon: Double
                val name: String
                if (picked != null) {
                    lat = picked.latitude
                    lon = picked.longitude
                    name = picked.name
                } else {
                    val location = getCurrentLocation()
                    lat = location?.first ?: fallbackLat
                    lon = location?.second ?: fallbackLon
                    name = if (location == null) {
                        "Central US (location off)"
                    } else {
                        reverseGeocode(lat, lon) ?: "Current Location"
                    }
                }

                repository.fetchWeather(lat, lon).fold(
                    onSuccess = { response ->
                        lastSuccessAt = SystemClock.elapsedRealtime()
                        _state.value = repository.mapToUi(response, name)
                            .copy(usingCurrentLocation = picked == null)
                    },
                    onFailure = { e ->
                        _state.value = _state.value.copy(
                            isLoading = false,
                            error = e.message ?: "Failed to load weather"
                        )
                    }
                )
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = _state.value.copy(
                    isLoading = false,
                    error = e.message ?: "Something went wrong"
                )
            }
          } finally {
              // Only the newest refresh clears the pull spinner, so a cancelled older
              // one can't hide the spinner of the refresh that replaced it.
              if (generation == refreshGeneration) _isPullRefreshing.value = false
          }
        }
    }

    companion object {
        /** Data older than this is refreshed automatically when the app returns to the foreground. */
        const val STALE_AFTER_MS = 10 * 60 * 1000L
    }

    // --- Location search ---

    fun onSearchQueryChange(query: String) {
        _search.value = _search.value.copy(query = query, error = null)
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _search.value = _search.value.copy(results = emptyList(), isSearching = false)
            return
        }
        searchJob = viewModelScope.launch {
            delay(300) // debounce typing
            _search.value = _search.value.copy(isSearching = true)
            repository.searchPlaces(query.trim()).fold(
                onSuccess = { results ->
                    _search.value = _search.value.copy(
                        results = results.map { it.toPlace() },
                        isSearching = false,
                        error = if (results.isEmpty()) "No places found" else null
                    )
                },
                onFailure = {
                    _search.value = _search.value.copy(
                        isSearching = false,
                        error = "Search failed. Check your connection."
                    )
                }
            )
        }
    }

    fun selectPlace(place: SavedPlace) {
        locationStore.select(place)
        resetSearch()
        refresh()
    }

    fun useCurrentLocation() {
        locationStore.useCurrentLocation()
        resetSearch()
        refresh()
    }

    fun removeRecent(place: SavedPlace) {
        locationStore.removeRecent(place)
        _search.value = _search.value.copy(recents = locationStore.recents())
    }

    fun resetSearch() {
        searchJob?.cancel()
        _search.value = SearchUiState(recents = locationStore.recents())
    }

    @SuppressLint("MissingPermission") // SecurityException is caught below
    private suspend fun getCurrentLocation(): Pair<Double, Double>? {
        return try {
            val fresh = withTimeoutOrNull(8_000) {
                val cancellationToken = CancellationTokenSource()
                fusedLocationClient.getCurrentLocation(
                    Priority.PRIORITY_BALANCED_POWER_ACCURACY,
                    cancellationToken.token
                ).await()
            }
            val location = fresh ?: fusedLocationClient.lastLocation.await()
            location?.let { Pair(it.latitude, it.longitude) }
        } catch (e: SecurityException) {
            null
        } catch (e: Exception) {
            null
        }
    }

    private suspend fun reverseGeocode(lat: Double, lon: Double): String? = withContext(Dispatchers.IO) {
        try {
            val geocoder = Geocoder(getApplication(), Locale.getDefault())
            @Suppress("DEPRECATION")
            val addresses = geocoder.getFromLocation(lat, lon, 1)
            addresses?.firstOrNull()?.let { addr ->
                addr.locality ?: addr.subAdminArea ?: addr.adminArea
            }
        } catch (e: Exception) {
            null
        }
    }
}
