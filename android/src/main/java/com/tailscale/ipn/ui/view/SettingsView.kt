// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tailscale.ipn.App
import com.tailscale.ipn.BuildConfig
import com.tailscale.ipn.R
import com.tailscale.ipn.mdm.AlwaysNeverUserDecides
import com.tailscale.ipn.mdm.MDMSettings
import com.tailscale.ipn.mdm.ShowHide
import com.tailscale.ipn.ui.Links
import com.tailscale.ipn.ui.components.Header
import com.tailscale.ipn.ui.components.ListItemSwitch
import com.tailscale.ipn.ui.components.ListItemText
import com.tailscale.ipn.ui.dataSource.SettingsDataSource
import com.tailscale.ipn.ui.model.IpnLocal
import com.tailscale.ipn.ui.theme.AppTheme
import com.tailscale.ipn.ui.theme.AppThemeMode
import com.tailscale.ipn.ui.theme.ThemeConfig
import com.tailscale.ipn.ui.theme.link
import com.tailscale.ipn.ui.theme.listItem
import com.tailscale.ipn.ui.util.AndroidTVUtil
import com.tailscale.ipn.ui.util.AndroidTVUtil.isAndroidTV
import com.tailscale.ipn.ui.util.AppVersion
import com.tailscale.ipn.ui.util.HiddenSettings
import com.tailscale.ipn.ui.util.Lists
import com.tailscale.ipn.ui.util.set
import com.tailscale.ipn.ui.viewModel.AppViewModel
import com.tailscale.ipn.ui.viewModel.MainViewModel
import com.tailscale.ipn.ui.viewModel.SettingsNav
import com.tailscale.ipn.ui.viewModel.SettingsViewModel
import com.tailscale.ipn.ui.viewModel.SettingsViewModelFactory
import kotlin.Boolean
import kotlinx.coroutines.flow.emptyFlow

@Composable
fun SettingsView(
    settingsNav: SettingsNav,
    dataSource: SettingsDataSource,
    mainViewModel: MainViewModel = viewModel(),
    appViewModel: AppViewModel = viewModel(),
) {
  val handler = LocalUriHandler.current

  val factory = remember(dataSource) { SettingsViewModelFactory(dataSource) }
  val settingsViewModel: SettingsViewModel = viewModel(factory = factory)

  val user by mainViewModel.loggedInUser.collectAsStateWithLifecycle()
  val managedByOrganization by mainViewModel.managedByOrganization.collectAsStateWithLifecycle()
  val isAdmin by settingsViewModel.isAdmin.collectAsStateWithLifecycle()
  val tailnetLockEnabled by settingsViewModel.tailNetLockEnabled.collectAsStateWithLifecycle()
  val corpDNSEnabled by settingsViewModel.corpDNSEnabled.collectAsStateWithLifecycle()
  val isClientRemoteLoggingEnabled by
      settingsViewModel.isClientRemoteLoggingEnabled.collectAsStateWithLifecycle()
  val isVPNPrepared by appViewModel.vpnPrepared.collectAsStateWithLifecycle()
  val showTailnetLock by MDMSettings.manageTailnetLock.flow.collectAsStateWithLifecycle()
  val useTailscaleSubnets by MDMSettings.useTailscaleSubnets.flow.collectAsStateWithLifecycle()

  var showDisableLoggingDialog by remember { mutableStateOf(false) }

  Scaffold(
      topBar = {
        Header(titleRes = R.string.settings_title, onBack = settingsNav.onNavigateBackHome, isTv = isAndroidTV())
      }) { innerPadding ->
        Column(modifier = Modifier.padding(innerPadding).verticalScroll(rememberScrollState())) {
          val revealingRows by HiddenSettings.revealing.collectAsState()
          if (revealingRows) {
            Text(
                stringResource(R.string.settings_show_hidden_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
          }
          if (isVPNPrepared) {
            UserView(
                profile = user,
                isTv = isAndroidTV(),
                actionState = UserActionState.NAV,
                onClick = settingsNav.onNavigateToUserSwitcher)
          }

          if (isAdmin && !isAndroidTV()) {
            Lists.ItemDivider()
            AdminTextView(
                onNavigateToAdminConsole = {
                  handler.openUri(com.tailscale.ipn.ui.util.ServerConfig.getAdminUrl())
                },
                onNavigateToSettings = settingsNav.onNavigateToCustomControl)
          }

          Setting.Text(R.string.in_app_admin,

            hideable = true, onClick = settingsNav.onNavigateToAdmin)

          Setting.Text(
              R.string.dns_settings,
                hideable = true,
              subtitle =
                  corpDNSEnabled?.let {
                    stringResource(
                        if (it) R.string.using_tailscale_dns else R.string.not_using_tailscale_dns)
                  },
              onClick = settingsNav.onNavigateToDNSSettings)

          Setting.Text(
              R.string.split_tunneling,
                hideable = true,
              subtitle = stringResource(R.string.filter_apps_allowed_to_access_tailscale),
              onClick = settingsNav.onNavigateToSplitTunneling)

          if (showTailnetLock.value == ShowHide.Show) {
            Setting.Text(
                R.string.tailnet_lock,
                  hideable = true,
                subtitle =
                    tailnetLockEnabled?.let {
                      stringResource(if (it) R.string.enabled else R.string.disabled)
                    },
                onClick = settingsNav.onNavigateToTailnetLock)
          }
          if (useTailscaleSubnets.value == AlwaysNeverUserDecides.UserDecides) {
            Setting.Text(R.string.subnet_routing,
            hideable = true, onClick = settingsNav.onNavigateToSubnetRouting)
          }

          Setting.Switch(
              R.string.client_remote_logging_enabled,
                hideable = true,
              subtitle =
                  stringResource(
                      if (MDMSettings.isMDMConfigured)
                          R.string.client_remote_logging_enabled_subtitle_mdm
                      else R.string.client_remote_logging_enabled_subtitle),
              isOn = isClientRemoteLoggingEnabled,
              enabled = !MDMSettings.isMDMConfigured,
              onToggle = {
                if (isClientRemoteLoggingEnabled) {
                  showDisableLoggingDialog = true
                } else {
                  settingsViewModel.toggleIsClientRemoteLoggingEnabled()
                }
              })

          if (!AndroidTVUtil.isAndroidTV()) {
            Setting.Text(R.string.permissions,
              hideable = true, onClick = settingsNav.onNavigateToPermissions)
            Setting.Text(R.string.theme_setting,
            hideable = true, onClick = settingsNav.onNavigateToThemeSettings)
          }

          managedByOrganization.value?.let {
            Lists.ItemDivider()
            Setting.Text(
                title = stringResource(R.string.managed_by_orgName, it),
                hideId = "managedby",
                onClick = settingsNav.onNavigateToManagedBy)
          }

          Setting.Text(
              R.string.bug_report,
              hideable = true,
              onClick = settingsNav.onNavigateToBugReport)

          Setting.Text(
              R.string.about_tailscale,
              subtitle = "${stringResource(id = R.string.version)} ${AppVersion.Short()}",
              hideable = false,
              onLongClick = { HiddenSettings.toggleReveal() },
              onClick = settingsNav.onNavigateToAbout)

          // TODO: put a heading for the debug section
          if (BuildConfig.DEBUG) {
            Lists.SectionDivider()
            Lists.MutedHeader(text = stringResource(R.string.internal_debug_options))
            Setting.Text(
                R.string.mdm_settings,
                hideable = true,
                divider = false,
                onClick = settingsNav.onNavigateToMDMSettings)
          }
        }
      }

  if (showDisableLoggingDialog) {
    AlertDialog(
        onDismissRequest = { showDisableLoggingDialog = false },
        title = { Text(stringResource(R.string.client_remote_logging_disable_confirm_title)) },
        text = { Text(stringResource(R.string.client_remote_logging_disable_confirm_message)) },
        confirmButton = {
          TextButton(
              onClick = {
                showDisableLoggingDialog = false
                settingsViewModel.toggleIsClientRemoteLoggingEnabled()
              }
          ) {
            Text(
                stringResource(R.string.client_remote_logging_disable_confirm_button),
                color = MaterialTheme.colorScheme.error,
            )
          }
        },
        dismissButton = {
          TextButton(onClick = { showDisableLoggingDialog = false }) {
            Text(stringResource(R.string.cancel))
          }
        },
    )
  }
}

object Setting {
  @Composable
  /**
   * A settings row. When [hideable], long-pressing hides it immediately; hidden rows come back by
   * long-pressing About. Rows with a dynamic title must pass an explicit [hideId].
   */
  @OptIn(ExperimentalFoundationApi::class)
  fun Text(
      titleRes: Int = 0,
      title: String? = null,
      subtitle: String? = null,
      destructive: Boolean = false,
      enabled: Boolean = true,
      hideable: Boolean = false,
      hideId: String? = null,
      divider: Boolean = true,
      onLongClick: (() -> Unit)? = null,
      onClick: (() -> Unit)? = null
  ) {
    val rowKey = hideId ?: if (titleRes != 0) "r$titleRes" else null
    val hiddenRows by HiddenSettings.hidden.collectAsState()
    val revealing by HiddenSettings.revealing.collectAsState()
    val hiddenNow = hideable && rowKey != null && rowKey in hiddenRows

    AnimatedRow(visible = !(hiddenNow && !revealing), divider = hideable && divider) {
      var modifier: Modifier = Modifier
      when {
        // While hidden rows are revealed, a tap brings the row back: no confirmation either way.
        hiddenNow && revealing && rowKey != null ->
            modifier = modifier.clickable { HiddenSettings.toggleHidden(rowKey) }
        enabled ->
            onClick?.let { click ->
              val longPress =
                  onLongClick
                      ?: if (hideable && rowKey != null) {
                        { HiddenSettings.toggleHidden(rowKey) }
                      } else {
                        null
                      }
              modifier =
                  if (longPress != null) {
                    modifier.combinedClickable(onClick = click, onLongClick = longPress)
                  } else {
                    modifier.clickable(onClick = click)
                  }
            }
      }
      Box(modifier.then(if (hiddenNow) Modifier.alpha(0.45f) else Modifier)) {
        ListItem(
            colors = MaterialTheme.colorScheme.listItem,
            headlineContent = {
              Text(
                  title ?: stringResource(titleRes),
                  style = MaterialTheme.typography.bodyMedium,
                  color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified)
            },
            supportingContent =
                subtitle?.let {
                  {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                  }
                })
      }
    }
  }

  /** Collapses and fades a row away (and back), divider included, so the list closes the gap. */
  @Composable
  private fun AnimatedRow(visible: Boolean, divider: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter =
            expandVertically(animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)) +
                fadeIn(animationSpec = tween(durationMillis = 180)),
        exit =
            shrinkVertically(animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)) +
                fadeOut(animationSpec = tween(durationMillis = 150))) {
          Column {
            if (divider) Lists.ItemDivider()
            content()
          }
        }
  }

  @Composable
  @OptIn(ExperimentalFoundationApi::class)
  fun Switch(
      titleRes: Int = 0,
      title: String? = null,
      subtitle: String? = null,
      isOn: Boolean,
      enabled: Boolean = true,
      hideable: Boolean = false,
      hideId: String? = null,
      onToggle: (Boolean) -> Unit = {}
  ) {
    val rowKey = hideId ?: if (titleRes != 0) "r$titleRes" else null
    val hiddenRows by HiddenSettings.hidden.collectAsState()
    val revealing by HiddenSettings.revealing.collectAsState()
    val hiddenNow = hideable && rowKey != null && rowKey in hiddenRows

    AnimatedRow(visible = !(hiddenNow && !revealing), divider = hideable) {
    Box(
        Modifier.then(
            if (hiddenNow) {
              // Revealed-but-hidden rows come back on a single tap.
              Modifier.alpha(0.45f).clickable(enabled = rowKey != null) {
                rowKey?.let { HiddenSettings.toggleHidden(it) }
              }
            } else if (hideable && rowKey != null) {
              Modifier.combinedClickable(
                  onClick = {}, onLongClick = { HiddenSettings.toggleHidden(rowKey) })
            } else {
              Modifier
            })) {
      ListItem(
        colors = MaterialTheme.colorScheme.listItem,
        headlineContent = {
          Text(
              title ?: stringResource(titleRes),
              style = MaterialTheme.typography.bodyMedium,
          )
        },
        supportingContent =
            subtitle?.let {
              {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            },
        trailingContent = {
          TintedSwitch(checked = isOn, onCheckedChange = onToggle, enabled = enabled)
        })
    }
    }
  }
}

@Composable
fun AdminTextView(onNavigateToAdminConsole: () -> Unit, onNavigateToSettings: () -> Unit) {
  val adminStr = buildAnnotatedString {
    append(stringResource(id = R.string.settings_admin_prefix))

    pushStringAnnotation(
        tag = "link", annotation = com.tailscale.ipn.ui.util.ServerConfig.getAdminUrl())
    withStyle(
        style =
            SpanStyle(
                color = MaterialTheme.colorScheme.link,
                textDecoration = TextDecoration.Underline,
            )
    ) {
      append(stringResource(id = R.string.settings_admin_link))
    }
  }

  val style =
      MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)

  Row(
      modifier = Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 16.dp),
      verticalAlignment = Alignment.CenterVertically) {
        ClickableText(text = adminStr, style = style, onClick = { onNavigateToAdminConsole() })
        Box(
            modifier = Modifier.padding(start = 4.dp).size(20.dp).clickable { onNavigateToSettings() },
            contentAlignment = Alignment.Center) {
              Icon(
                  imageVector = Icons.Default.Settings,
                  contentDescription = stringResource(R.string.settings_title),
                  modifier = Modifier.size(14.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            }
      }
}
