package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VpnKeyOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.network.AdBlockReason
import com.example.data.network.AdBlockStatus
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.StatusWarning

@Composable
fun OfflineBanner(
    showingCached: Boolean,
    modifier: Modifier = Modifier,
) {
  Row(
      modifier =
          modifier
              .fillMaxWidth()
              .background(MaterialTheme.colorScheme.surfaceContainerHigh)
              .padding(horizontal = 16.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.Center,
  ) {
    Icon(
        imageVector = Icons.Rounded.CloudOff,
        contentDescription = null,
        tint = StatusWarning,
        modifier = Modifier.size(15.dp),
    )
    Spacer(Modifier.width(8.dp))
    Text(
        text =
            if (showingCached) stringResource(R.string.banner_offline_cached)
            else stringResource(R.string.banner_offline_only),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
fun NoticeBanner(
    text: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
      modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
  ) {
    Row(
        modifier = Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Rounded.Campaign,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
      )
      Spacer(Modifier.width(10.dp))
      Text(
          text = text,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
          modifier = Modifier.weight(1f),
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
      )
      IconButton(onClick = onDismiss, modifier = Modifier.testTag("dismiss_notice_button")) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_close),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
fun NewEpisodesBanner(
    count: Int,
    onClick: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
  Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.secondaryContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.6f)),
      modifier =
          modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp)
              .clip(RoundedCornerShape(12.dp))
              .clickable(onClick = onClick)
              .testTag("new_episodes_banner"),
  ) {
    Row(
        modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
          imageVector = Icons.Rounded.NewReleases,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
          text =
              if (count == 1) stringResource(R.string.banner_new_episode_single)
              else stringResource(R.string.banner_new_episodes, count),
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSecondaryContainer,
          modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onDismiss) {
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = stringResource(R.string.action_close),
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(16.dp),
        )
      }
    }
  }
}

@Composable
fun IllustratedStateView(
    title: String,
    subtitle: String,
    icon: ImageVector? = null,
    primaryLabel: String? = null,
    onPrimary: (() -> Unit)? = null,
    secondaryLabel: String? = null,
    onSecondary: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
  Box(
      modifier = modifier.fillMaxSize().padding(24.dp),
      contentAlignment = Alignment.Center,
  ) {
    Column(
        modifier = Modifier.widthIn(max = 360.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Box(
          modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(18.dp)),
          contentAlignment = Alignment.Center,
      ) {
        AnimeImage(
            model = R.drawable.img_empty_cinema_1797555400015,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            sizePreset = ImageSizePreset.BANNER,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier =
                Modifier.fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(ObsidianBg.copy(alpha = 0.25f), ObsidianBg.copy(alpha = 0.88f))
                        )
                    )
        )
        if (icon != null) {
          Surface(
              shape = RoundedCornerShape(16.dp),
              color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.9f),
              border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
          ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(14.dp).size(30.dp),
            )
          }
        }
      }
      Spacer(Modifier.height(18.dp))
      Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
      )
      Spacer(Modifier.height(8.dp))
      Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
      )
      if (primaryLabel != null && onPrimary != null) {
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onPrimary,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("state_primary_button"),
        ) {
          Text(primaryLabel, style = MaterialTheme.typography.labelLarge)
        }
      }
      if (secondaryLabel != null && onSecondary != null) {
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onSecondary,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("state_secondary_button"),
        ) {
          Text(secondaryLabel, style = MaterialTheme.typography.labelLarge)
        }
      }
    }
  }
}

@Composable
fun HostBlockedScreen(
    onRetry: () -> Unit,
    onOpenDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
  IllustratedStateView(
      title = "Server access blocked",
      subtitle = stringResource(R.string.error_host_blocked),
      icon = Icons.Rounded.Security,
      primaryLabel = stringResource(R.string.action_retry),
      onPrimary = onRetry,
      secondaryLabel = stringResource(R.string.error_open_downloads),
      onSecondary = onOpenDownloads,
      modifier = modifier.background(MaterialTheme.colorScheme.background),
  )
}

@Composable
fun SetupRequiredScreen(modifier: Modifier = Modifier) {
  IllustratedStateView(
      title = "Setup required",
      subtitle = stringResource(R.string.error_setup_required),
      icon = Icons.Rounded.Settings,
      modifier = modifier.background(MaterialTheme.colorScheme.background),
  )
}

@Composable
fun NetworkErrorView(
    message: String?,
    onRetry: () -> Unit,
    onOpenDownloads: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
  IllustratedStateView(
      title = stringResource(R.string.error_network_title),
      subtitle = message?.takeIf { it.isNotBlank() } ?: stringResource(R.string.error_network_hint),
      icon = Icons.Rounded.Refresh,
      primaryLabel = stringResource(R.string.action_retry),
      onPrimary = onRetry,
      secondaryLabel = if (onOpenDownloads != null) stringResource(R.string.error_open_downloads) else null,
      onSecondary = onOpenDownloads,
      modifier = modifier,
  )
}

@Composable
fun AdBlockGateScreen(
    status: AdBlockStatus,
    onOpenSettings: () -> Unit,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
  val reason = status.reason ?: AdBlockReason.AD_BLOCKER
  val icon =
      when (reason) {
        AdBlockReason.PRIVATE_DNS -> Icons.Rounded.Dns
        AdBlockReason.VPN_AD_BLOCK -> Icons.Rounded.VpnKeyOff
        AdBlockReason.AD_BLOCKER -> Icons.Rounded.GppMaybe
      }
  val titleRes =
      when (reason) {
        AdBlockReason.PRIVATE_DNS -> R.string.adblock_dns_title
        AdBlockReason.VPN_AD_BLOCK -> R.string.adblock_vpn_title
        AdBlockReason.AD_BLOCKER -> R.string.adblock_generic_title
      }
  val descRes =
      when (reason) {
        AdBlockReason.PRIVATE_DNS -> R.string.adblock_dns_desc
        AdBlockReason.VPN_AD_BLOCK -> R.string.adblock_vpn_desc
        AdBlockReason.AD_BLOCKER -> R.string.adblock_generic_desc
      }
  val stepsRes =
      when (reason) {
        AdBlockReason.PRIVATE_DNS -> R.string.adblock_dns_steps
        AdBlockReason.VPN_AD_BLOCK -> R.string.adblock_vpn_steps
        AdBlockReason.AD_BLOCKER -> R.string.adblock_generic_steps
      }
  val settingsBtnRes =
      if (reason == AdBlockReason.VPN_AD_BLOCK) R.string.adblock_open_vpn_settings
      else R.string.adblock_open_settings

  Box(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .background(
                  Brush.verticalGradient(
                      colors = listOf(
                          StatusWarning.copy(alpha = 0.12f),
                          Color.Transparent,
                          MaterialTheme.colorScheme.primary.copy(alpha = 0.08f),
                      )
                  )
              )
              .statusBarsPadding()
              .navigationBarsPadding()
              .testTag("adblock_gate_screen"),
      contentAlignment = Alignment.Center,
  ) {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .widthIn(max = 420.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Surface(
          shape = RoundedCornerShape(22.dp),
          color = StatusWarning.copy(alpha = 0.14f),
          border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.5f)),
      ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = StatusWarning,
            modifier = Modifier.padding(18.dp).size(38.dp),
        )
      }

      Spacer(Modifier.height(20.dp))

      Text(
          text = stringResource(titleRes),
          style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onBackground,
          textAlign = TextAlign.Center,
      )

      Spacer(Modifier.height(10.dp))

      Text(
          text = stringResource(descRes),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
      )

      if (!status.detectedDnsHost.isNullOrBlank()) {
        Spacer(Modifier.height(14.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, StatusWarning.copy(alpha = 0.45f)),
        ) {
          Text(
              text = stringResource(R.string.adblock_detected_host, status.detectedDnsHost),
              style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
              color = StatusWarning,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
          )
        }
      }

      Spacer(Modifier.height(18.dp))

      Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
            text = stringResource(stepsRes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(14.dp),
        )
      }

      Spacer(Modifier.height(22.dp))

      Button(
          onClick = onOpenSettings,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("adblock_open_settings_button"),
      ) {
        Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(settingsBtnRes), style = MaterialTheme.typography.labelLarge)
      }

      Spacer(Modifier.height(10.dp))

      OutlinedButton(
          onClick = onCheckAgain,
          enabled = !status.checking,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("adblock_check_again_button"),
      ) {
        if (status.checking) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.adblock_checking), style = MaterialTheme.typography.labelLarge)
        } else {
          Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
          Spacer(Modifier.width(8.dp))
          Text(stringResource(R.string.adblock_check_again), style = MaterialTheme.typography.labelLarge)
        }
      }

      Spacer(Modifier.height(14.dp))

      Text(
          text = stringResource(R.string.adblock_vpn_ok_note),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
      )
    }
  }
}
