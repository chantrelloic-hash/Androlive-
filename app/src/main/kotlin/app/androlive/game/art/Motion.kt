package app.androlive.game.art

import app.androlive.sim.Lineage
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

/** Réaction ponctuelle à une action du joueur, avec sa durée en secondes. */
enum class Reaction(val seconds: Float) {
    EAT(1.5f),
    WASH(1.6f),
    PLAY(1.2f),
    LOVE(1.4f),
    HEAL(1.5f),
    REFUSE(1.0f),
    YAWN(1.4f),
    /** Une pichenette : il sursaute. */
    POKE(0.7f),
    /** Pichenettes d'affilée : il se tortille de rire. */
    TICKLE(1.4f),
    /** Pendant qu'on le caresse du doigt (rejouée en boucle tant que le doigt glisse). */
    PURR(1.0f),
}

/**
 * La posture à un instant donné. Tout est une fonction pure du temps, pour que le dessin
 * soit reproductible (aperçus en test) et que l'animation ne garde aucun état caché.
 */
data class Pose(
    /** Secondes depuis le début, pour les particules et les balancements. */
    val t: Float,
    /** Respiration, de -1 à 1. */
    val breath: Float,
    /** Paupières : 0 ouvertes, 1 fermées. */
    val blink: Float,
    /** Direction du regard, de -1 à 1. */
    val lookX: Float,
    val lookY: Float,
    /** Hauteur du saut, en unités de dessin (le dessin fait 100 unités de côté). */
    val hop: Float,
    /** Écrasement : > 1 étire, < 1 tasse (axe vertical). */
    val stretch: Float,
    /** Inclinaison en degrés. */
    val tilt: Float,
    /** Ouverture de la bouche pour mâcher ou bâiller, 0 à 1. */
    val mouthOpen: Float,
    val reaction: Reaction?,
    /** Avancement de la réaction, 0 à 1. */
    val progress: Float,
)

fun poseAt(t: Float, look: Look, reaction: Reaction? = null, sinceReaction: Float = 0f): Pose {
    val active = reaction?.takeIf { sinceReaction in 0f..it.seconds }
    val p = active?.let { (sinceReaction / it.seconds).coerceIn(0f, 1f) } ?: 0f

    val period = if (look.asleep) 4.8f else 3.2f
    val breath = sin(2 * PI.toFloat() * t / period)

    var hop = 0f
    var stretch = 1f + breath * (if (look.asleep) 0.025f else 0.035f)
    var tilt = 0f
    var mouth = 0f
    val springy = when (look.lineage) {
        Lineage.MOTTE -> 0.35f
        Lineage.BULBE -> 0.7f
        else -> 1f
    }

    // Petits sauts spontanés quand tout va bien (Plumo surtout).
    if (active == null && !look.asleep && look.expression == Expression.HAPPY) {
        val window = 6.5f
        val k = floor(t / window).toInt()
        val local = t - k * window
        if (hash(k, 11) < 0.45f * springy && local < 0.5f) {
            val h = sin(PI.toFloat() * local / 0.5f)
            hop = h * 6f * springy
            stretch += h * 0.06f
        }
    }
    // Tristesse : il se tasse un peu.
    if (look.expression == Expression.MISERABLE) stretch -= 0.04f

    when (active) {
        Reaction.EAT -> {
            mouth = abs(sin(p * 4 * PI.toFloat()))
            stretch += (mouth - 0.5f) * 0.05f
        }
        Reaction.WASH -> {
            tilt = sin(p * 8 * PI.toFloat()) * 6f * (1 - p)
            stretch -= 0.03f
        }
        Reaction.PLAY -> {
            val jumps = 2
            val local = (p * jumps) % 1f
            hop = sin(PI.toFloat() * local) * 18f * springy
            stretch += if (local < 0.12f || local > 0.88f) -0.1f else 0.08f
            tilt = sin(p * 2 * PI.toFloat()) * 8f
        }
        Reaction.LOVE -> {
            stretch += sin(p * 6 * PI.toFloat()) * 0.06f * (1 - p)
            tilt = sin(p * 2 * PI.toFloat()) * 5f
        }
        Reaction.HEAL -> stretch += sin(p * PI.toFloat()) * 0.05f
        Reaction.POKE -> {
            // Écrasé d'un coup, puis rebond.
            val k = 1 - p
            stretch += if (p < 0.2f) -0.12f * (p / 0.2f) else 0.1f * sin((p - 0.2f) / 0.8f * PI.toFloat()) * k
            hop = if (p > 0.2f) sin((p - 0.2f) / 0.8f * PI.toFloat()) * 5f * springy else 0f
        }
        Reaction.TICKLE -> {
            tilt = sin(p * 14 * PI.toFloat()) * 9f * (1 - p * 0.6f)
            stretch += abs(sin(p * 10 * PI.toFloat())) * 0.05f
            mouth = 0.4f + 0.3f * abs(sin(p * 12 * PI.toFloat()))
        }
        Reaction.PURR -> {
            stretch += sin(p * 2 * PI.toFloat()) * 0.02f
            tilt = sin(p * 2 * PI.toFloat()) * 3f
        }
        Reaction.REFUSE -> tilt = sin(p * 6 * PI.toFloat()) * 12f * (1 - p)
        Reaction.YAWN -> {
            mouth = sin(PI.toFloat() * p)
            stretch += mouth * 0.07f
        }
        null -> Unit
    }

    val blink = when {
        look.asleep -> 1f
        active == Reaction.WASH || active == Reaction.LOVE || active == Reaction.PURR || active == Reaction.TICKLE -> 1f
        else -> blinkAt(t)
    }
    val (lx, ly) = if (look.asleep) 0f to 0f else gazeAt(t)
    return Pose(t, breath, blink, lx, ly, hop, stretch, tilt, mouth, active, p)
}

/** Clignement : une fois toutes les 2 à 6 s, parfois deux fois de suite. */
internal fun blinkAt(t: Float): Float {
    val window = 4.2f
    val k = floor(t / window).toInt()
    val local = t - k * window
    val at = 0.3f + hash(k, 3) * 3.4f
    val double = hash(k, 5) < 0.2f
    fun one(start: Float): Float {
        val d = local - start
        val len = 0.16f
        return if (d in 0f..len) 1f - abs(d / len * 2 - 1) else 0f
    }
    return maxOf(one(at), if (double) one(at + 0.28f) else 0f)
}

/** Regard qui se pose ailleurs toutes les quelques secondes. */
internal fun gazeAt(t: Float): Pair<Float, Float> {
    val window = 3.7f
    val k = floor(t / window).toInt()
    val local = t - k * window
    fun target(i: Int): Pair<Float, Float> =
        if (hash(i, 7) < 0.45f) 0f to 0f else (hash(i, 8) * 2 - 1) to (hash(i, 9) * 1.2f - 0.6f)
    val (px, py) = target(k - 1)
    val (nx, ny) = target(k)
    val s = smooth((local / 0.35f).coerceIn(0f, 1f))
    return (px + (nx - px) * s) to (py + (ny - py) * s)
}

internal fun smooth(x: Float): Float = x * x * (3 - 2 * x)

/** Pseudo-hasard reproductible dans [0, 1). */
internal fun hash(i: Int, salt: Int): Float {
    var h = i * 374761393 + salt * 668265263
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777216f
}
