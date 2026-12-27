package com.gwxl.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gwxl.app.data.DailyUi
import com.gwxl.app.data.SavedPlace
import com.gwxl.app.data.SearchUiState
import com.gwxl.app.data.WeatherUiState

@Composable
fun WeatherScreen(
    state: WeatherUiState,
    search: SearchUiState,
    onRefresh: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onPlaceSelected: (SavedPlace) -> Unit,
    onUseCurrentLocation: () -> Unit,
    onRemoveRecent: (SavedPlace) -> Unit,
    onSearchClosed: () -> Unit,
    isPullRefreshing: Boolean = false,
    onPullRefresh: () -> Unit = onRefresh
) {
    var searchOpen by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
    ) {
        if (searchOpen) {
            LocationSearch(
                search = search,
                usingCurrentLocation = state.usingCurrentLocation,
                onQueryChange = onSearchQueryChange,
                onPlaceSelected = { searchOpen = false; onPlaceSelected(it) },
                onUseCurrentLocation = { searchOpen = false; onUseCurrentLocation() },
                onRemoveRecent = onRemoveRecent,
                onClose = { searchOpen = false; onSearchClosed() }
            )
            return@Box
        }

        when {
            state.isLoading && state.current == null -> {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            state.error != null && state.current == null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = state.error,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(16.dp))
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Default.Refresh, contentDescription = "Retry", tint = MaterialTheme.colorScheme.primary)
                    }
                    Text(
                        text = "Change location",
                        modifier = Modifier
                            .clickable { searchOpen = true }
                            .padding(8.dp),
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            else -> WeatherContent(
                state = state,
                onRefresh = onRefresh,
                isPullRefreshing = isPullRefreshing,
                onPullRefresh = onPullRefresh,
                onLocationClick = { searchOpen = true },
                onUseCurrentLocation = onUseCurrentLocation
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WeatherContent(
    state: WeatherUiState,
    onRefresh: () -> Unit,
    onLocationClick: () -> Unit,
    onUseCurrentLocation: () -> Unit,
    isPullRefreshing: Boolean,
    onPullRefresh: () -> Unit
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    // Pull down anywhere on the page to reload. Nested scrolling means the vertical
    // list triggers it, while sideways swipes on the hourly strip do not.
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = isPullRefreshing,
        onRefresh = onPullRefresh,
        modifier = Modifier.fillMaxSize(),
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = isPullRefreshing,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                color = MaterialTheme.colorScheme.primary
            )
        }
    ) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        // Header: tap the location name to search / change location
        item {
          BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Keep the location name clear of the centered title.
            val locationMaxWidth = maxWidth / 2 - 34.dp
            Text(
                text = "gWxl",
                modifier = Modifier.align(Alignment.Center),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp,
                color = onBg.copy(alpha = 0.35f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 0.dp, bottom = 0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .widthIn(max = locationMaxWidth)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onLocationClick)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.usingCurrentLocation) {
                        Icon(
                            Icons.Default.Navigation,
                            contentDescription = "Current location",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(
                        text = state.locationName,
                        modifier = Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.titleMedium,
                        color = onBg.copy(alpha = 0.85f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        Icons.Default.KeyboardArrowDown,
                        contentDescription = "Change location",
                        tint = onBg.copy(alpha = 0.5f)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (!state.usingCurrentLocation) {
                    IconButton(onClick = onUseCurrentLocation) {
                        Icon(
                            Icons.Default.MyLocation,
                            contentDescription = "Back to current location",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                IconButton(onClick = onRefresh) {
                    if (state.isLoading) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = onBg.copy(alpha = 0.6f))
                    }
                }
            }
          }
        }

        // Current conditions
        item {
            state.current?.let { current ->
                val today = state.daily.firstOrNull()
                // Compact two-column block: icon + big temp on the left, details stacked on the right.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        WeatherIcon(weatherCode = current.weatherCode, modifier = Modifier.size(36.dp), contentDescription = current.summary)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "${current.temperature}°",
                            fontSize = 72.sp,
                            lineHeight = 74.sp,
                            fontWeight = FontWeight.Light,
                            color = tempTextColor(current.temperature.toFloat()),
                            letterSpacing = (-2).sp,
                            maxLines = 1
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = current.summary,
                            style = MaterialTheme.typography.titleMedium,
                            color = onBg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val detail = MaterialTheme.typography.bodySmall.copy(lineHeight = 17.sp)
                        Text(
                            text = buildAnnotatedString {
                                append("Feels like ")
                                withStyle(SpanStyle(color = tempTextColor(current.feelsLike.toFloat()))) {
                                    append("${current.feelsLike}°")
                                }
                            },
                            style = detail,
                            color = onBg.copy(alpha = 0.6f)
                        )
                        if (today != null) {
                            Text(
                                text = buildAnnotatedString {
                                    append("H ")
                                    withStyle(SpanStyle(color = tempTextColor(today.high.toFloat()))) { append("${today.high}°") }
                                    append(" · L ")
                                    withStyle(SpanStyle(color = tempTextColor(today.low.toFloat()))) { append("${today.low}°") }
                                },
                                style = detail,
                                color = onBg.copy(alpha = 0.6f)
                            )
                        }
                        Text(text = "Wind ${current.windSpeed} kt", style = detail, color = onBg.copy(alpha = 0.5f))
                        Text(text = "Humidity ${current.humidity}%", style = detail, color = onBg.copy(alpha = 0.5f))
                    }
                }
            }
        }

        // Next hour summary
        item {
            Text(
                text = state.nextHourSummary,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // Hourly strip + temperature graph (scroll together)
        item {
            SectionHeader("Next 24 hours")
            HourlyStripWithGraph(hours = state.hourly)
        }

        // Daily list with range bars on a shared scale
        item {
            Spacer(Modifier.height(16.dp))
            SectionHeader("Next ${state.daily.size} days")
        }
        if (state.daily.isNotEmpty()) {
            val scaleMin = state.daily.minOf { it.low }
            val scaleMax = state.daily.maxOf { it.high }
            itemsIndexed(state.daily) { index, day ->
                // Days 11-14 are shown slightly dimmer: lower forecast confidence.
                DailyRow(
                    day, scaleMin, scaleMax,
                    modifier = if (index >= 10) Modifier.alpha(0.65f) else Modifier
                )
            }
        }

        // Footer
        item {
            Spacer(Modifier.height(14.dp))
            Text(
                text = state.lastUpdated?.let { "Updated $it" } ?: "",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = onBg.copy(alpha = 0.4f)
            )
            Text(
                text = "Powered by Open-Meteo · gWxl",
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = onBg.copy(alpha = 0.3f)
            )
        }
    }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        modifier = Modifier.padding(start = 20.dp, bottom = 6.dp),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
    )
}

@Composable
private fun DailyRow(
    day: DailyUi,
    scaleMin: Int,
    scaleMax: Int,
    modifier: Modifier = Modifier
) {
    val onBg = MaterialTheme.colorScheme.onBackground
    val compact = MaterialTheme.typography.labelSmall.copy(lineHeight = 13.sp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Day name (left-aligned) and date (own fixed column, centered) so both line up
        Text(
            text = day.dayName,
            modifier = Modifier.width(54.dp),
            style = MaterialTheme.typography.bodyLarge,
            color = onBg,
            maxLines = 1
        )
        Text(
            text = day.dateLabel,
            modifier = Modifier.width(46.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelMedium,
            color = onBg.copy(alpha = 0.45f),
            maxLines = 1
        )
        Spacer(Modifier.width(4.dp))
        Box(
            modifier = Modifier.width(30.dp),
            contentAlignment = Alignment.Center
        ) {
            WeatherIcon(
                weatherCode = day.weatherCode,
                modifier = Modifier.size(22.dp),
                contentDescription = day.summary
            )
        }
        // Fixed-width column: rain chance (if any) over max wind, so the low temp and
        // bar line up the same on every row whether or not there's rain.
        Column(modifier = Modifier.width(36.dp)) {
            if (day.precipProbability >= 10) {
                Text(
                    text = "${day.precipProbability}%",
                    style = compact,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
            }
            Text(
                text = "${day.windMax} kt",
                style = compact,
                fontSize = 10.sp,
                color = onBg.copy(alpha = 0.4f),
                maxLines = 1
            )
        }
        Text(
            text = "${day.low}°",
            modifier = Modifier.width(34.dp),
            textAlign = TextAlign.End,
            style = MaterialTheme.typography.bodyLarge,
            color = tempTextColor(day.low.toFloat()),
            maxLines = 1
        )
        TempRangeBar(
            low = day.low,
            high = day.high,
            scaleMin = scaleMin,
            scaleMax = scaleMax,
            modifier = Modifier
                .weight(1f)
                .height(20.dp)
                .padding(horizontal = 8.dp)
        )
        Text(
            text = "${day.high}°",
            modifier = Modifier.width(34.dp),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = tempTextColor(day.high.toFloat()),
            maxLines = 1
        )
    }
}
