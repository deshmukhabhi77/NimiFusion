package com.lagradost.cloudstream3.ui.nimivue

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.fragment.app.viewModels
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.fragment.findNavController
import com.dhiyugata.nimifusion.runtime.BrowseMode
import com.lagradost.cloudstream3.BuildConfig
import com.lagradost.cloudstream3.R
import com.lagradost.cloudstream3.utils.BaseComposeFragment

class NimivueBrowseFragment : BaseComposeFragment() {
    private val model: NimivueBrowseViewModel by viewModels()

    @Composable override fun Content() {
        val state by model.state.collectAsStateWithLifecycle()
        val sourceScroll = rememberLazyListState()
        val titleScroll = rememberSaveable(state.source?.key, state.mode, state.activeQuery, saver = LazyListState.Saver) { LazyListState() }
        val detailScroll = rememberSaveable(state.opening?.url, saver = LazyListState.Saver) { LazyListState() }
        val focus = LocalFocusManager.current
        BackHandler(state.source != null) { model.back() }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                if (state.source != null) TextButton(onClick = { model.back() }) { Text(stringResource(R.string.nimivue_back)) }
                Text(stringResource(R.string.nimivue_tab), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).padding(vertical = 12.dp))
                TextButton(onClick = { findNavController().navigate(R.id.action_navigation_global_to_navigation_settings_nimivue_stores) }) {
                    Text(stringResource(R.string.nimivue_stores_title))
                }
            }
            if (!BuildConfig.NIMIVUE_EXTENSIONS_ENABLED) {
                Text(stringResource(R.string.nimivue_browse_disabled))
                return@Column
            }
            if (state.source == null) {
                Row {
                    Text(stringResource(R.string.nimivue_sources), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { model.refreshSources() }, enabled = !state.busy) { Text(stringResource(R.string.nimivue_refresh)) }
                }
                if (state.unavailablePackages > 0) Text(stringResource(R.string.nimivue_sources_unavailable, state.unavailablePackages))
            } else Text("${state.source!!.name} · ${state.source!!.lang}", style = MaterialTheme.typography.titleMedium)

            if (state.source != null && state.opening == null) {
                OutlinedTextField(value = state.query, onValueChange = model::query, singleLine = true,
                    label = { Text(stringResource(R.string.nimivue_search_titles)) }, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { focus.clearFocus(); model.search() }))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { model.loadPage(BrowseMode.POPULAR) }) { Text(stringResource(R.string.nimivue_popular)) }
                    TextButton(onClick = { model.loadPage(BrowseMode.LATEST) }, enabled = state.source!!.supportsLatest) { Text(stringResource(R.string.nimivue_latest)) }
                    Button(onClick = { focus.clearFocus(); model.search() }) { Text(stringResource(R.string.title_search)) }
                }
            }
            if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (state.error) {
                Text(stringResource(R.string.nimivue_browse_error))
                TextButton(onClick = model::retry, enabled = !state.busy) { Text(stringResource(R.string.nimivue_retry)) }
            }
            val scroll = when { state.opening != null -> detailScroll; state.source != null -> titleScroll; else -> sourceScroll }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = scroll, verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 20.dp)) {
                when {
                    state.opening != null -> {
                        val entry = state.details?.anime ?: state.opening!!
                        item { Text(entry.title, style = MaterialTheme.typography.headlineSmall) }
                        entry.genre?.let { item { Text(it, style = MaterialTheme.typography.labelLarge) } }
                        entry.description?.let { item { Text(it) } }
                        val details = state.details
                        if (details != null) {
                            items(details.seasons, key = { "season:${it.url}" }) { season ->
                                OutlinedCard(onClick = { model.openTitle(season, season = true) }) {
                                    Text(season.title, Modifier.fillMaxWidth().padding(16.dp))
                                }
                            }
                            item { Text(stringResource(R.string.nimivue_episode_count, details.episodes.size), style = MaterialTheme.typography.titleMedium) }
                            if (details.episodes.isNotEmpty()) item { Text(stringResource(R.string.nimivue_playback_pending)) }
                            items(details.episodes, key = { "episode:${it.episode.url}" }) { entry ->
                                OutlinedCard { Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    Text(entry.episode.name, style = MaterialTheme.typography.titleMedium)
                                    entry.episode.scanlator?.let { Text(it) }
                                    entry.episode.summary?.let { Text(it) }
                                } }
                            }
                            if (details.episodes.isEmpty() && details.seasons.isEmpty()) item { Text(stringResource(R.string.nimivue_no_episodes)) }
                        }
                    }
                    state.source != null -> {
                        items(state.titles, key = { it.url }) { entry ->
                            OutlinedCard(onClick = { model.openTitle(entry) }) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                    entry.genre?.let { Text(it) }
                                }
                            }
                        }
                        if (state.hasNext) item { TextButton(onClick = { model.loadPage(more = true) }, enabled = !state.busy) { Text(stringResource(R.string.nimivue_load_more)) } }
                        if (!state.busy && !state.error && state.titles.isEmpty()) item { Text(stringResource(R.string.nimivue_no_titles)) }
                    }
                    else -> {
                        items(state.sources, key = { "${it.key.packageName}:${it.key.sourceId}" }) { source ->
                            OutlinedCard(onClick = { model.openSource(source) }) {
                                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                                    Text(source.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${source.lang} · API ${source.apiLevel}")
                                }
                            }
                        }
                        if (!state.busy && !state.error && state.sources.isEmpty()) item { Text(stringResource(R.string.nimivue_no_sources)) }
                    }
                }
            }
        }
    }
}
