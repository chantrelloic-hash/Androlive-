package app.androlive.talk

import app.androlive.sim.talk.cleanReply
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

/** D'où vient une réplique : l'IA du téléphone, l'IA en ligne, ou les textes écrits. */
enum class ReplySource { DEVICE, CLOUD, WRITTEN }

data class Spoken(
    val text: String,
    val source: ReplySource,
    /** Pourquoi l'IA n'a pas répondu, quand ce sont les textes écrits qui parlent. */
    val why: String? = null,
    val millis: Long = 0,
)

/**
 * Fait parler la créature : l'IA choisie si elle répond à temps et reste dans le personnage,
 * sinon une réplique écrite. Ne lève jamais d'exception : le jeu marche sans IA.
 */
class Talker(
    val nano: NanoEngine = NanoEngine(),
    private val cloud: CloudEngine = CloudEngine(),
) {
    suspend fun speak(prefs: VoicePrefs, prompt: String, name: String, written: () -> String): Spoken {
        val start = System.currentTimeMillis()
        var why: String? = null
        val raw: String? = when (prefs.mode) {
            VoiceMode.OFF -> null.also { why = "IA désactivée" }
            VoiceMode.DEVICE -> when (val state = nano.state()) {
                NanoState.Available -> attempt(NANO_TIMEOUT_MS, { why = it }) { nano.generate(prompt) }
                else -> null.also { why = describe(state) }
            }
            VoiceMode.CLOUD -> if (prefs.apiKey.isBlank()) {
                null.also { why = "pas de clé API" }
            } else {
                attempt(CLOUD_TIMEOUT_MS, { why = it }) { cloud.generate(prefs.apiKey, prompt) }
            }
        }
        val millis = System.currentTimeMillis() - start
        val clean = cleanReply(raw, name)
        if (clean != null) {
            val source = if (prefs.mode == VoiceMode.CLOUD) ReplySource.CLOUD else ReplySource.DEVICE
            return Spoken(clean, source, millis = millis)
        }
        if (raw != null && why == null) why = "réponse écartée : « ${raw.take(60)} »"
        return Spoken(written(), ReplySource.WRITTEN, why ?: "pas de réponse", millis)
    }

    private suspend fun attempt(timeoutMs: Long, onError: (String) -> Unit, block: suspend () -> String?): String? {
        var finished = false
        val result = withTimeoutOrNull(timeoutMs) {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                onError(e.message ?: e.javaClass.simpleName)
                null
            }.also { finished = true }
        }
        if (!finished) onError("trop lent (plus de ${timeoutMs / 1000} s)")
        return result
    }

    companion object {
        const val NANO_TIMEOUT_MS = 15_000L
        const val CLOUD_TIMEOUT_MS = 15_000L

        fun describe(state: NanoState): String = when (state) {
            NanoState.Checking -> "vérification…"
            NanoState.Available -> "prêt"
            NanoState.Downloadable -> "modèle à télécharger"
            is NanoState.Downloading -> "téléchargement en cours" + (state.megabytes?.let { " ($it Mo)" } ?: "")
            NanoState.Unavailable -> "non disponible sur ce téléphone"
            is NanoState.Failed -> "erreur : ${state.reason}"
        }
    }
}
