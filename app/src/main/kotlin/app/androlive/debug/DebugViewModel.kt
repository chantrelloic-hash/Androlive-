package app.androlive.debug

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.androlive.data.CareEventEntity
import app.androlive.data.GameRepository
import app.androlive.sim.Creature
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.Instant

data class DebugUiState(
    val loaded: Boolean = false,
    val creatures: List<Creature> = emptyList(),
    val events: List<CareEventEntity> = emptyList(),
    val refreshedAt: Instant? = null,
)

/**
 * Écran de debug de l'étape 1 : simule à l'ouverture puis toutes les 30 secondes
 * tant que l'écran est visible (voir DebugScreen), et affiche les valeurs brutes.
 */
class DebugViewModel(private val repository: GameRepository) : ViewModel() {
    private val _state = MutableStateFlow(DebugUiState())
    val state: StateFlow<DebugUiState> = _state.asStateFlow()

    fun refresh() {
        viewModelScope.launch {
            val now = Instant.now()
            val household = repository.advance(now)
            val creatures = household?.members?.values?.sortedBy { it.id }.orEmpty()
            val events = creatures.firstOrNull()?.let { repository.recentEvents(it.id) }.orEmpty()
            _state.value = DebugUiState(loaded = true, creatures = creatures, events = events, refreshedAt = now)
        }
    }

    fun createCreature() {
        viewModelScope.launch {
            repository.createDebugCreature(Instant.now())
            refresh()
        }
    }

    fun reset() {
        viewModelScope.launch {
            repository.resetAll()
            refresh()
        }
    }

    companion object {
        fun factory(repository: GameRepository): ViewModelProvider.Factory = viewModelFactory {
            initializer { DebugViewModel(repository) }
        }
    }
}
