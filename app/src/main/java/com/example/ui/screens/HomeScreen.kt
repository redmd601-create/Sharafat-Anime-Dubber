package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ContinueItem
import com.example.model.ExploreFilter
import com.example.model.HeroItem
import com.example.model.HomeData
import com.example.ui.components.AnimeImage
import com.example.ui.components.AnimePosterCard
import com.example.ui.components.ContinueWatchingCard
import com.example.ui.components.ImageSizePreset
import com.example.ui.components.IllustratedStateView
import com.example.ui.components.NetworkErrorView
import com.example.ui.components.NoticeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.SkeletonPulseBox
import com.example.ui.components.TrendingRankCard
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StarGold
import com.example.viewmodel.HomeUiState
import kotlinx.coroutines.delay

private val HeroCardShape = RoundedCornerShape(16.dp)
private val HeroBadgeShape = RoundedCornerShape(6.dp)
private val GenreChipShape = RoundedCornerShape(10.dp)
private val HeroScrim =
    Brush.verticalGradient(
        0.0f to Color(0x180B0B12),
        0.45f to Color(0x550B0B12),
        1.0f to ObsidianBg.copy(alpha = 0.96f),
    )

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: HomeUiState,
    notice: String,
    noticeDismissed: Boolean,
    continueWatching: List<ContinueItem>,
    onRefresh: () -> Unit,
    onDismissNotice: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onOpenEpisode: (Int) -> Unit,
    onOpenExternalLink: (String) -> Unit,
    onOpenExplore: (ExploreFilter) -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
  PullToRefreshBox(
      isRefreshing = uiState.refreshing,
      onRefresh = onRefresh,
      modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
  ) {
    when {
      uiState.loading && uiState.data == null -> HomeSkeleton()
      uiState.error != null && uiState.data == null -> {
        NetworkErrorView(
            message = uiState.error,
            onRetry = onRefresh,
            onOpenDownloads = onOpenDownloads,
        )
      }
      uiState.data != null -> {
        val data = uiState.data
        val isEmpty = data.hero.isEmpty() && data.trending.isEmpty() && data.sections.isEmpty() && continueWatching.isEmpty()
        if (isEmpty) {
          IllustratedStateView(
              title = stringResource(R.string.home_empty_title),
              subtitle = stringResource(R.string.home_empty_desc),
              icon = Icons.Rounded.Movie,
              primaryLabel = stringResource(R.string.action_retry),
              onPrimary = onRefresh,
          )
        } else {
          HomeContent(
              data = data,
              genres = uiState.genres,
              notice = notice,
              noticeDismissed = noticeDismissed,
              continueWatching = continueWatching,
              onDismissNotice = onDismissNotice,
              onOpenAnime = onOpenAnime,
              onOpenEpisode = onOpenEpisode,
              onOpenExternalLink = onOpenExternalLink,
              onOpenExplore = onOpenExplore,
          )
        }
      }
    }
  }
}

@Composable
private fun HomeContent(
    data: HomeData,
    genres: List<String>,
    notice: String,
    noticeDismissed: Boolean,
    continueWatching: List<ContinueItem>,
    onDismissNotice: () -> Unit,
    onOpenAnime: (Int) -> Unit,
    onOpenEpisode: (Int) -> Unit,
    onOpenExternalLink: (String) -> Unit,
    onOpenExplore: (ExploreFilter) -> Unit,
) {
  val comingSoonIds =
      remember(data) {
        buildSet {
          data.trending.forEach { if (it.eps == 0) add(it.id) }
          data.sections.forEach { sec -> sec.items.forEach { if (it.eps == 0) add(it.id) } }
        }
      }
  LazyColumn(
      modifier = Modifier.fillMaxSize().testTag("home_list"),
      contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
      verticalArrangement = Arrangement.spacedBy(22.dp),
  ) {
    if (data.hero.isNotEmpty()) {
      item(key = "hero_slider", contentType = "hero") {
        HeroSlider(
            items = data.hero,
            comingSoonIds = comingSoonIds,
            onHeroClick = { hero ->
              when {
                hero.animeId != null -> onOpenAnime(hero.animeId)
                !hero.link.isNullOrBlank() -> onOpenExternalLink(hero.link)
              }
            },
        )
      }
    }

    if (notice.isNotBlank() && !noticeDismissed) {
      item(key = "notice_banner", contentType = "notice") {
        NoticeBanner(text = notice, onDismiss = onDismissNotice)
      }
    }

    if (continueWatching.isNotEmpty()) {
      item(key = "continue_watching", contentType = "continue_row") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionHeader(title = stringResource(R.string.home_continue_watching))
          LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            items(continueWatching, key = { "cw_${it.episodeId}" }, contentType = { "cw" }) { item ->
              ContinueWatchingCard(item = item, onClick = { onOpenEpisode(item.episodeId) })
            }
          }
        }
      }
    }

    if (data.trending.isNotEmpty()) {
      item(key = "top_trending", contentType = "trending_row") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          SectionHeader(
              title = stringResource(R.string.home_top_trending),
              onSeeAll = { onOpenExplore(ExploreFilter(trending = true)) },
          )
          LazyRow(
              contentPadding = PaddingValues(horizontal = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            itemsIndexed(data.trending, key = { _, card -> "tr_${card.id}" }, contentType = { _, _ -> "tr" }) { index, card ->
              TrendingRankCard(
                  item = card,
                  rank = index + 1,
                  onClick = { onOpenAnime(card.id) },
              )
            }
          }
        }
      }
    }

    if (genres.isNotEmpty()) {
      item(key = "genre_chips", contentType = "genre_row") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          SectionHeader(title = stringResource(R.string.home_browse_genres))
          LazyRow(
              contentPadding = PaddingValues(horizontal = 16.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            items(genres, key = { "hg_$it" }, contentType = { "genre" }) { genre ->
              FilterChip(
                  selected = false,
                  onClick = { onOpenExplore(ExploreFilter(genre = genre)) },
                  label = { Text(genre, style = MaterialTheme.typography.labelLarge) },
                  shape = GenreChipShape,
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

    items(
        items = data.sections,
        key = { "sec_${it.key}_${it.cat ?: 0}_${it.title}" },
        contentType = { "poster_row" },
    ) { section ->
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val seeAllFilter =
            remember(section.key, section.cat) {
              when (section.key) {
                "cat" -> ExploreFilter(cat = section.cat)
                "top" -> ExploreFilter(sort = "top")
                else -> ExploreFilter(sort = "new")
              }
            }
        SectionHeader(
            title = section.title,
            onSeeAll = { onOpenExplore(seeAllFilter) },
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          items(section.items, key = { "s_${section.title}_${it.id}" }, contentType = { "poster" }) { card ->
            AnimePosterCard(
                item = card,
                onClick = { onOpenAnime(card.id) },
                modifier = Modifier.width(126.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun HeroSlider(
    items: List<HeroItem>,
    comingSoonIds: Set<Int>,
    onHeroClick: (HeroItem) -> Unit,
) {
  val pagerState = rememberPagerState(pageCount = { items.size })

  // Keep auto-scroll outside composition reads so swiping never recomposes the pager.
  LaunchedEffect(pagerState, items.size) {
    if (items.size <= 1) return@LaunchedEffect
    while (true) {
      delay(5_000L)
      if (!pagerState.isScrollInProgress && items.size > 1) {
        val next = (pagerState.currentPage + 1) % items.size
        runCatching { pagerState.animateScrollToPage(next) }
      }
    }
  }

  Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier.fillMaxWidth(),
  ) {
    HorizontalPager(
        state = pagerState,
        key = { idx -> items.getOrNull(idx)?.let { "${it.animeId ?: 0}_${it.title}_$idx" } ?: idx },
        beyondViewportPageCount = 1,
        contentPadding = PaddingValues(horizontal = 16.dp),
        pageSpacing = 12.dp,
        modifier = Modifier.fillMaxWidth().widthIn(max = 820.dp),
    ) { page ->
      val hero = items[page]
      Box(
          modifier =
              Modifier.fillMaxWidth()
                  .aspectRatio(16f / 9f)
                  .clip(HeroCardShape)
                  .background(MaterialTheme.colorScheme.surfaceContainer)
                  .border(1.dp, MaterialTheme.colorScheme.outlineVariant, HeroCardShape)
                  .clickable { onHeroClick(hero) }
                  .testTag("hero_slide_$page"),
      ) {
        AnimeImage(
            model = hero.image,
            contentDescription = hero.title,
            sizePreset = ImageSizePreset.BANNER,
            placeholderRes = R.drawable.img_empty_cinema_1797555400015,
            modifier = Modifier.fillMaxSize(),
        )
        Box(modifier = Modifier.fillMaxSize().background(HeroScrim))
        // Top badges.
        Row(
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
          if (hero.type.isNotBlank()) {
            Box(
                modifier =
                    Modifier.clip(HeroBadgeShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
              Text(
                  text = hero.type.uppercase(),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onPrimary,
              )
            }
          }
          if (hero.rating > 0.0) {
            Row(
                modifier =
                    Modifier.clip(HeroBadgeShape)
                        .background(Color(0xD00B0B12))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Rounded.Star, null, tint = StarGold, modifier = Modifier.size(12.dp))
              Spacer(Modifier.width(3.dp))
              Text(
                  text = "%.1f".format(hero.rating),
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
              )
            }
          }
        }

        // Bottom title & description & CTA.
        Row(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
            Text(
                text = hero.title,
                style = MaterialTheme.typography.titleLarge,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (hero.desc.isNotBlank()) {
              Spacer(Modifier.height(3.dp))
              Text(
                  text = hero.desc,
                  style = MaterialTheme.typography.bodySmall,
                  color = Color.White.copy(alpha = 0.78f),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
              )
            }
          }
          val isComingSoon = hero.animeId != null && hero.animeId in comingSoonIds
          Button(
              onClick = { onHeroClick(hero) },
              shape = GenreChipShape,
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
              modifier = Modifier.height(48.dp),
          ) {
            if (!isComingSoon) {
              Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
              Spacer(Modifier.width(2.dp))
            }
            Text(
                text =
                    if (isComingSoon) stringResource(R.string.status_coming_soon)
                    else stringResource(R.string.action_watch),
                style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }

    if (items.size > 1) {
      Spacer(Modifier.height(10.dp))
      HeroPagerIndicators(pagerState = pagerState, count = items.size)
    }
  }
}

@Composable
private fun HeroPagerIndicators(pagerState: PagerState, count: Int) {
  val currentPage = pagerState.currentPage
  Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    repeat(count) { idx ->
      val active = idx == currentPage
      Box(
          modifier =
              Modifier.height(6.dp)
                  .width(if (active) 20.dp else 6.dp)
                  .clip(CircleShape)
                  .background(
                      if (active) MaterialTheme.colorScheme.primary
                      else MaterialTheme.colorScheme.outline
                  )
      )
    }
  }
}

@Composable
private fun HomeSkeleton() {
  Column(
      modifier = Modifier.fillMaxSize().padding(top = 8.dp),
      verticalArrangement = Arrangement.spacedBy(20.dp),
  ) {
    SkeletonPulseBox(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(16f / 9f),
        cornerRadius = 16.dp,
    )
    repeat(2) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SkeletonPulseBox(
            modifier = Modifier.padding(horizontal = 16.dp).width(150.dp).height(20.dp),
            cornerRadius = 6.dp,
        )
        Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          repeat(3) {
            Column(modifier = Modifier.width(120.dp)) {
              SkeletonPulseBox(modifier = Modifier.fillMaxWidth().aspectRatio(2f / 3f), cornerRadius = 14.dp)
              Spacer(Modifier.height(6.dp))
              SkeletonPulseBox(modifier = Modifier.fillMaxWidth(0.8f).height(14.dp), cornerRadius = 4.dp)
            }
          }
        }
      }
    }
  }
}
