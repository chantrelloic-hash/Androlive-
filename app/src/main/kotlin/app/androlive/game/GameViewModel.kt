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
import app.androlive.sim.talk.ActionOutcome
import app.androlive.sim.talk.MAX_HISTORY
import app.androlive.sim.talk.MAX_SAID
import app.androlive.sim.talk.Situation
import app.androlive.sim.talk.TalkTurn
import app.androlive.sim.talk.actionSituation
import app.androlive.sim.talk.Surroundings
import app.androlive.sim.talk.buildPrompt
import app.androlive.sim.talk.feeling
import app.androlive.sim.talk.fallbackSituation
import app.androlive.sim.talk.parseIntent
import app.androlive.sim.talk.writtenLine
import app.androlive.talk.NanoState
import app.androlive.talk.Spoken
import app.androlive.talk.VoiceMode
import app.androlive.talk.VoicePrefs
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
    /** La conversation en cours (en mémoire seulement), la plus récente à la fin. */
    val talk: List<TalkTurn> = emptyList(),
    /** La créature « réfléchit » : l'IA prépare sa réponse. */
    val thinking: Boolean = false,
    /** D'où venait la dernière réplique, pour vérifier que l'IA marche. */
    val lastSpoken: Spoken? = null,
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

    val voicePrefs: StateFlow<VoicePrefs> =
        app.voiceSettings.prefs.stateIn(viewModelScope, SharingStarted.Eagerly, VoicePrefs())

    private val _nano = MutableStateFlow<NanoState>(NanoState.Checking)
    /** État de Gemini Nano sur ce téléphone, pour les réglages. */
    val nano: StateFlow<NanoState> = _nano.asStateFlow()

    /** Compteur des répliques écrites : fait tourner les variantes. */
    private var lineSeed = 0

    /** Instants des dernières pichenettes : trois d'affilée, il rit. */
    private val pokes = ArrayDeque<Long>()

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
        val outcome = actLocked(action) ?: return@launchLocked
        val c = _state.value.creature ?: return@launchLocked
        val line = outcome.second ?: writtenLine(c.lineage, c.phase, actionSituation(action), lineSeed++)
        _state.update { it.copy(message = line) }
    }

    /**
     * Applique l'action, joue la réaction ; rend le résultat et, en cas de refus, la phrase
     * du moteur qui l'explique. À appeler sous le verrou.
     */
    private suspend fun actLocked(action: ActionType): Pair<ActionOutcome, String?>? {
        val role = _state.value.creature?.role
        val (household, events) = repository.act(action, clock.now(), role) ?: return null
        show(household)
        val refused = events.filterIsInstance<ActionRefused>().lastOrNull()
        val name = _state.value.creature?.name.orEmpty()
        val reaction = if (refused != null) Reaction.REFUSE else reactionTo(action)
        _state.update { it.copy(cue = ReactionCue(reaction, (it.cue?.id ?: 0L) + 1)) }
        return ActionOutcome(action, refused != null) to refused?.let { r -> refusalLine(r, name) }
    }

    // ---- Toucher et parler ----

    /** Une pichenette sur la créature ; trois en moins de 1,5 s, il rit. Rien ne change dans le moteur. */
    fun poke() {
        val c = _state.value.creature ?: return
        if (c.phase == Phase.EGG || c.phase == Phase.DEAD) return
        val now = System.currentTimeMillis()
        pokes.addLast(now)
        while (pokes.isNotEmpty() && now - pokes.first() > 1_500) pokes.removeFirst()
        val (reaction, situation) = when {
            c.asleep -> null to Situation.ASLEEP
            pokes.size >= 3 -> Reaction.TICKLE to Situation.TICKLE
            else -> Reaction.POKE to Situation.POKE
        }
        if (reaction == Reaction.TICKLE) pokes.clear()
        _state.update {
            it.copy(
                message = writtenLine(c.lineage, c.phase, situation, lineSeed++),
                cue = reaction?.let { r -> ReactionCue(r, (it.cue?.id ?: 0L) + 1) } ?: it.cue,
            )
        }
    }

    /**
     * Le joueur écrit à la créature. Un ordre reconnu (« mange », « au bain ») passe par le moteur
     * comme un bouton ; puis l'IA répond avec la voix de l'espèce, ou un texte écrit à défaut.
     */
    fun say(text: String) {
        val said = text.trim().take(MAX_SAID)
        if (said.isEmpty() || _state.value.thinking) return
        viewModelScope.launch {
            val intent = parseIntent(said)
            val before = _state.value.creature ?: return@launch
            _state.update { it.copy(talk = (it.talk + TalkTurn(true, said)).takeLast(MAX_HISTORY), message = null) }
            if (before.phase == Phase.EGG || before.phase == Phase.DEAD) {
                val line = if (before.phase == Phase.EGG) "L'œuf ne répond pas. C'est un œuf." else "Il n'y a plus personne pour répondre."
                _state.update { it.copy(message = line) }
                return@launch
            }
            val outcome = intent.action?.let { action -> lock.withLock { actLocked(action) } }
            val c = _state.value.creature ?: return@launch
            _state.update { it.copy(thinking = true) }
            val history = _state.value.talk.dropLast(1)
            val prompt = buildPrompt(c, said, outcome?.first, history, surroundings(c))
            val spoken = app.talker.speak(voicePrefs.value, prompt, c.name) {
                outcome?.second ?: writtenLine(c.lineage, c.phase, fallbackSituation(intent, outcome?.first, c), lineSeed++)
            }
            _state.update {
                it.copy(
                    thinking = false,
                    message = spoken.text,
                    lastSpoken = spoken,
                    talk = (it.talk + TalkTurn(false, spoken.text)).takeLast(MAX_HISTORY),
                )
            }
        }
    }

    /** Tout ce que l'écran sait autour de la créature, en clair pour l'IA. */
    private fun surroundings(c: Creature): Surroundings {
        val st = _state.value
        val others = st.members.filter { it.id != c.id && it.phase != Phase.DEAD }.map { m ->
            val who = when {
                m.role == Role.CHILD -> "ton enfant"
                c.role == Role.CHILD -> "ton parent"
                else -> "un proche"
            }
            val what = if (m.phase == Phase.EGG) "encore dans son œuf" else "${m.form?.displayName ?: "créature"}, ${feeling(m)}"
            "$who ${m.name.ifBlank { "" }} ($what)".replace("  ", " ")
        }
        return Surroundings(
            now = clock.now(),
            zone = ZoneId.systemDefault(),
            weather = st.weather?.let { w -> "${skyWords(w.sky)}, ${"%.0f".format(w.tempC)} °C" + (w.oddity?.let { o -> ", ${oddityLabel(o).lowercase()}" } ?: "") },
            season = st.weather?.let { seasonLabel(it.season) },
            traits = c.traits.map { traitLabel(it.trait) },
            scar = c.scar?.let(::traitLabel),
            familyTrait = c.familyTrait?.let(::traitLabel),
            souvenir = c.heirloom?.let(::souvenirLabel),
            companions = others,
            visitor = st.lodger?.let { lodgerName(it.kind) },
        )
    }

    // ---- Réglages de la voix ----

    fun refreshNano() {
        viewModelScope.launch { _nano.value = app.talker.nano.state() }
    }

    fun downloadNano() {
        viewModelScope.launch { app.talker.nano.download().collect { _nano.value = it } }
    }

    fun setVoiceMode(mode: VoiceMode) {
        viewModelScope.launch { app.voiceSettings.setMode(mode) }
    }

    fun setApiKey(key: String) {
        viewModelScope.launch { app.voiceSettings.setApiKey(key) }
    }

    fun setHaptics(enabled: Boolean) {
        viewModelScope.launch { app.voiceSettings.setHaptics(enabled) }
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
