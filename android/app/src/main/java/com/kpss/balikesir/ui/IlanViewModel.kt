package com.kpss.balikesir.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kpss.balikesir.data.Ilan
import com.kpss.balikesir.data.IlanRepository
import com.kpss.balikesir.data.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface IlanListUiState {
    data object Loading : IlanListUiState
    data class Success(val ilanlar: List<Ilan>) : IlanListUiState
    data object Failure : IlanListUiState

    /** Hic il secili degil (ve Turkiye geneli kapali): sorgu atilmaz. */
    data object NoSelection : IlanListUiState
}

class IlanViewModel : ViewModel() {

    private val retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<IlanListUiState> = combine(Prefs.state, retryTrigger) { t, _ -> t }
        .flatMapLatest { t ->
            if (t.ilKodlari.isEmpty()) {
                flowOf(IlanListUiState.NoSelection)
            } else {
                IlanRepository.observeIlanlar(t)
                    .map<List<Ilan>, IlanListUiState> { IlanListUiState.Success(it) }
                    .onStart { emit(IlanListUiState.Loading) }
                    .catch { emit(IlanListUiState.Failure) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IlanListUiState.Loading)

    fun retry() {
        retryTrigger.value = retryTrigger.value + 1
    }
}

sealed interface IlanDetailUiState {
    data object Loading : IlanDetailUiState
    data class Found(val ilan: Ilan) : IlanDetailUiState
    data object NotFound : IlanDetailUiState
    data object Failure : IlanDetailUiState
}

class IlanDetailViewModel(savedStateHandle: SavedStateHandle) : ViewModel() {

    private val ilanId: String = savedStateHandle.get<String>("ilanId").orEmpty()

    private val _uiState = MutableStateFlow<IlanDetailUiState>(IlanDetailUiState.Loading)
    val uiState: StateFlow<IlanDetailUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.value = IlanDetailUiState.Loading
        viewModelScope.launch {
            val result: IlanDetailUiState = try {
                val ilan = IlanRepository.getIlan(ilanId)
                if (ilan != null) IlanDetailUiState.Found(ilan) else IlanDetailUiState.NotFound
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                IlanDetailUiState.Failure
            }
            _uiState.value = result
        }
    }
}
