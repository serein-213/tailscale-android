// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.viewModel

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.tailscale.ipn.R
import com.tailscale.ipn.ui.dataSource.DNSSettingsDataSource
import com.tailscale.ipn.ui.model.Ipn
import com.tailscale.ipn.ui.model.Tailcfg
import com.tailscale.ipn.ui.theme.off
import com.tailscale.ipn.ui.theme.success
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import com.tailscale.ipn.ui.localapi.Client
import com.tailscale.ipn.ui.util.DNSConfigMonitor
import com.tailscale.ipn.util.TSLog
import kotlin.coroutines.resume
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

class DNSSettingsViewModelFactory(
    private val dataSource: DNSSettingsDataSource,
) : ViewModelProvider.Factory {
  @Suppress("UNCHECKED_CAST")
  override fun <T : ViewModel> create(modelClass: Class<T>): T {
    if (modelClass.isAssignableFrom(DNSSettingsViewModel::class.java)) {
      return DNSSettingsViewModel(dataSource) as T
    }
    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
  }
}

data class DNSSettingsUiState(
    val enablementState: DNSEnablementState = DNSEnablementState.NOT_RUNNING,
    val dnsConfig: Tailcfg.DNSConfig? = null,
    val useCorpDNS: Boolean = false,
    val mdmHiddenFromUser: Boolean = false,
)

class DNSSettingsViewModel(
    private val dataSource: DNSSettingsDataSource,
) : ViewModel() {
  private val dnsConfig = MutableStateFlow<Tailcfg.DNSConfig?>(null)
  private val configMonitor =
      DNSConfigMonitor(
          scope = viewModelScope,
          identity = dataSource.netmap.map { netmap -> netmap?.let { it.SelfNode.StableID to it.Domain } },
          fetch = {
            suspendCancellableCoroutine { continuation ->
              Client(CoroutineScope(continuation.context)).dnsConfig { result ->
                if (continuation.isActive) continuation.resume(result)
              }
            }
          },
          onConfig = { dnsConfig.value = it },
          onFailure = { TSLog.d("DNSSettingsViewModel", "Failed to fetch DNS config: $it") },
      )

  fun startRefreshing() = configMonitor.start()

  fun stopRefreshing() = configMonitor.stop()

  val uiState: StateFlow<DNSSettingsUiState> =
      combine(
              dataSource.prefs,
              dnsConfig,
              dataSource.dnsSettingsPolicy,
          ) { prefs, dnsConfig, policy ->
            val corpDNS = prefs?.CorpDNS == true

            DNSSettingsUiState(
                enablementState =
                    when (prefs?.CorpDNS) {
                      null -> DNSEnablementState.NOT_RUNNING
                      true -> DNSEnablementState.ENABLED
                      false -> DNSEnablementState.DISABLED
                    },
                dnsConfig = dnsConfig,
                useCorpDNS = corpDNS,
                mdmHiddenFromUser = policy.value.hiddenFromUser,
            )
          }
          .stateIn(
              viewModelScope,
              SharingStarted.WhileSubscribed(5_000),
              DNSSettingsUiState(),
          )

  fun setCorpDNS(
      enabled: Boolean,
      callback: (Result<Ipn.Prefs>) -> Unit,
  ) {
    if (dataSource.prefs.value == null) {
      callback(Result.failure(Exception("no prefs")))
      return
    }

    val prefsOut = Ipn.MaskedPrefs().apply { CorpDNS = enabled }
    dataSource.editPrefs(viewModelScope, prefsOut, callback)
  }
}

enum class DNSEnablementState(
    @param:StringRes val title: Int,
    @param:StringRes val caption: Int,
    val symbolDrawable: Int,
    val tint: @Composable () -> Color,
) {
  NOT_RUNNING(
      R.string.not_running,
      R.string.tailscale_is_not_running_this_device_is_using_the_system_dns_resolver,
      R.drawable.xmark_circle,
      { MaterialTheme.colorScheme.off },
  ),
  ENABLED(
      R.string.using_tailscale_dns,
      R.string.this_device_is_using_tailscale_to_resolve_dns_names,
      R.drawable.check_circle,
      { MaterialTheme.colorScheme.success },
  ),
  DISABLED(
      R.string.not_using_tailscale_dns,
      R.string.this_device_is_using_the_system_dns_resolver,
      R.drawable.xmark_circle,
      { MaterialTheme.colorScheme.error },
  ),
}
