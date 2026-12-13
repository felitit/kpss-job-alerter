package com.kpss.balikesir.ui.detail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kpss.balikesir.R
import com.kpss.balikesir.data.Ilan
import com.kpss.balikesir.ui.IlanDetailUiState
import com.kpss.balikesir.ui.IlanDetailViewModel
import com.kpss.balikesir.ui.common.BackButton
import com.kpss.balikesir.ui.common.DeadlineChip
import com.kpss.balikesir.ui.common.ScrollEdgeFade
import com.kpss.balikesir.ui.common.displayCase
import com.kpss.balikesir.ui.common.DeadlineStatus
import com.kpss.balikesir.ui.common.IlanFormat
import com.kpss.balikesir.ui.common.LoadingBlock
import com.kpss.balikesir.ui.common.PillButton
import com.kpss.balikesir.ui.common.ScreenMessage
import com.kpss.balikesir.ui.common.SurfaceCard
import com.kpss.balikesir.ui.common.deadlineStatus

@Composable
fun DetailScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: IlanDetailViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        BackButton(onBack = onBack)

        when (val current = state) {
            IlanDetailUiState.Loading -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) { LoadingBlock() }

            IlanDetailUiState.NotFound -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ScreenMessage(
                    title = stringResource(R.string.detail_not_found_title),
                    body = stringResource(R.string.detail_not_found_body)
                )
            }

            IlanDetailUiState.Failure -> Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                ScreenMessage(
                    title = stringResource(R.string.error_title),
                    body = stringResource(R.string.error_body),
                    actionLabel = stringResource(R.string.retry),
                    onAction = viewModel::load
                )
            }

            is IlanDetailUiState.Found -> DetailContent(
                ilan = current.ilan,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun DetailContent(ilan: Ilan, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status = deadlineStatus(ilan.sonBasvuruTarihi, soonThresholdDays = 30)

    val scrollState = rememberScrollState()
    Column(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.weight(1f)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = displayCase(ilan.kurumAdi),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            if (ilan.pozisyon.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = displayCase(ilan.pozisyon),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(28.dp))
            SurfaceCard(contentPadding = PaddingValues(horizontal = 24.dp)) {
                val published = IlanFormat.date(ilan.ilanTarihi)
                if (published != null) {
                    InfoRow(label = stringResource(R.string.detail_published), value = published)
                    RowDivider()
                }
                InfoRow(
                    label = stringResource(R.string.detail_deadline),
                    value = IlanFormat.date(ilan.sonBasvuruTarihi)
                        ?: stringResource(R.string.detail_deadline_none),
                    chip = status
                )
                RowDivider()
                InfoRow(
                    label = stringResource(R.string.detail_source),
                    value = sourceLabel(ilan.kaynak)
                )
                RowDivider()
                InfoRow(label = stringResource(R.string.detail_city), value = ilText(ilan))
                RowDivider()
                InfoRow(label = stringResource(R.string.detail_pt), value = ptText(ilan))
            }

            Spacer(Modifier.height(32.dp))
            Text(
                text = stringResource(R.string.detail_summary),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(12.dp))
            SurfaceCard {
                Text(
                    text = ilan.ozetSartlar.ifBlank { stringResource(R.string.detail_summary_empty) },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(24.dp))
        }
        ScrollEdgeFade(visible = scrollState.value > 0, modifier = Modifier.align(Alignment.TopCenter))
        }

        PillButton(
            text = stringResource(R.string.open_official),
            onClick = { openUrl(context, ilan.kaynakUrl) },
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
        )
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    chip: DeadlineStatus? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End
            )
            if (chip != null) {
                Spacer(Modifier.height(6.dp))
                DeadlineChip(chip)
            }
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
private fun ilText(ilan: Ilan): String = when {
    ilan.iller.isNotEmpty() -> {
        val shown = ilan.iller.take(MAX_SHOWN_IL).joinToString(", ")
        val rest = ilan.iller.size - MAX_SHOWN_IL
        if (rest > 0) "$shown +$rest" else shown
    }
    // Eski kayitlar: yalnizca "il" alani var.
    ilan.ilKodlari.isEmpty() && ilan.il.isNotBlank() -> ilan.il
    else -> stringResource(R.string.detail_turkiye_geneli)
}

@Composable
private fun ptText(ilan: Ilan): String {
    val pts = ilan.puanTurleri.filter { !it.equals("belirsiz", ignoreCase = true) }
    return if (pts.isEmpty()) stringResource(R.string.detail_deadline_none) else pts.joinToString(", ")
}

private const val MAX_SHOWN_IL = 5

@Composable
private fun sourceLabel(kaynak: String): String = when (kaynak) {
    "kariyerkapisi" -> stringResource(R.string.source_kariyerkapisi)
    "iskur" -> stringResource(R.string.source_iskur)
    "resmigazete" -> stringResource(R.string.source_resmigazete)
    else -> kaynak
}

private fun openUrl(context: Context, url: String) {
    val uri = Uri.parse(url.trim())
    val scheme = uri.scheme?.lowercase()
    if (scheme == "https" || scheme == "http") {
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            return
        } catch (e: ActivityNotFoundException) {
            // fall through to toast
        }
    }
    Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
}
