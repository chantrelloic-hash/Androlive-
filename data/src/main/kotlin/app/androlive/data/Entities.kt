package app.androlive.data

import androidx.room.ColumnInfo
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
)

/** Une créature, vivante ou morte (les mortes restent pour la tombe et l'arbre). */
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
    /** Actions de la dernière heure, « TYPE@millis » séparés par des « ; ». */
    @ColumnInfo(defaultValue = "") val recentActions: String,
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
