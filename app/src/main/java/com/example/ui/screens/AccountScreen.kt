package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.UserProfile
import com.example.viewmodel.AuthFormState

@Composable
fun AccountScreen(
    user: UserProfile?,
    authState: AuthFormState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onClearAuthError: () -> Unit,
    onUpdateName: (String, (Boolean, String) -> Unit) -> Unit,
    onUpdatePassword: (String, String, (Boolean, String) -> Unit) -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenPremium: () -> Unit = {},
    premiumSummary: String? = null,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onToast: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
  Box(
      modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
      contentAlignment = Alignment.TopCenter,
  ) {
    Column(
        modifier =
            Modifier.fillMaxSize()
                .widthIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      if (user == null) {
        GuestAuthView(
            authState = authState,
            onLogin = onLogin,
            onRegister = onRegister,
            onClearError = onClearAuthError,
        )
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Column {
            AccountMenuRow(
                icon = Icons.Rounded.Settings,
                label = stringResource(R.string.action_settings),
                onClick = onOpenSettings,
                testTag = "account_settings_row",
            )
          }
        }
      } else {
        SignedInProfileView(
            user = user,
            premiumSummary = premiumSummary,
            onUpdateName = onUpdateName,
            onUpdatePassword = onUpdatePassword,
            onOpenAdminPanel = onOpenAdminPanel,
            onOpenSaved = onOpenSaved,
            onOpenPremium = onOpenPremium,
            onOpenSettings = onOpenSettings,
            onLogout = onLogout,
            onToast = onToast,
        )
      }
    }
  }
}

@Composable
private fun GuestAuthView(
    authState: AuthFormState,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, String) -> Unit,
    onClearError: () -> Unit,
) {
  var selectedTab by remember { mutableIntStateOf(0) } // 0 = login, 1 = signup
  var name by remember { mutableStateOf("") }
  var email by remember { mutableStateOf("") }
  var password by remember { mutableStateOf("") }
  var passwordVisible by remember { mutableStateOf(false) }

  Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
      Text(
          text = if (selectedTab == 0) "Welcome back" else "Create account",
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onBackground,
      )
      Text(
          text = stringResource(R.string.account_guest_subtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        listOf(stringResource(R.string.account_login), stringResource(R.string.account_signup)).forEachIndexed { i, title ->
          SegmentedButton(
              selected = selectedTab == i,
              onClick = {
                selectedTab = i
                onClearError()
              },
              shape = SegmentedButtonDefaults.itemShape(index = i, count = 2),
              label = { Text(title) },
          )
        }
      }

      if (selectedTab == 1) {
        OutlinedTextField(
            value = name,
            onValueChange = {
              name = it
              onClearError()
            },
            label = { Text(stringResource(R.string.account_name)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().testTag("auth_name_input"),
        )
      }

      OutlinedTextField(
          value = email,
          onValueChange = {
            email = it
            onClearError()
          },
          label = { Text(stringResource(R.string.account_email)) },
          singleLine = true,
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("auth_email_input"),
      )

      OutlinedTextField(
          value = password,
          onValueChange = {
            password = it
            onClearError()
          },
          label = { Text(stringResource(R.string.account_password)) },
          singleLine = true,
          visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
          trailingIcon = {
            IconButton(onClick = { passwordVisible = !passwordVisible }) {
              Icon(
                  imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                  contentDescription =
                      if (passwordVisible) stringResource(R.string.account_hide_password)
                      else stringResource(R.string.account_show_password),
              )
            }
          },
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().testTag("auth_password_input"),
      )

      if (!authState.error.isNullOrBlank()) {
        Text(
            text = authState.error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("auth_error_text"),
        )
      }

      Button(
          onClick = {
            if (selectedTab == 0) onLogin(email, password) else onRegister(name, email, password)
          },
          enabled = !authState.loading,
          shape = RoundedCornerShape(12.dp),
          modifier = Modifier.fillMaxWidth().height(50.dp).testTag("auth_submit_button"),
      ) {
        if (authState.loading) {
          CircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              strokeWidth = 2.dp,
              color = MaterialTheme.colorScheme.onPrimary,
          )
        } else {
          Text(
              text = if (selectedTab == 0) stringResource(R.string.account_login) else stringResource(R.string.account_signup),
              style = MaterialTheme.typography.titleMedium,
          )
        }
      }
    }
  }
}

@Composable
private fun SignedInProfileView(
    user: UserProfile,
    premiumSummary: String?,
    onUpdateName: (String, (Boolean, String) -> Unit) -> Unit,
    onUpdatePassword: (String, String, (Boolean, String) -> Unit) -> Unit,
    onOpenAdminPanel: () -> Unit,
    onOpenSaved: () -> Unit,
    onOpenPremium: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onToast: (String) -> Unit,
) {
  var showNameDialog by remember { mutableStateOf(false) }
  var showPasswordDialog by remember { mutableStateOf(false) }

  // Profile header card.
  Surface(
      shape = RoundedCornerShape(16.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
      modifier = Modifier.fillMaxWidth(),
  ) {
    Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
      Box(
          modifier =
              Modifier.size(58.dp)
                  .clip(CircleShape)
                  .background(MaterialTheme.colorScheme.primaryContainer),
          contentAlignment = Alignment.Center,
      ) {
        Text(
            text = user.initial,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.primary,
        )
      }
      Spacer(Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(user.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
        Text(user.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(6.dp))
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = if (user.isAdmin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
          Text(
              text = user.role.uppercase(),
              style = MaterialTheme.typography.labelSmall,
              color = if (user.isAdmin) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
    }
  }

  Surface(
      shape = RoundedCornerShape(14.dp),
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column {
      if (user.isAdmin) {
        AccountMenuRow(
            icon = Icons.Rounded.AdminPanelSettings,
            label = stringResource(R.string.account_admin_panel),
            tint = MaterialTheme.colorScheme.primary,
            onClick = onOpenAdminPanel,
            testTag = "account_admin_row",
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      }
      AccountMenuRow(
          icon = Icons.Rounded.WorkspacePremium,
          label = stringResource(R.string.premium_menu_label),
          subtitle = premiumSummary,
          tint = MaterialTheme.colorScheme.primary,
          onClick = onOpenPremium,
          testTag = "account_premium_row",
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      AccountMenuRow(
          icon = Icons.Rounded.Bookmark,
          label = stringResource(R.string.account_my_list),
          onClick = onOpenSaved,
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      AccountMenuRow(
          icon = Icons.Rounded.Edit,
          label = stringResource(R.string.account_change_name),
          onClick = { showNameDialog = true },
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      AccountMenuRow(
          icon = Icons.Rounded.Lock,
          label = stringResource(R.string.account_change_password),
          onClick = { showPasswordDialog = true },
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      AccountMenuRow(
          icon = Icons.Rounded.Settings,
          label = stringResource(R.string.action_settings),
          onClick = onOpenSettings,
          testTag = "account_settings_row",
      )
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      AccountMenuRow(
          icon = Icons.AutoMirrored.Rounded.Logout,
          label = stringResource(R.string.account_logout),
          tint = MaterialTheme.colorScheme.error,
          onClick = onLogout,
          testTag = "account_logout_row",
      )
    }
  }

  if (showNameDialog) {
    var input by remember { mutableStateOf(user.name) }
    var err by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) showNameDialog = false },
        title = { Text(stringResource(R.string.account_change_name)) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = {
                  input = it
                  err = null
                },
                label = { Text(stringResource(R.string.account_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }
        },
        confirmButton = {
          TextButton(
              enabled = !saving,
              onClick = {
                saving = true
                onUpdateName(input) { ok, msg ->
                  saving = false
                  if (ok) {
                    showNameDialog = false
                    onToast(msg)
                  } else err = msg
                }
              },
          ) {
            Text(stringResource(R.string.action_save))
          }
        },
        dismissButton = {
          TextButton(enabled = !saving, onClick = { showNameDialog = false }) {
            Text(stringResource(R.string.action_cancel))
          }
        },
    )
  }

  if (showPasswordDialog) {
    var oldPass by remember { mutableStateOf("") }
    var newPass by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!saving) showPasswordDialog = false },
        title = { Text(stringResource(R.string.account_change_password)) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(
                value = oldPass,
                onValueChange = {
                  oldPass = it
                  err = null
                },
                label = { Text(stringResource(R.string.account_old_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = newPass,
                onValueChange = {
                  newPass = it
                  err = null
                },
                label = { Text(stringResource(R.string.account_new_password)) },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
            )
            if (err != null) Text(err!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
          }
        },
        confirmButton = {
          TextButton(
              enabled = !saving,
              onClick = {
                saving = true
                onUpdatePassword(oldPass, newPass) { ok, msg ->
                  saving = false
                  if (ok) {
                    showPasswordDialog = false
                    onToast(msg)
                  } else err = msg
                }
              },
          ) {
            Text(stringResource(R.string.action_save))
          }
        },
        dismissButton = {
          TextButton(enabled = !saving, onClick = { showPasswordDialog = false }) {
            Text(stringResource(R.string.action_cancel))
          }
        },
    )
  }
}

@Composable
private fun AccountMenuRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    testTag: String? = null,
) {
  Row(
      modifier =
          Modifier.fillMaxWidth()
              .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
              .clickable(onClick = onClick)
              .padding(horizontal = 16.dp, vertical = 15.dp),
      verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
    Spacer(Modifier.width(14.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.titleMedium, color = tint)
      if (!subtitle.isNullOrBlank()) {
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(20.dp),
    )
  }
}
