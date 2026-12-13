package com.kpss.balikesir.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kpss.balikesir.R
import com.kpss.balikesir.data.Prefs
import com.kpss.balikesir.scan.IlListesi
import com.kpss.balikesir.ui.common.BackButton
import com.kpss.balikesir.ui.common.CardShape
import com.kpss.balikesir.ui.common.IosSwitch
import com.kpss.balikesir.ui.common.PillTextField
import com.kpss.balikesir.ui.common.ScrollEdgeFade
import com.kpss.balikesir.ui.common.TextAction
import com.kpss.balikesir.ui.common.pressScaleClickable
import com.kpss.balikesir.ui.common.rememberTick

private val PRESET_PT = listOf("p3", "p93", "p94", "p121", "p122", "p123")

@Composable
fun SettingsScreen(onBack: () -> Unit, onIllerClick: () -> Unit, modifier: Modifier = Modifier) {
    val tercihler by Prefs.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ilListesi = remember { IlListesi.fromAssets(context) }
    val tick = rememberTick()

    var ptInput by rememberSaveable { mutableStateOf("") }
    var ptInvalid by rememberSaveable { mutableStateOf(false) }

    val toplam = tercihler.ilSlugs.size + if (tercihler.genel) 1 else 0
    val limitReached = toplam >= Prefs.MAX_SECIM

    fun addPt() {
        val code = Prefs.normalizePt(ptInput)
        if (code == null) {
            ptInvalid = true
        } else {
            Prefs.setPt(code, true)
            tick()
            ptInput = ""
            ptInvalid = false
        }
    }

    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.canScrollBackward } }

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
                item(key = "title") {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                }

                // ---- Puan türleri ----
                item(key = "pt") {
                    SettingsGroup(title = stringResource(R.string.settings_pt_title)) {
                        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
                            PtChips(selected = tercihler.ptCodes, onTick = tick)
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PillTextField(
                                    value = ptInput,
                                    onValueChange = { ptInput = it; ptInvalid = false },
                                    hint = stringResource(R.string.settings_pt_add_hint),
                                    imeAction = ImeAction.Done,
                                    capitalization = KeyboardCapitalization.Characters,
                                    containerColor = MaterialTheme.colorScheme.background,
                                    onAction = ::addPt,
                                    modifier = Modifier.weight(1f)
                                )
                                TextAction(text = stringResource(R.string.settings_pt_add), onClick = ::addPt)
                            }
                            if (ptInvalid) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = stringResource(R.string.settings_pt_invalid),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }

                // ---- Bildirim kapsamı ----
                item(key = "scope") {
                    SettingsGroup(
                        title = stringResource(R.string.settings_scope_title),
                        footer = if (limitReached && !tercihler.genel) {
                            stringResource(R.string.settings_il_limit, Prefs.MAX_SECIM)
                        } else null
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                            SwitchRow(
                                title = stringResource(R.string.settings_genel_title),
                                body = stringResource(R.string.settings_genel_body),
                                checked = tercihler.genel,
                                onChange = { if (Prefs.setGenel(it)) tick() }
                            )
                            RowDivider()
                            SwitchRow(
                                title = stringResource(R.string.settings_belirsiz_title),
                                body = stringResource(R.string.settings_belirsiz_body),
                                checked = tercihler.belirsiz,
                                onChange = { Prefs.setBelirsiz(it); tick() }
                            )
                        }
                    }
                }

                // ---- İller ----
                item(key = "il") {
                    val secili = tercihler.ilSlugs.size
                    val summary = when (secili) {
                        0 -> stringResource(R.string.settings_il_none)
                        1 -> ilListesi.bySlug(tercihler.ilSlugs.first())?.ad ?: tercihler.ilSlugs.first()
                        else -> stringResource(R.string.summary_il_count, secili)
                    }
                    SettingsGroup(
                        title = null,
                        footer = if (secili == 0 && !tercihler.genel) {
                            stringResource(R.string.settings_il_hint)
                        } else null
                    ) {
                        IllerLinkRow(summary = summary, onClick = onIllerClick)
                    }
                }
            }
            ScrollEdgeFade(visible = scrolled, modifier = Modifier.align(Alignment.TopCenter))
        }
    }
}

/** iOS Ayarlar tarzı grup: küçük gri üst başlık, yuvarlak kart, isteğe bağlı gri alt açıklama. */
@Composable
private fun SettingsGroup(
    title: String?,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier = Modifier.padding(top = if (title != null) 32.dp else 24.dp)) {
        if (title != null) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 20.dp, bottom = 8.dp)
                    .semantics { heading() }
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .background(MaterialTheme.colorScheme.surface),
            content = content
        )
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp)
            )
        }
    }
}

@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
private fun IllerLinkRow(summary: String, onClick: () -> Unit) {
    val title = stringResource(R.string.settings_il_title)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressScaleClickable(
                onClick = onClick,
                onClickLabel = stringResource(R.string.settings_il_open),
                focusShape = CardShape
            )
            .semantics(mergeDescendants = true) {}
            .padding(start = 20.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PtChips(selected: Set<String>, onTick: () -> Unit) {
    val custom = selected.filter { it !in PRESET_PT }
    val all = (PRESET_PT + custom).sortedBy { it.removePrefix("p").toIntOrNull() ?: Int.MAX_VALUE }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        for (code in all) {
            PtChip(
                label = code.uppercase(),
                selected = code in selected,
                removable = code !in PRESET_PT,
                onClick = { Prefs.setPt(code, code !in selected); onTick() }
            )
        }
    }
}

@Composable
private fun PtChip(label: String, selected: Boolean, removable: Boolean, onClick: () -> Unit) {
    val bg = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background
    val fg = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val removeLabel = stringResource(R.string.settings_pt_remove, label)
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .pressScaleClickable(onClick = onClick, focusShape = CircleShape)
            .semantics {
                this.selected = selected
                if (removable) contentDescription = removeLabel
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .clip(CircleShape)
                .background(bg)
                .padding(horizontal = 18.dp, vertical = 9.dp)
        ) {
            Text(
                text = if (removable) "$label  ×" else label,
                style = MaterialTheme.typography.titleMedium,
                color = fg
            )
        }
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = body,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        IosSwitch(checked = checked)
    }
}
