package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.GuideLanguage
import com.example.data.PointTaskResult
import com.example.data.PremiumPlan
import com.example.data.PremiumPlans
import com.example.data.PremiumState
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.StatusWarning
import kotlinx.coroutines.delay

@Composable
fun PremiumScreen(
    state: PremiumState,
    onBack: () -> Unit,
    onStartPointTask: () -> Unit,
    onSelectLanguage: (GuideLanguage) -> Unit,
    onRedeemPlan: (PremiumPlan) -> Unit,
    onDismissTaskResult: () -> Unit,
    modifier: Modifier = Modifier,
) {
  var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var pendingPlan by remember { mutableStateOf<PremiumPlan?>(null) }

  LaunchedEffect(state.premiumUntilMs, state.pendingTaskStartMs) {
    while (state.premiumUntilMs > System.currentTimeMillis() || state.pendingTaskStartMs > 0L) {
      nowMs = System.currentTimeMillis()
      delay(if (state.pendingTaskStartMs > 0L) 1_000L else 15_000L)
    }
    nowMs = System.currentTimeMillis()
  }

  val isActive = state.isActive(nowMs)

  Column(
      modifier =
          modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .statusBarsPadding()
              .navigationBarsPadding(),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      IconButton(onClick = onBack, modifier = Modifier.testTag("premium_back_button")) {
        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.action_back))
      }
      Text(
          text = stringResource(R.string.premium_title),
          style = MaterialTheme.typography.titleLarge,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
      )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
      Column(
          modifier =
              Modifier.fillMaxSize()
                  .widthIn(max = 600.dp)
                  .verticalScroll(rememberScrollState())
                  .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 40.dp),
          verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        // Hero Status & Points Card
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border =
                BorderStroke(
                    1.dp,
                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
            modifier = Modifier.fillMaxWidth().testTag("premium_status_card"),
        ) {
          Box(
              modifier =
                  Modifier.fillMaxWidth()
                      .background(
                          Brush.linearGradient(
                              colors =
                                  if (isActive) {
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                        MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                  } else {
                                    listOf(
                                        MaterialTheme.colorScheme.surfaceContainerHigh,
                                        MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                  }
                          )
                      )
                      .padding(18.dp),
          ) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier =
                        Modifier.size(46.dp)
                            .clip(CircleShape)
                            .background(
                                if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                    contentAlignment = Alignment.Center,
                ) {
                  Icon(
                      imageVector = Icons.Rounded.WorkspacePremium,
                      contentDescription = null,
                      tint =
                          if (isActive) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(26.dp),
                  )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                      text =
                          if (isActive) stringResource(R.string.premium_status_active)
                          else stringResource(R.string.premium_status_free),
                      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                      color =
                          if (isActive) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onBackground,
                  )
                  Text(
                      text =
                          if (isActive) stringResource(R.string.premium_status_active_desc)
                          else stringResource(R.string.premium_status_free_desc),
                      style = MaterialTheme.typography.bodySmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }

              HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

              Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Column {
                  Text(
                      text = stringResource(R.string.premium_points_label),
                      style = MaterialTheme.typography.labelMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                  Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Stars,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = stringResource(R.string.premium_points_value, state.points),
                        style = MaterialTheme.typography.headlineSmall.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("premium_points_balance"),
                    )
                  }
                }
                if (isActive) {
                  Surface(
                      shape = RoundedCornerShape(10.dp),
                      color = StatusSuccess.copy(alpha = 0.16f),
                      border = BorderStroke(1.dp, StatusSuccess.copy(alpha = 0.5f)),
                  ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                      Icon(Icons.Rounded.Schedule, null, tint = StatusSuccess, modifier = Modifier.size(16.dp))
                      Text(
                          text = state.formatRemaining(nowMs),
                          style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                          color = StatusSuccess,
                      )
                    }
                  }
                }
              }
            }
          }
        }

        // Collect Points Card with prominent + button
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
              modifier = Modifier.fillMaxWidth().padding(16.dp),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(
                  text = stringResource(R.string.premium_collect_title),
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                  text = stringResource(R.string.premium_collect_desc),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(Modifier.width(12.dp))
            FilledIconButton(
                onClick = onStartPointTask,
                colors =
                    IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                modifier = Modifier.size(54.dp).testTag("premium_collect_add_button"),
            ) {
              Icon(
                  imageVector = Icons.Rounded.Add,
                  contentDescription = stringResource(R.string.premium_collect_button_desc),
                  modifier = Modifier.size(28.dp),
              )
            }
          }
        }

        // Active Task / Last Task Result Banner
        if (state.pendingTaskStartMs > 0L) {
          val elapsedSec = ((nowMs - state.pendingTaskStartMs) / 1000L).coerceAtLeast(0L)
          val remainingSec = (PremiumPlans.REQUIRED_TASK_SECONDS - elapsedSec).coerceAtLeast(0L)
          StatusBanner(
              tint = StatusWarning,
              icon = Icons.Rounded.Schedule,
              text =
                  if (remainingSec > 0L) "${stringResource(R.string.premium_task_running)} (${elapsedSec}s / 60s)"
                  else stringResource(R.string.premium_task_running),
              onDismiss = null,
          )
        } else {
          when (val result = state.lastTaskResult) {
            PointTaskResult.None -> Unit
            PointTaskResult.Completed ->
                StatusBanner(
                    tint = StatusSuccess,
                    icon = Icons.Rounded.CheckCircle,
                    text = stringResource(R.string.premium_task_success),
                    onDismiss = onDismissTaskResult,
                )
            is PointTaskResult.FailedTooEarly ->
                StatusBanner(
                    tint = MaterialTheme.colorScheme.error,
                    icon = Icons.Rounded.ErrorOutline,
                    text = stringResource(R.string.premium_task_failed, result.elapsedSeconds),
                    onDismiss = onDismissTaskResult,
                )
          }
        }

        // Guidelines Card with 3-language selector
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("premium_guidelines_card"),
        ) {
          Column(
              modifier = Modifier.padding(16.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Icon(Icons.Rounded.MenuBook, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
              Text(
                  text = stringResource(R.string.premium_guidelines_title),
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              )
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
              GuideLanguage.entries.forEachIndexed { index, lang ->
                SegmentedButton(
                    selected = state.guideLanguage == lang,
                    onClick = { onSelectLanguage(lang) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = GuideLanguage.entries.size),
                    label = {
                      Text(
                          text = lang.label,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                      )
                    },
                    modifier = Modifier.testTag("premium_lang_${lang.code}"),
                )
              }
            }

            val guideTextRes =
                when (state.guideLanguage) {
                  GuideLanguage.EN -> R.string.premium_guide_en
                  GuideLanguage.BN -> R.string.premium_guide_bn
                  GuideLanguage.HI -> R.string.premium_guide_hi
                }
            Text(
                text = stringResource(guideTextRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }

        // Redeem Plans Section
        Text(
            text = stringResource(R.string.premium_plans_title),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(top = 4.dp),
        )

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
          Column {
            PremiumPlans.ALL.forEachIndexed { index, plan ->
              if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
              val canAfford = state.points >= plan.costPoints
              Row(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                  verticalAlignment = Alignment.CenterVertically,
              ) {
                Box(
                    modifier =
                        Modifier.size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)),
                    contentAlignment = Alignment.Center,
                ) {
                  Text(
                      text = plan.shortDuration,
                      style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily, fontWeight = FontWeight.Bold),
                      color = MaterialTheme.colorScheme.primary,
                  )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                      text = stringResource(plan.labelRes),
                      style = MaterialTheme.typography.titleMedium,
                      color = MaterialTheme.colorScheme.onBackground,
                  )
                  Text(
                      text = stringResource(R.string.premium_points_value, plan.costPoints),
                      style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily),
                      color =
                          if (canAfford) MaterialTheme.colorScheme.primary
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Button(
                    onClick = { pendingPlan = plan },
                    enabled = canAfford,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                    modifier = Modifier.height(48.dp).testTag("premium_redeem_${plan.id}"),
                ) {
                  Text(stringResource(R.string.premium_redeem))
                }
              }
            }
          }
        }

        Text(
            text = stringResource(R.string.premium_local_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
      }
    }
  }

  pendingPlan?.let { plan ->
    val planLabel = stringResource(plan.labelRes)
    AlertDialog(
        onDismissRequest = { pendingPlan = null },
        title = { Text(stringResource(R.string.premium_redeem_confirm_title, planLabel)) },
        text = { Text(stringResource(R.string.premium_redeem_confirm_body, plan.costPoints, planLabel)) },
        confirmButton = {
          TextButton(
              onClick = {
                pendingPlan = null
                onRedeemPlan(plan)
              },
              modifier = Modifier.testTag("premium_confirm_redeem"),
          ) {
            Text(stringResource(R.string.premium_redeem))
          }
        },
        dismissButton = {
          TextButton(onClick = { pendingPlan = null }) {
            Text(stringResource(R.string.action_cancel))
          }
        },
    )
  }
}

@Composable
private fun StatusBanner(
    tint: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    onDismiss: (() -> Unit)?,
) {
  Surface(
      shape = RoundedCornerShape(14.dp),
      color = tint.copy(alpha = 0.14f),
      border = BorderStroke(1.dp, tint.copy(alpha = 0.5f)),
      modifier = Modifier.fillMaxWidth().testTag("premium_task_banner"),
  ) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
      Spacer(Modifier.width(10.dp))
      Text(
          text = text,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.weight(1f),
      )
      if (onDismiss != null) {
        TextButton(onClick = onDismiss) {
          Text(stringResource(R.string.action_close))
        }
      }
    }
  }
}
