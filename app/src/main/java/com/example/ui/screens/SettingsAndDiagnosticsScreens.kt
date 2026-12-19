package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationAdd
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.AppConfig
import com.example.R
import com.example.data.ReleaseAlertState
import com.example.data.formatBytes
import com.example.model.PingDiagnostics
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    wifiOnly: Boolean,
    totalStorageBytes: Long,
    continueCount: Int = 0,
    releaseAlertState: ReleaseAlertState = ReleaseAlertState.ENABLED,
    onBack: () -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onDeleteAllDownloads: () -> Unit,
    onClearCache: () -> Unit,
    onClearContinueWatching: () -> Unit = {},
    onOpenNotificationSettings: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onOpenBatterySettings: () -> Unit = {},
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var confirmDeleteAll by remember { mutableStateOf(false) }
  var confirmClearHistory by remember { mutableStateOf(false) }

  Column(
      modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
      }
      Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Surface(
          shape = RoundedCornerShape(14.dp),
          color = MaterialTheme.colorScheme.surfaceContainer,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      ) {
        Column {
          Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.Wifi, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_wifi_only), style = MaterialTheme.typography.titleMedium)
              Text(
                  stringResource(R.string.settings_wifi_only_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
                checked = wifiOnly,
                onCheckedChange = onToggleWifiOnly,
                modifier = Modifier.testTag("settings_wifi_switch"),
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.Storage, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(stringResource(R.string.settings_storage), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(
                formatBytes(totalStorageBytes),
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.primary,
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clickable { confirmDeleteAll = true }
                      .padding(horizontal = 16.dp, vertical = 15.dp)
                      .testTag("settings_delete_all_downloads"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.DeleteForever, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(R.string.settings_delete_all_downloads),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clickable(onClick = onClearCache)
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_clear_cache"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.CleaningServices, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_clear_cache), style = MaterialTheme.typography.titleMedium)
              Text(
                  stringResource(R.string.settings_clear_cache_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clickable(enabled = continueCount > 0) { confirmClearHistory = true }
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_clear_history"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
                Icons.Rounded.History,
                null,
                tint =
                    if (continueCount > 0) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                  text = stringResource(R.string.settings_clear_history),
                  style = MaterialTheme.typography.titleMedium,
                  color =
                      if (continueCount > 0) MaterialTheme.colorScheme.onSurface
                      else MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                  text =
                      if (continueCount > 0) stringResource(R.string.settings_clear_history_desc, continueCount)
                      else stringResource(R.string.settings_clear_history_empty),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clickable(onClick = onOpenNotificationSettings)
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_notifications"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            val alertTint =
                when (releaseAlertState) {
                  ReleaseAlertState.ENABLED -> MaterialTheme.colorScheme.primary
                  ReleaseAlertState.MUTED_BANNER -> MaterialTheme.colorScheme.tertiary
                  ReleaseAlertState.DISABLED -> MaterialTheme.colorScheme.error
                }
            val alertDescRes =
                when (releaseAlertState) {
                  ReleaseAlertState.ENABLED -> R.string.settings_notifications_on
                  ReleaseAlertState.MUTED_BANNER -> R.string.settings_notifications_muted
                  ReleaseAlertState.DISABLED -> R.string.settings_notifications_off
                }
            Icon(Icons.Rounded.NotificationsActive, null, tint = alertTint, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_notifications), style = MaterialTheme.typography.titleMedium)
              Text(
                  stringResource(alertDescRes),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clickable(onClick = onSendTestNotification)
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_test_notification"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.NotificationAdd, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_test_notif), style = MaterialTheme.typography.titleMedium)
              Text(
                  stringResource(R.string.settings_test_notif_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .clickable(onClick = onOpenBatterySettings)
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_battery_alerts"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.BatterySaver, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_battery_alerts), style = MaterialTheme.typography.titleMedium)
              Text(
                  stringResource(R.string.settings_battery_alerts_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

          Row(
              modifier =
                  Modifier.fillMaxWidth()
                      .combinedClickable(
                          onClick = {},
                          onLongClick = onOpenDiagnostics,
                      )
                      .padding(horizontal = 16.dp, vertical = 14.dp)
                      .testTag("settings_version_row"),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Rounded.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(stringResource(R.string.settings_version), style = MaterialTheme.typography.titleMedium)
              Text(
                  stringResource(R.string.settings_version_hint),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Text(
                text = "v${AppConfig.APP_VERSION}",
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }

  if (confirmDeleteAll) {
    AlertDialog(
        onDismissRequest = { confirmDeleteAll = false },
        title = { Text(stringResource(R.string.downloads_delete_all)) },
        text = { Text(stringResource(R.string.downloads_delete_all_confirm)) },
        confirmButton = {
          TextButton(
              onClick = {
                confirmDeleteAll = false
                onDeleteAllDownloads()
              }
          ) {
            Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error)
          }
        },
        dismissButton = {
          TextButton(onClick = { confirmDeleteAll = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
  }

  if (confirmClearHistory) {
    AlertDialog(
        onDismissRequest = { confirmClearHistory = false },
        title = { Text(stringResource(R.string.settings_clear_history)) },
        text = { Text(stringResource(R.string.settings_clear_history_confirm)) },
        confirmButton = {
          TextButton(
              onClick = {
                confirmClearHistory = false
                onClearContinueWatching()
              },
              modifier = Modifier.testTag("settings_confirm_clear_history"),
          ) {
            Text(stringResource(R.string.action_clear_all), color = MaterialTheme.colorScheme.error)
          }
        },
        dismissButton = {
          TextButton(onClick = { confirmClearHistory = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
  }
}

@Composable
fun DiagnosticsScreen(
    loading: Boolean,
    result: PingDiagnostics?,
    onBack: () -> Unit,
    onRunTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
  LaunchedEffect(Unit) { onRunTest() }

  Column(
      modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding().navigationBarsPadding()
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("diag_back_button")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
      }
      Text(stringResource(R.string.diagnostics_title), style = MaterialTheme.typography.titleLarge)
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      DiagRow(stringResource(R.string.diagnostics_base_url), AppConfig.normalizedBaseUrl())

      if (loading) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
          Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
            Spacer(Modifier.width(12.dp))
            Text("Testing GET /api.php?r=ping…")
          }
        }
      } else if (result != null) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border =
                BorderStroke(
                    1.dp,
                    if (result.success) StatusSuccess.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.error.copy(alpha = 0.6f),
                ),
            modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                  imageVector = if (result.success) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                  contentDescription = null,
                  tint = if (result.success) StatusSuccess else MaterialTheme.colorScheme.error,
                  modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                  text = if (result.success) "Ping OK" else "Ping Failed",
                  style = MaterialTheme.typography.titleMedium,
              )
            }
            if (result.result != null) {
              Text(
                  text = "ok=${result.result.ok} • api=${result.result.api}\nsite=${result.result.site}\ntime=${result.result.time}",
                  style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            if (!result.errorMessage.isNullOrBlank()) {
              Text(
                  text = result.errorMessage,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.error,
              )
            }
          }
        }

        val checkText =
            when {
              result.hostBlocked -> "Detected — blocked after retry"
              result.browserCheckDetected && result.browserCheckSolved -> "Detected & solved (__test cookie stored)"
              result.cachedCookiePresent -> "Not triggered (cached __test cookie present)"
              else -> "Not detected"
            }
        DiagRow(stringResource(R.string.diagnostics_check_status), checkText)
        DiagRow(stringResource(R.string.diagnostics_latency), "${result.latencyMs} ms")
        result.sampleImageStatus?.let { imgStatus ->
          val detail =
              if (!result.sampleImageUrl.isNullOrBlank()) "$imgStatus\n${result.sampleImageUrl}"
              else imgStatus
          DiagRow("Sample image", detail)
        }
      }

      Spacer(Modifier.height(6.dp))
      Button(
          onClick = onRunTest,
          enabled = !loading,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(48.dp).testTag("diag_run_button"),
      ) {
        Text(stringResource(R.string.diagnostics_run))
      }
    }
  }
}

@Composable
private fun DiagRow(label: String, value: String) {
  Surface(
      shape = RoundedCornerShape(12.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
      Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = MonoFontFamily))
    }
  }
}
