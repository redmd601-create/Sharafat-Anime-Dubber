package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ExploreFilter
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.IllustratedStateView
import com.example.ui.components.NetworkErrorView
import com.example.ui.components.SkeletonPulseBox
import com.example.viewmodel.ExploreUiState

private val ANIME_TYPES = listOf(null to "All types", "TV" to "TV", "Movie" to "Movie", "OVA" to "OVA", "ONA" to "ONA", "Special" to "Special")
private val ANIME_TYPE_LABELS = ANIME_TYPES.map { it.second }
private val SORT_OPTIONS = listOf("new" to "Newest", "top" to "Top rated", "views" to "Most viewed", "az" to "A–Z")
private val SORT_OPTION_LABELS = SORT_OPTIONS.map { it.second }

@Composable
fun ExploreScreen(
    uiState: ExploreUiState,
    onFilterChange: (ExploreFilter) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val gridState = rememberLazyGridState()
  val filter = uiState.filter

  val shouldLoadMore by remember(gridState, uiState.items.size, uiState.more, uiState.loadingMore) {
    derivedStateOf {
      if (!uiState.more || uiState.loadingMore || uiState.loading) return@derivedStateOf false
      val lastVisible = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      lastVisible >= (uiState.items.size - 6).coerceAtLeast(0)
    }
  }

  LaunchedEffect(shouldLoadMore) {
    if (shouldLoadMore) onLoadMore()
  }

  LaunchedEffect(filter) {
    gridState.scrollToItem(0)
  }

  Column(modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    // Row 1: All, Top Trending (only if > 0), Categories.
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      item(key = "cat_all", contentType = "chip") {
        val selected = !filter.trending && filter.cat == null
        NeonChip(
            label = stringResource(R.string.explore_all),
            selected = selected,
            onClick = { onFilterChange(filter.copy(cat = null, trending = false)) },
        )
      }
      if (uiState.categories.trending > 0) {
        item(key = "cat_trending", contentType = "chip") {
          NeonChip(
              label = stringResource(R.string.home_top_trending),
              selected = filter.trending,
              onClick = { onFilterChange(filter.copy(cat = null, trending = !filter.trending)) },
          )
        }
      }
      items(uiState.categories.categories, key = { "cat_${it.id}" }, contentType = { "chip" }) { cat ->
        val label = if (cat.count > 0) "${cat.name} (${cat.count})" else cat.name
        NeonChip(
            label = label,
            selected = filter.cat == cat.id,
            onClick = {
              onFilterChange(
                  filter.copy(
                      cat = if (filter.cat == cat.id) null else cat.id,
                      trending = false,
                  )
              )
            },
        )
      }
    }

    // Row 2: Genres.
    if (uiState.genres.isNotEmpty()) {
      LazyRow(
          contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(uiState.genres, key = { "eg_$it" }, contentType = { "chip" }) { genre ->
          NeonChip(
              label = genre,
              selected = filter.genre == genre,
              onClick = {
                onFilterChange(filter.copy(genre = if (filter.genre == genre) null else genre))
              },
          )
        }
      }
    }

    // Dropdowns row: Type & Sort + total count.
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      DropdownSelector(
          label = ANIME_TYPES.firstOrNull { it.first == filter.type }?.second ?: "All types",
          options = ANIME_TYPE_LABELS,
          onSelect = { idx -> onFilterChange(filter.copy(type = ANIME_TYPES[idx].first)) },
          modifier = Modifier.weight(1f).testTag("explore_type_dropdown"),
      )
      DropdownSelector(
          label = SORT_OPTIONS.firstOrNull { it.first == filter.sort }?.second ?: "Newest",
          options = SORT_OPTION_LABELS,
          onSelect = { idx -> onFilterChange(filter.copy(sort = SORT_OPTIONS[idx].first)) },
          modifier = Modifier.weight(1f).testTag("explore_sort_dropdown"),
      )
      if (!uiState.loading && uiState.total > 0) {
        Text(
            text = "${uiState.total}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Grid body.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val columns =
          when {
            maxWidth >= 900.dp -> 6
            maxWidth >= 680.dp -> 5
            maxWidth >= 500.dp -> 4
            else -> 3
          }

      when {
        uiState.loading && uiState.items.isEmpty() -> {
          LazyVerticalGrid(
              columns = GridCells.Fixed(columns),
              contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize(),
          ) {
            items(columns * 4, contentType = { "skel" }) {
              Column {
                SkeletonPulseBox(modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f), cornerRadius = 12.dp)
                Spacer(Modifier.height(6.dp))
                SkeletonPulseBox(modifier = Modifier.fillMaxWidth(0.78f).height(12.dp), cornerRadius = 4.dp)
              }
            }
          }
        }
        uiState.error != null && uiState.items.isEmpty() -> {
          NetworkErrorView(
              message = uiState.error,
              onRetry = onRefresh,
              onOpenDownloads = onOpenDownloads,
          )
        }
        uiState.items.isEmpty() -> {
          IllustratedStateView(
              title = stringResource(R.string.explore_empty_title),
              subtitle = stringResource(R.string.explore_empty_desc),
              icon = Icons.Rounded.SearchOff,
              primaryLabel = "Reset filters",
              onPrimary = { onFilterChange(ExploreFilter()) },
          )
        }
        else -> {
          LazyVerticalGrid(
              state = gridState,
              columns = GridCells.Fixed(columns),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 28.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize().testTag("explore_grid"),
          ) {
            items(uiState.items, key = { "ex_${it.id}" }, contentType = { "poster" }) { card ->
              AnimePosterCard(item = card, onClick = { onOpenAnime(card.id) })
            }
            if (uiState.loadingMore) {
              item(span = { GridItemSpan(columns) }, contentType = "loader") {
                Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                  CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun NeonChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
  FilterChip(
      selected = selected,
      onClick = onClick,
      label = { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1) },
      shape = RoundedCornerShape(10.dp),
      colors =
          FilterChipDefaults.filterChipColors(
              containerColor = MaterialTheme.colorScheme.surfaceContainer,
              labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
              selectedContainerColor = MaterialTheme.colorScheme.primary,
              selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
          ),
      border =
          if (selected) null
          else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  )
}

@Composable
private fun DropdownSelector(
    label: String,
    options: List<String>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
  var expanded by remember { mutableStateOf(false) }
  Box(modifier = modifier) {
    OutlinedButton(
        onClick = { expanded = true },
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().height(48.dp),
    ) {
      Icon(Icons.Rounded.FilterList, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
      Spacer(Modifier.width(6.dp))
      Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1)
      Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = { expanded = false },
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
      options.forEachIndexed { idx, opt ->
        DropdownMenuItem(
            text = { Text(opt) },
            onClick = {
              expanded = false
              onSelect(idx)
            },
        )
      }
    }
  }
}
