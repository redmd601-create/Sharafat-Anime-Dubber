package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.AnimeCard
import com.example.model.UserProfile
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.IllustratedStateView
import com.example.ui.components.NetworkErrorView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SavedScreen(
    user: UserProfile?,
    items: List<AnimeCard>,
    loading: Boolean,
    error: String?,
    onRefresh: () -> Unit,
    onSignInClick: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
  if (user == null) {
    IllustratedStateView(
        title = stringResource(R.string.saved_guest_title),
        subtitle = stringResource(R.string.saved_guest_desc),
        icon = Icons.Rounded.LockOpen,
        primaryLabel = stringResource(R.string.saved_sign_in),
        onPrimary = onSignInClick,
        modifier = modifier.background(MaterialTheme.colorScheme.background),
    )
    return
  }

  PullToRefreshBox(
      isRefreshing = loading && items.isNotEmpty(),
      onRefresh = onRefresh,
      modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
  ) {
    when {
      loading && items.isEmpty() -> {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator()
        }
      }
      error != null && items.isEmpty() -> {
        NetworkErrorView(message = error, onRetry = onRefresh)
      }
      items.isEmpty() -> {
        IllustratedStateView(
            title = stringResource(R.string.saved_empty_title),
            subtitle = stringResource(R.string.saved_empty_desc),
            icon = Icons.Rounded.BookmarkBorder,
        )
      }
      else -> {
        BoxWithConstraints(Modifier.fillMaxSize()) {
          val cols =
              when {
                maxWidth >= 900.dp -> 6
                maxWidth >= 680.dp -> 5
                maxWidth >= 500.dp -> 4
                else -> 3
              }
          LazyVerticalGrid(
              columns = GridCells.Fixed(cols),
              contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalArrangement = Arrangement.spacedBy(14.dp),
              modifier = Modifier.fillMaxSize().testTag("saved_grid"),
          ) {
            items(items, key = { "sv_${it.id}" }, contentType = { "poster" }) { card ->
              AnimePosterCard(item = card, onClick = { onOpenAnime(card.id) })
            }
          }
        }
      }
    }
  }
}
