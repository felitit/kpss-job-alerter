package com.kpss.balikesir.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kpss.balikesir.R
import com.kpss.balikesir.data.Prefs
import com.kpss.balikesir.scan.Il
import com.kpss.balikesir.scan.IlListesi
import com.kpss.balikesir.scan.normalize
import com.kpss.balikesir.ui.common.BackButton
import com.kpss.balikesir.ui.common.PillTextField
import com.kpss.balikesir.ui.common.ScrollEdgeFade
import com.kpss.balikesir.ui.common.SelectionCircle
import com.kpss.balikesir.ui.common.rememberTick
import com.kpss.balikesir.ui.theme.LocalReducedMotion

@Composable
fun IllerScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val tercihler by Prefs.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ilListesi = remember { IlListesi.fromAssets(context) }
    val tick = rememberTick()
    val reduced = LocalReducedMotion.current

    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()

    val filtered = remember(query, ilListesi) {
        val q = normalize(query).trim()
        if (q.isEmpty()) ilListesi.iller else ilListesi.iller.filter { normalize(it.ad).contains(q) }
    }
    val selected = remember(tercihler.ilSlugs, ilListesi) {
        ilListesi.iller.filter { it.slug in tercihler.ilSlugs }
    }
    val toplam = tercihler.ilSlugs.size + if (tercihler.genel) 1 else 0
    val limitReached = toplam >= Prefs.MAX_SECIM

    fun toggle(il: Il) {
        val next = il.slug !in tercihler.ilSlugs
        if (Prefs.setIl(il.slug, next)) tick()
    }

    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.canScrollBackward } }
    val showSelected = !searching && selected.isNotEmpty()

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        BackButton(onBack = onBack)

        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 32.dp)
            ) {
                item(key = "head") {
                    Column {
                        Text(
                            text = stringResource(R.string.settings_il_title),
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (limitReached) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.settings_il_limit, Prefs.MAX_SECIM),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        Spacer(Modifier.height(16.dp))
                        PillTextField(
                            value = query,
                            onValueChange = { query = it },
                            hint = stringResource(R.string.settings_il_search),
                            imeAction = ImeAction.Search
                        )
                    }
                }

                if (showSelected) {
                    item(key = "sel_header") {
                        GroupLabel(stringResource(R.string.settings_il_selected_section), topSpace = 28.dp)
                    }
                    itemsIndexed(selected, key = { _, il -> "sel_${il.slug}" }) { index, il ->
                        IlRow(
                            il = il,
                            checked = true,
                            first = index == 0,
                            last = index == selected.lastIndex,
                            onToggle = { toggle(il) },
                            modifier = if (reduced) Modifier.animateItem(null, null, null) else Modifier.animateItem()
                        )
                    }
                    item(key = "all_header") {
                        GroupLabel(stringResource(R.string.settings_il_all_section), topSpace = 28.dp)
                    }
                } else {
                    item(key = "gap") { Spacer(Modifier.height(if (searching) 12.dp else 20.dp)) }
                }

                if (filtered.isEmpty()) {
                    item(key = "il_empty") {
                        Text(
                            text = stringResource(R.string.settings_il_no_result),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp)
                        )
                    }
                } else {
                    itemsIndexed(filtered, key = { _, il -> "all_${il.slug}" }) { index, il ->
                        IlRow(
                            il = il,
                            checked = il.slug in tercihler.ilSlugs,
                            first = index == 0,
                            last = index == filtered.lastIndex,
                            onToggle = { toggle(il) },
                            modifier = if (reduced) Modifier.animateItem(null, null, null) else Modifier.animateItem()
                        )
                    }
                }
            }
            ScrollEdgeFade(visible = scrolled, modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun GroupLabel(text: String, topSpace: Dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .padding(start = 20.dp, top = topSpace, bottom = 8.dp)
            .semantics { heading() }
    )
}

@Composable
private fun IlRow(
    il: Il,
    checked: Boolean,
    first: Boolean,
    last: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(
        topStart = if (first) 20.dp else 0.dp,
        topEnd = if (first) 20.dp else 0.dp,
        bottomStart = if (last) 20.dp else 0.dp,
        bottomEnd = if (last) 20.dp else 0.dp
    )
    val actionLabel = stringResource(if (checked) R.string.il_deselect else R.string.il_select)
    val state = stringResource(if (checked) R.string.state_selected else R.string.state_not_selected)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clickable(onClickLabel = actionLabel, role = Role.Checkbox, onClick = onToggle)
                .semantics {
                    stateDescription = state
                    toggleableState = ToggleableState(checked)
                }
                .padding(start = 20.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = il.ad,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            SelectionCircle(selected = checked)
        }
        if (!last) {
            Box(
                modifier = Modifier
                    .padding(start = 20.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )
        }
    }
}
