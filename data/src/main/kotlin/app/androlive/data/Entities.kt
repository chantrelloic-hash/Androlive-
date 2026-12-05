package app.androlive.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

// Instants en millisecondes epoch (Long), énumérations par leur nom (String).
// Pas de TypeConverter : la conversion se fait dans Mappers.kt, à un seul endroit.

/** Foyer. Au MVP il ne porte rien d'autre que son identité ; colocataires et couples en V1-V2. */
@Entity(tableName = "household")
data class HouseholdEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    /** Dernière fois que le joueur a quitté l'écran : le journal d'absence part de là. */
    val lastSeenAt: Long? = null,
    /** Graine de la météo simulée, tirée à la création du foyer. */
    @ColumnInfo(defaultValue = "0") val weatherSeed: Long = 0,
    // V1.3 (base version 9) : colocataire de passage, null s'il n'y en a pas.
    val lodgerKind: String? = null,
    val lodgerArrivedAt: Long? = null,
    val lodgerLeavesAt: Long? = null,
    val lodgerHunger: Double? = null,
    val lodgerMood: Double? = null,
    @ColumnInfo(defaultValue = "0") val lodgerFed: Int = 0,
    val lodgerUpdatedAt: Long? = null,
    val nextGuestAt: Long? = null,
)

/**
 * Une créature, vivante ou morte (les mortes restent pour la tombe et l'arbre).
 * Les petites collections sont encodées en texte par Codec.kt (pas de TypeConverter).
 */
@Entity(
    tableName = "creature",
    foreignKeys = [
        ForeignKey(
            entity = HouseholdEntity::class,
            parentColumns = ["id"],
            childColumns = ["householdId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("householdId")],
)
data class CreatureEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val householdId: Long,
    /** PRINCIPAL, PARTNER ou CHILD (aucune logique avant V1). */
    val role: String,
    /** Parents (0 à 2) ; null pour le premier de la lignée. */
    val parentAId: Long?,
    val parentBId: Long?,
    val generation: Int,
    val name: String,
    /** null tant que l'œuf n'est pas choisi. */
    val lineage: String?,
    val phase: String,
    val form: String?,
    val hatchAt: Long?,
    val bornAt: Long?,
    val lastUpdate: Long,
    val hunger: Double,
    val clean: Double,
    val mood: Double,
    val energy: Double,
    val asleep: Boolean,
    val sleepUntil: Long?,
    val sleepKind: String?,
    val distress: Double,
    /** « TYPE@millis » séparés par « ; ». */
    val recentActions: String,
    /** « NEED@millis » séparés par « ; ». */
    val emptySince: String,
    /** « ILLNESS@millis » séparés par « ; ». */
    val illnesses: String,
    /** « ILLNESS=n » séparés par « ; ». */
    val cureProgress: String,
    /** Guérisons spontanées prévues, « ILLNESS@millis » séparés par « ; ». */
    @ColumnInfo(defaultValue = "") val selfCureAt: String = "",
    /** Coup de chaleur : début de la série d'heures au frais. */
    val coolSince: Long? = null,
    /** Traits actifs, du plus ancien au plus récent : « TRAIT@millis » séparés par « ; ». */
    @ColumnInfo(defaultValue = "") val traits: String = "",
    val scar: String? = null,
    /** Les 3 derniers jours clos, pour les traits (voir Codec.kt). */
    @ColumnInfo(defaultValue = "") val recentDays: String = "",
    val lastActionAt: Long? = null,
    val pendingReminderAt: Long? = null,
    @ColumnInfo(defaultValue = "0") val ignoredReminders: Int = 0,
    @ColumnInfo(defaultValue = "0") val reachedWill: Boolean = false,
    /** Actions de toute la vie (pour la tombe). */
    @Embedded(prefix = "life_") val lifeStats: StatsColumns = StatsColumns(0.0, 0.0, 0.0, ""),
    @ColumnInfo(defaultValue = "0") val longestAbsenceMin: Long = 0,
    /** Souvenir hérité de la créature précédente. */
    val heirloom: String? = null,
    /** V1.2 (base version 8) : cicatrice du parent, à moitié d'effet. */
    val familyTrait: String? = null,
    /** V1.3 (base version 9) : colocataires nourris / ignorés (Hospitalier, Territorial). */
    @ColumnInfo(defaultValue = "0") val lodgersFed: Int = 0,
    @ColumnInfo(defaultValue = "0") val lodgersIgnored: Int = 0,
    @Embedded(prefix = "phase_") val phaseStats: StatsColumns,
    @Embedded(prefix = "day_") val dayStats: StatsColumns,
    val dayStart: Long?,
    val elderDeathAt: Long?,
    val diedAt: Long?,
    val deathCause: String?,
)

/** Statistiques de soin d'une période (phase ou jour en cours). */
data class StatsColumns(
    val careIntegral: Double,
    val hours: Double,
    val neglectHours: Double,
    /** « ACTION=n » séparés par « ; ». */
    val actions: String,
    /** « HABIT=n » séparés par « ; » (conditions des traits). */
    @ColumnInfo(defaultValue = "") val habits: String = "",
)

/** Bilan d'un jour simulé (clos à 4 h locale), gardé toute la vie : tombe et traits. */
@Entity(
    tableName = "daily_summary",
    primaryKeys = ["creatureId", "day"],
    foreignKeys = [
        ForeignKey(
            entity = CreatureEntity::class,
            parentColumns = ["id"],
            childColumns = ["creatureId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class DailySummaryEntity(
    val creatureId: Long,
    /** Date locale ISO (2026-01-05). */
    val day: String,
    val careScore: Double? = null,
    val neglectHours: Double? = null,
    /** « ACTION=n » séparés par « ; ». */
    val counts: String = "",
    val firstVisitAt: Long? = null,
    val visits: Int = 0,
    val longestAbsenceH: Double = 0.0,
)

/** Journal brut : actions du joueur et événements de simulation (30 jours glissants). */
@Entity(
    tableName = "care_event",
    foreignKeys = [
        ForeignKey(
            entity = CreatureEntity::class,
            parentColumns = ["id"],
            childColumns = ["creatureId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("creatureId", "at")],
)
data class CareEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val creatureId: Long,
    val at: Long,
    val type: String,
    @ColumnInfo(defaultValue = "{}") val payloadJson: String,
)

/** Carnet d'évolution : formes découvertes, partagé entre toutes les vies. L'écran arrive en V1. */
@Entity(tableName = "codex")
data class CodexEntity(
    @PrimaryKey val form: String,
    val species: String,
    val discoveredAt: Long,
)
