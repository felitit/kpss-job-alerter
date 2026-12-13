package com.kpss.balikesir.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kpss.balikesir.R
import com.kpss.balikesir.data.Ilan
import com.kpss.balikesir.data.Prefs
import com.kpss.balikesir.data.Tercihler
import com.kpss.balikesir.scan.IlListesi
import com.kpss.balikesir.ui.IlanListUiState
import com.kpss.balikesir.ui.IlanViewModel
import com.kpss.balikesir.ui.common.DeadlineChip
import com.kpss.balikesir.ui.common.FadeIn
import com.kpss.balikesir.ui.common.IlanFormat
import com.kpss.balikesir.ui.common.LoadingBlock
import com.kpss.balikesir.ui.common.ScrollEdgeFade
import com.kpss.balikesir.ui.common.displayCase
import com.kpss.balikesir.ui.common.ptListText
import com.kpss.balikesir.ui.common.ScreenMessage
import com.kpss.balikesir.ui.common.SurfaceCard
import com.kpss.balikesir.ui.common.TextAction
import com.kpss.balikesir.ui.common.deadlineStatus
import com.kpss.balikesir.ui.common.pressScaleClickable
import com.kpss.balikesir.ui.common.screenContentPadding

@Composable
fun ListScreen(
    onIlanClick: (String) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    notificationsOff: Boolean = false,
    onEnableNotifications: () -> Unit = {},
    onDismissNotifications: () -> Unit = {},
    viewModel: IlanViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val tercihler by Prefs.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ilListesi = remember { IlListesi.fromAssets(context) }
    val summary = summaryText(tercihler, ilListesi)

    val listState = rememberLazyListState()
    val scrolled by remember { derivedStateOf { listState.canScrollBackward } }
    val statusBar = WindowInsets.safeDrawing.asPaddingValues().calculateTopPadding()

    Box(modifier = modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = screenContentPadding(top = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") { ListHeader(summary = summary, onSettingsClick = onSettingsClick) }

        if (notificationsOff) {
            item(key = "notifications_off") {
                NotificationsOffRow(
                    onEnable = onEnableNotifications,
                    onDismiss = onDismissNotifications
                )
            }
        }

        when (val current = state) {
            IlanListUiState.Loading -> item(key = "loading") { LoadingBlock() }

            IlanListUiState.Failure -> item(key = "error") {
                ScreenMessage(
                    title = stringResource(R.string.error_title),
                    body = stringResource(R.string.error_body),
                    actionLabel = stringResource(R.string.retry),
                    onAction = viewModel::retry
                )
            }

            IlanListUiState.NoSelection -> item(key = "no_selection") {
                ScreenMessage(
                    title = stringResource(R.string.no_selection_title),
                    body = stringResource(R.string.no_selection_body),
                    actionLabel = stringResource(R.string.preferences),
                    onAction = onSettingsClick
                )
            }

            is IlanListUiState.Success -> {
                if (current.ilanlar.isEmpty()) {
                    item(key = "empty") {
                        ScreenMessage(
                            title = stringResource(R.string.empty_title),
                            body = stringResource(R.string.empty_body)
                        )
                    }
                } else {
                    itemsIndexed(current.ilanlar, key = { _, ilan -> ilan.id }) { index, ilan ->
                        FadeIn(index = index) {
                            IlanCard(ilan = ilan, onClick = { onIlanClick(ilan.id) })
                        }
                    }
                }
            }
        }
    }
    ScrollEdgeFade(
        visible = scrolled,
        solidTop = statusBar,
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }
}

@Composable
private fun ListHeader(summary: String, onSettingsClick: () -> Unit) {
    Column(modifier = Modifier.padding(top = 24.dp, bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.list_title),
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            // 16 dp ic bosluk kadar sola kaydirilir: metin 20 dp kenar cizgisine hizalanir.
            TextAction(
                text = stringResource(R.string.preferences),
                onClick = onSettingsClick,
                modifier = Modifier.offset(x = 16.dp)
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun summaryText(t: Tercihler, iller: IlListesi): String {
    val n = t.ilSlugs.size
    val geneli = stringResource(R.string.summary_turkiye_geneli)
    val parts = buildList {
        when {
            n == 1 -> add(iller.bySlug(t.ilSlugs.first())?.ad ?: t.ilSlugs.first())
            n > 1 -> add(stringResource(R.string.summary_il_count, n))
            !t.genel -> add(stringResource(R.string.summary_no_il))
        }
        if (t.genel) add(geneli)
        val codes = t.ptCodes.mapNotNull { it.removePrefix("p").toIntOrNull() }.sorted().map { "P$it" } +
            if (t.belirsiz) listOf(stringResource(R.string.summary_pt_undefined)) else emptyList()
        add(
            if (codes.isEmpty()) stringResource(R.string.summary_no_pt)
            else stringResource(R.string.summary_pt, codes.joinToString(", "))
        )
    }
    return parts.joinToString(" · ")
}

@Composable
private fun NotificationsOffRow(onEnable: () -> Unit, onDismiss: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val message = stringResource(R.string.notifications_off)
    val action = stringResource(R.string.notifications_enable)
    val label = buildAnnotatedString {
        append(message)
        append(" — ")
        withStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold)) { append(action) }
    }
    SurfaceCard(contentPadding = PaddingValues(start = 20.dp, end = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .weight(1f)
                    .pressScaleClickable(onClick = onEnable)
                    .heightIn(min = 48.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
            )
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .pressScaleClickable(
                        onClick = onDismiss,
                        focusShape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.dismiss),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun IlanCard(ilan: Ilan, onClick: () -> Unit) {
    val status = deadlineStatus(ilan.sonBasvuruTarihi)
    val deadline = IlanFormat.shortDate(ilan.sonBasvuruTarihi)
    val meta = listOfNotNull(ilPart(ilan), ptListText(ilan.puanTurleri)).joinToString(" · ")
    SurfaceCard(
        modifier = Modifier.pressScaleClickable(
            onClick = onClick,
            onClickLabel = stringResource(R.string.open_details)
        )
    ) {
        Text(
            text = displayCase(ilan.kurumAdi),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis
        )
        if (ilan.pozisyon.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = displayCase(ilan.pozisyon),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (deadline != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = stringResource(R.string.deadline_short, deadline),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    if (status != null) {
                        Spacer(Modifier.height(6.dp))
                        DeadlineChip(status)
                    }
                }
            }
        }
    }
}

/** "Balıkesir" / "3 il" / "Türkiye geneli"; DetailScreen.ilText ile aynı veri kuralı. */
@Composable
private fun ilPart(ilan: Ilan): String = when {
    ilan.iller.size == 1 -> ilan.iller.first()
    ilan.iller.size > 1 -> stringResource(R.string.summary_il_count, ilan.iller.size)
    ilan.ilKodlari.isEmpty() && ilan.il.isNotBlank() -> ilan.il
    else -> stringResource(R.string.summary_turkiye_geneli)
}
