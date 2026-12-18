package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ExploreFilter
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.IllustratedStateView
import com.example.ui.components.NetworkErrorView
import com.example.viewmodel.SearchUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    uiState: SearchUiState,
    recentSearches: List<String>,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onSubmit: (String?) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecents: () -> Unit,
    onLoadMore: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onOpenExploreGenre: (ExploreFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
  val focusRequester = remember { FocusRequester() }
  val keyboard = LocalSoftwareKeyboardController.current
  val gridState = rememberLazyGridState()

  LaunchedEffect(Unit) {
    runCatching { focusRequester.requestFocus() }
  }

  val shouldLoadMore by remember(gridState, uiState.items.size, uiState.more, uiState.loadingMore) {
    derivedStateOf {
      if (!uiState.more || uiState.loadingMore || uiState.loading) return@derivedStateOf false
      val last = gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
      last >= (uiState.items.size - 6).coerceAtLeast(0)
    }
  }
  LaunchedEffect(shouldLoadMore) {
    if (shouldLoadMore) onLoadMore()
  }

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .statusBarsPadding()
              .navigationBarsPadding()
              .imePadding()
  ) {
    // Search header bar.
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("search_back_button")) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            tint = MaterialTheme.colorScheme.onBackground,
        )
      }
      OutlinedTextField(
          value = uiState.query,
          onValueChange = onQueryChange,
          placeholder = { Text(stringResource(R.string.search_placeholder)) },
          singleLine = true,
          leadingIcon = {
            Icon(Icons.Rounded.Search, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
          },
          trailingIcon = {
            if (uiState.query.isNotEmpty()) {
              IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Rounded.Close, stringResource(R.string.action_clear), modifier = Modifier.size(18.dp))
              }
            }
          },
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
          keyboardActions =
              KeyboardActions(
                  onSearch = {
                    keyboard?.hide()
                    onSubmit(null)
                  }
              ),
          shape = RoundedCornerShape(14.dp),
          colors =
              OutlinedTextFieldDefaults.colors(
                  focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                  unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                  focusedBorderColor = MaterialTheme.colorScheme.primary,
                  unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
              ),
          modifier = Modifier.weight(1f).focusRequester(focusRequester).testTag("search_input"),
      )
    }

    if (uiState.query.isBlank() && !uiState.hasSearched) {
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
          verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        if (recentSearches.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                  text = stringResource(R.string.search_recent),
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onBackground,
              )
              TextButton(onClick = onClearRecents) {
                Text(stringResource(R.string.action_clear), color = MaterialTheme.colorScheme.primary)
              }
            }
            recentSearches.forEach { term ->
              Row(
                  modifier =
                      Modifier.fillMaxWidth()
                          .clickable {
                            keyboard?.hide()
                            onSubmit(term)
                          }
                          .padding(vertical = 4.dp),
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                    Icons.Rounded.History,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = term,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = { onRemoveRecent(term) }) {
                  Icon(
                      Icons.Rounded.Close,
                      contentDescription = stringResource(R.string.action_delete),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(18.dp),
                  )
                }
              }
            }
          }
        }

        if (uiState.genres.isNotEmpty()) {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = stringResource(R.string.home_browse_genres),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              uiState.genres.forEach { genre ->
                FilterChip(
                    selected = false,
                    onClick = { onOpenExploreGenre(ExploreFilter(genre = genre)) },
                    label = { Text(genre) },
                    shape = RoundedCornerShape(10.dp),
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                )
              }
            }
          }
        }
      }
    } else if (uiState.loading) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
      }
    } else if (uiState.error != null) {
      NetworkErrorView(message = uiState.error, onRetry = { onSubmit(null) })
    } else if (uiState.items.isEmpty()) {
      IllustratedStateView(
          title = stringResource(R.string.search_empty_title),
          subtitle = stringResource(R.string.search_empty_desc),
          icon = Icons.Rounded.SearchOff,
      )
    } else {
      BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val columns =
            when {
              maxWidth >= 900.dp -> 6
              maxWidth >= 680.dp -> 5
              maxWidth >= 500.dp -> 4
              else -> 3
            }
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().testTag("search_results_grid"),
        ) {
          items(uiState.items, key = { "sr_${it.id}" }, contentType = { "poster" }) { card ->
            AnimePosterCard(
                item = card,
                onClick = {
                  onSubmit(null)
                  onOpenAnime(card.id)
                },
            )
          }
          if (uiState.loadingMore) {
            item(span = { GridItemSpan(columns) }, contentType = "loader") {
              Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
              }
            }
          }
        }
      }
    }
  }
}
