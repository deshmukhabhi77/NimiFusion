package com.lagradost.cloudstream3.ui.settings.nimivue

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.fragment.findNavController
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.utils.BaseComposeFragment

class ExtensionSystemsFragment : BaseComposeFragment() {
    @Composable override fun Content() {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextButton(onClick = { findNavController().popBackStack() }) { Text(stringResource(R.string.nimivue_back)) }
            Text(stringResource(R.string.nimivue_extensions_title), style = MaterialTheme.typography.headlineSmall)
            OutlinedCard(onClick = { findNavController().navigate(R.id.action_navigation_global_to_navigation_settings_extensions) }) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(stringResource(R.string.nimivue_nimiflow_repos), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.nimivue_nimiflow_repos_summary))
                }
            }
            OutlinedCard(onClick = { findNavController().navigate(R.id.action_navigation_global_to_navigation_settings_nimivue_stores) }) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text(stringResource(R.string.nimivue_stores_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.nimivue_stores_summary))
                }
            }
        }
    }
}
