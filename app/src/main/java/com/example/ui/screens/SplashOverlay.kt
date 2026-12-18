package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.SiteConfig
import com.example.ui.components.AnimeImage
import com.example.ui.theme.ObsidianBg

@Composable
fun SplashOverlay(
    visible: Boolean,
    config: SiteConfig,
) {
  AnimatedVisibility(
      visible = visible,
      exit = fadeOut(animationSpec = tween(durationMillis = 320)),
      modifier = Modifier.fillMaxSize(),
  ) {
    Box(
        modifier = Modifier.fillMaxSize().background(ObsidianBg),
        contentAlignment = Alignment.Center,
    ) {
      Image(
          painter = painterResource(R.drawable.img_empty_cinema_1797555400015),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize().alpha(0.32f),
      )
      Box(
          modifier =
              Modifier.fillMaxSize()
                  .background(
                      Brush.verticalGradient(
                          colors = listOf(ObsidianBg.copy(alpha = 0.85f), ObsidianBg.copy(alpha = 0.6f), ObsidianBg)
                      )
                  )
      )
      Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
          modifier = Modifier.padding(32.dp),
      ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = ObsidianBg,
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            modifier = Modifier.size(92.dp),
        ) {
          if (config.logo.isNotBlank()) {
            AnimeImage(
                model = config.logo,
                contentDescription = config.siteName,
                contentScale = ContentScale.Crop,
                placeholderRes = R.drawable.ic_anime_launcher_1797555399641,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)),
            )
          } else {
            Image(
                painter = painterResource(R.drawable.ic_anime_launcher_1797555399641),
                contentDescription = config.siteName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(24.dp)),
            )
          }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = config.siteName,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
        LinearProgressIndicator(
            modifier = Modifier.width(120.dp).height(3.dp).clip(RoundedCornerShape(2.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
      }
    }
  }
}
