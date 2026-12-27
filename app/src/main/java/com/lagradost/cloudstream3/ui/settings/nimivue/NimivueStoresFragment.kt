package com.lagradost.cloudstream3.ui.settings.nimivue

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.dhiyugata.nimifusion.runtime.ExtensionMetadata
import com.dhiyugata.nimifusion.stores.SavedStore
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.utils.BaseComposeFragment

class NimivueStoresFragment : BaseComposeFragment() {
    private val model by viewModels<NimivueStoresViewModel>()
    @Composable override fun Content() {
        val state by model.state.collectAsState()
        var url by rememberSaveable { mutableStateOf("") }
        var pin by rememberSaveable { mutableStateOf("") }
        var search by rememberSaveable { mutableStateOf("") }
        var removing by remember { mutableStateOf<SavedStore?>(null) }
        val context = LocalContext.current
        val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { model.installerReturned() }
        LaunchedEffect(state.launchIntent) {
            state.launchIntent?.let {
                model.consumeLaunch()
                try { launcher.launch(it) } catch (_: Exception) { model.launchFailed() }
            }
        }
        BackHandler(state.catalog != null) { model.back() }
        Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding().padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { if (!model.back()) findNavController().popBackStack() }) { Text(stringResource(R.string.nimivue_back)) }
                if (state.busy) TextButton(onClick = model::cancel) { Text(stringResource(R.string.nimivue_cancel)) }
            }
            Text(state.catalog?.store?.name ?: stringResource(R.string.nimivue_stores_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.nimivue_development_notice), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
            state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
            state.message?.let { Text(stringResource(it), modifier = Modifier.padding(vertical = 8.dp)) }
            if (state.busy) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                if (state.bytes > 0) Text(stringResource(R.string.nimivue_progress, Formatter.formatShortFileSize(context, state.bytes),
                    state.total?.let { Formatter.formatShortFileSize(context, it) } ?: "?"))
            }
            val catalog = state.catalog
            if (catalog == null) {
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), enabled = !state.busy, label = { Text(stringResource(R.string.nimivue_index_url)) })
                        OutlinedTextField(pin, { pin = it }, Modifier.fillMaxWidth(), enabled = !state.busy, label = { Text(stringResource(R.string.nimivue_publisher_optional)) })
                        Text(stringResource(R.string.nimivue_publisher_hint), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { model.preview(url, pin) }, enabled = !state.busy && url.isNotBlank()) { Text(stringResource(R.string.nimivue_preview_store)) }
                    }
                    if (state.stores.isEmpty()) item { Text(stringResource(R.string.nimivue_no_stores)) }
                    items(state.stores, key = { it.enrollmentId }) { store ->
                        OutlinedCard {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(store.name, style = MaterialTheme.typography.titleLarge)
                                Text(store.indexUrl, style = MaterialTheme.typography.bodySmall)
                                SelectionContainer { Text(stringResource(R.string.nimivue_publisher_info, store.publisherSha256), style = MaterialTheme.typography.bodySmall) }
                                Button(onClick = { search = ""; model.open(store) }, enabled = !state.busy) { Text(stringResource(R.string.nimivue_open_store)) }
                                TextButton(onClick = { removing = store }, enabled = !state.busy) { Text(stringResource(R.string.nimivue_remove_store)) }
                            }
                        }
                    }
                }
            } else {
                OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.nimivue_search_extensions)) })
                TextButton(onClick = { model.open(catalog.store) }, enabled = !state.busy) { Text(stringResource(R.string.nimivue_refresh)) }
                val filtered = remember(catalog, search) { catalog.extensions.filter { it.name.contains(search, true) || it.packageName.contains(search, true) } }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    if (filtered.isEmpty()) item { Text(stringResource(R.string.nimivue_no_results)) }
                    items(filtered, key = { it.packageName }) { extension ->
                        OutlinedCard {
                            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                Text(extension.name, style = MaterialTheme.typography.titleMedium)
                                Text(extension.packageName, style = MaterialTheme.typography.bodySmall)
                                Text(stringResource(R.string.nimivue_extension_info, extension.versionName, extension.apiLevel, extension.languages.joinToString()))
                                val supported = extension.apiLevel in ExtensionMetadata.supportedApiLevels && !extension.isTorrent
                                if (!supported) Text(stringResource(R.string.nimivue_unsupported_extension))
                                Button(onClick = { model.stage(extension) }, enabled = !state.busy && supported) { Text(stringResource(R.string.nimivue_review_download)) }
                                TextButton(onClick = { model.reviewInstalled(extension) }, enabled = !state.busy) { Text(stringResource(R.string.nimivue_review_installed)) }
                            }
                        }
                    }
                }
            }
        }
        removing?.let { store ->
            AlertDialog(onDismissRequest = { removing = null }, title = { Text(stringResource(R.string.nimivue_remove_store)) },
                text = { Text(stringResource(R.string.nimivue_remove_store_message)) },
                confirmButton = { TextButton(onClick = { removing = null; model.remove(store) }) { Text(stringResource(R.string.nimivue_remove_store)) } },
                dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.nimivue_cancel)) } })
        }
        state.preview?.let { preview ->
            ReviewDialog(R.string.nimivue_preview_store, state.busy, model::cancel, model::dismissPreview, R.string.nimivue_add_store, model::add) {
                Text(preview.name); Text(preview.indexUrl)
                Text(stringResource(R.string.nimivue_publisher_info, preview.publisherSha256))
                Text(stringResource(R.string.nimivue_publisher_hint))
                state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        }
        state.prepared?.let { prepared ->
            ReviewDialog(R.string.nimivue_review_apk, state.busy, model::cancel, model::discard, R.string.nimivue_install, model::install) {
                val review = prepared.review
                Text(prepared.selection.extension.name)
                Text(stringResource(R.string.nimivue_package_info, review.artifact.packageName))
                Text(stringResource(R.string.nimivue_version_info, review.artifact.versionCode, review.apiLevel))
                Text(stringResource(R.string.nimivue_publisher_info, prepared.selection.store.publisherSha256))
                Text(stringResource(R.string.nimivue_signer_info, review.artifact.signerSha256))
                Text(stringResource(R.string.nimivue_digest_info, review.artifact.apkSha256))
                Text(stringResource(R.string.nimivue_permissions_info, review.permissions.joinToString("\n").ifEmpty { stringResource(R.string.nimivue_no_permissions) }))
                Text(stringResource(R.string.nimivue_install_notice))
                state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
                state.message?.let { Text(stringResource(it)) }
            }
        }
        state.installedReview?.let { review ->
            ReviewDialog(R.string.nimivue_review_trust, state.busy, model::cancel, model::dismissInstalled, R.string.nimivue_trust, model::approve) {
                val artifact = review.installed.candidate.artifact
                Text(review.installed.candidate.displayName)
                Text(stringResource(R.string.nimivue_package_info, artifact.packageName))
                Text(stringResource(R.string.nimivue_version_info, artifact.versionCode, review.installed.candidate.apiLevel))
                Text(stringResource(R.string.nimivue_publisher_info, review.selection.store.publisherSha256))
                Text(stringResource(R.string.nimivue_signer_info, artifact.signerSha256))
                Text(stringResource(R.string.nimivue_digest_info, artifact.apkSha256))
                Text(stringResource(R.string.nimivue_trust_notice))
                TextButton(onClick = model::revoke, enabled = !state.busy) { Text(stringResource(R.string.nimivue_revoke)) }
                state.error?.let { Text(stringResource(it), color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable private fun ReviewDialog(title: Int, busy: Boolean, cancelOperation: () -> Unit, dismiss: () -> Unit, confirmLabel: Int, confirm: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertDialog(onDismissRequest = { if (busy) cancelOperation() else dismiss() }, title = { Text(stringResource(title)) },
        text = { SelectionContainer { Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content) } },
        confirmButton = { TextButton(onClick = confirm, enabled = !busy) { Text(stringResource(confirmLabel)) } },
        dismissButton = { TextButton(onClick = { if (busy) cancelOperation() else dismiss() }) { Text(stringResource(R.string.nimivue_cancel)) } })
}
