package app.androlive.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.androlive.AndroliveApp
import app.androlive.data.CareEventEntity
import app.androlive.data.DailySummaryEntity
import app.androlive.game.art.Reaction
import app.androlive.game.art.ReactionCue
import app.androlive.reminders.ReminderPrefs
import app.androlive.reminders.ReminderScheduler
import app.androlive.sim.ActionRefused
import app.androlive.sim.ActionType
import app.androlive.sim.Creature
import app.androlive.sim.Hemisphere
import app.androlive.sim.Form
import app.androlive.sim.Household
import app.androlive.sim.Weather
import app.androlive.sim.newEggAt
import app.androlive.sim.defaultTarget
import app.androlive.sim.Lodger
import app.androlive.sim.at
import java.time.ZoneId
import app.androlive.sim.Lineage
import app.androlive.sim.Phase
import app.androlive.sim.Role
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

data class GameUiState(
    val loaded: Boolean = false,
    /** La créature affichée, et cible des actions. */
    val creature: Creature? = null,
    /** Tout le foyer (parent, enfant), le principal d'abord. */
    val members: List<Creature> = emptyList(),
    /** Colocataire de passage, jauges à l'heure actuelle. */
    val lodger: Lodger? = null,
    /** Lignes du journal d'absence à afficher ; null = rien à montrer (ou déjà fermé). */
    val journal: List<String>? = null,
    /** Réaction ponctuelle à une action (refus…). */
    val message: String? = null,
    val now: Instant? = null,
    /** Tombe : quand l'œuf apparaît dessus. */
    val newEggAt: Instant? = null,
    val cemetery: List<Creature> = emptyList(),
    /** Formes déjà vues (carnet partagé entre les vies). */
    val codex: Set<Form> = emptySet(),
    /** Météo simulée du foyer, maintenant. */
    val weather: Weather? = null,
    val clockOffset: Duration = Duration.ZERO,
    /** Dernière réaction à jouer à l'écran (manger, se laver, refuser…). */
    val cue: ReactionCue? = null,
    val debugEvents: List<CareEventEntity> = emptyList(),
    val debugSummaries: List<DailySummaryEntity> = emptyList(),
)

class GameViewModel(private val app: AndroliveApp) : ViewModel() {
    private val repository = app.repository
    private val clock = app.clock

    private val _state = MutableStateFlow(GameUiState())
    val state: StateFlow<GameUiState> = _state.asStateFlow()

    val reminderPrefs: StateFlow<ReminderPrefs> =
        app.reminderSettings.prefs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReminderPrefs())

    val hemisphere: StateFlow<Hemisphere> =
        app.climateSettings.hemisphere.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Hemisphere.NORTH)

    /** Une seule écriture à la fois (le tick de 30 s et les boutons). */
    private val lock = Mutex()

    /** Membre choisi par le joueur ; à chaque retour, le plus mal en point. */
    private var selected: Role? = null

    /** Retour au premier plan : simule l'absence et prépare le journal. */
    fun onEnter() = launchLocked { welcome() }

    /** Départ de l'écran : le prochain journal partira d'ici. */
    fun onLeave() = launchLocked {
        repository.leave(clock.now())
        ReminderScheduler.reschedule(app)
    }

    /** Toutes les 30 s pendant que l'écran est visible, pour animer les jauges. */
    fun tick() = launchLocked { show(repository.advance(clock.now())) }

    fun feed(kind: ActionType = ActionType.FEED_MEAL) = act(kind)

    fun chooseEgg(lineage: Lineage) = launchLocked { show(repository.chooseEgg(lineage, clock.now())) }

    fun name(creatureId: Long, name: String) = launchLocked {
        if (name.isBlank()) return@launchLocked
        repository.rename(creatureId, name)
        show(repository.advance(clock.now()))
    }

    /** Le joueur touche l'autre membre du foyer : il devient la cible des actions. */
    fun select(role: Role) = launchLocked {
        selected = role
        show(repository.advance(clock.now()))
    }

    fun wash() = act(ActionType.WASH)

    fun play() = act(ActionType.PLAY)

    fun bed() = act(ActionType.BED)

    fun pet() = act(ActionType.PET)

    fun heal() = act(ActionType.HEAL)

    fun takeEgg() = launchLocked { show(repository.takeEggFromGrave(clock.now())) }

    fun setHemisphere(value: Hemisphere) {
        viewModelScope.launch {
            app.climateSettings.setHemisphere(value)
            lock.withLock { show(repository.advance(clock.now())) }
        }
    }

    fun setNeedReminders(enabled: Boolean) {
        viewModelScope.launch { app.reminderSettings.setNeeds(enabled) }
    }

    fun setDistressReminders(enabled: Boolean) {
        viewModelScope.launch { app.reminderSettings.setDistress(enabled) }
    }

    fun dismissJournal() = _state.update { it.copy(journal = null) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    // ---- Debug ----

    /** Fait comme si le joueur était parti pendant [by] : le journal raconte ce qui s'est passé. */
    fun debugAdvance(by: Duration) = launchLocked {
        repository.leave(clock.now())
        clock.advance(by)
        welcome()
    }

    fun debugCreate(lineage: Lineage = Lineage.PLUMO) = launchLocked {
        repository.createDebugCreature(clock.now(), lineage)
        show(repository.advance(clock.now()))
    }

    /** Nourrir ou jouer avec le colocataire. */
    fun lodgerAct(action: ActionType) = launchLocked { show(repository.actOnLodger(action, clock.now())) }

    fun debugLodger() = launchLocked { show(repository.debugLodger(clock.now())) }

    fun debugLayEgg() = launchLocked { show(repository.debugLayEgg(clock.now())) }

    fun debugReset() = launchLocked {
        repository.resetAll()
        clock.reset()
        _state.value = GameUiState()
        welcome()
    }

    private fun act(action: ActionType) = launchLocked {
        val role = _state.value.creature?.role
        val (household, events) = repository.act(action, clock.now(), role) ?: return@launchLocked
        show(household)
        val refused = events.filterIsInstance<ActionRefused>().lastOrNull()
        val name = _state.value.creature?.name.orEmpty()
        val reaction = if (refused != null) Reaction.REFUSE else reactionTo(action)
        _state.update {
            it.copy(
                message = refused?.let { r -> refusalLine(r, name) },
                cue = ReactionCue(reaction, (it.cue?.id ?: 0L) + 1),
            )
        }
    }

    private suspend fun welcome() {
        val welcome = repository.welcome(clock.now())
        selected = welcome.household?.let(::defaultTarget)
        show(welcome.household)
        val creature = welcome.household?.members?.get(Role.PRINCIPAL)
        if (creature != null && welcome.since != null) {
            val laconic = creature.distress >= 24.0 && creature.phase != Phase.DEAD
            val lines = if (laconic) {
                listOf(laconicLine())
            } else {
                welcome.journals.flatMap { (member, events) ->
                    events.mapNotNull { journalLine(it, member.name.ifBlank { "Le petit" }) }
                }
            }
            val greeting = if (creature.phase == Phase.DEAD) null else traitGreeting(creature)
            _state.update {
                it.copy(journal = lines.ifEmpty { listOf(ambianceLine(creature.name)) } + listOfNotNull(greeting))
            }
        }
    }

    private suspend fun show(household: Household?) {
        val members = household?.members?.values.orEmpty().sortedBy { it.role.ordinal }
        val creature = household?.members?.let { m -> selected?.let(m::get) ?: m[Role.PRINCIPAL] } ?: members.firstOrNull()
        val events = creature?.let { repository.recentEvents(it.id) }.orEmpty()
        val summaries = creature?.let { repository.recentSummaries(it.id) }.orEmpty()
        _state.update {
            it.copy(
                loaded = true,
                creature = creature,
                members = members,
                lodger = household?.lodger?.at(clock.now()),
                now = clock.now(),
                weather = household?.let { h -> repository.weather(h, clock.now()) },
                newEggAt = creature?.diedAt?.let { d -> newEggAt(d, ZoneId.systemDefault()) },
                cemetery = repository.cemetery(),
                codex = repository.codex().mapNotNull { e -> runCatching { Form.valueOf(e.form) }.getOrNull() }.toSet(),
                clockOffset = clock.offset,
                debugEvents = events,
                debugSummaries = summaries,
            )
        }
    }

    private fun launchLocked(block: suspend () -> Unit) {
        viewModelScope.launch { lock.withLock { block() } }
    }

    private fun reactionTo(action: ActionType): Reaction = when (action) {
        ActionType.FEED_MEAL, ActionType.FEED_TREAT, ActionType.FEED_ODD -> Reaction.EAT
        ActionType.WASH -> Reaction.WASH
        ActionType.PLAY -> Reaction.PLAY
        ActionType.BED -> Reaction.YAWN
        ActionType.PET -> Reaction.LOVE
        ActionType.HEAL -> Reaction.HEAL
    }

    companion object {
        fun factory(app: AndroliveApp): ViewModelProvider.Factory = viewModelFactory {
            initializer { GameViewModel(app) }
        }
    }
}
