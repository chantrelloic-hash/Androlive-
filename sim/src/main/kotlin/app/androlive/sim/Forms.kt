package app.androlive.sim

/**
 * Les 6 formes de chaque espèce pure (DESIGN.md, Arbres d'évolution), codées en dur.
 * Les hybrides (V3) auront leur arbre réduit.
 */
enum class Form(val lineage: Lineage, val stage: Stage, val displayName: String) {
    BULBE_BEBE(Lineage.BULBE, Stage.BABY, "Bébé Bulbe"),
    BULBON(Lineage.BULBE, Stage.TEEN_CARED, "Bulbon"),
    TROUBLE(Lineage.BULBE, Stage.TEEN_SCRUFFY, "Trouble"),
    MEDUSE_ROYALE(Lineage.BULBE, Stage.ADULT_CARED, "Méduse royale"),
    PHILOSOPHE(Lineage.BULBE, Stage.ADULT_ECCENTRIC, "Philosophe de bocal"),
    VASARD(Lineage.BULBE, Stage.ADULT_NEGLECTED, "Vasard"),

    PLUMO_BEBE(Lineage.PLUMO, Stage.BABY, "Bébé Plumo"),
    PLUMET(Lineage.PLUMO, Stage.TEEN_CARED, "Plumet"),
    EBOURIFFE(Lineage.PLUMO, Stage.TEEN_SCRUFFY, "Ébouriffé"),
    HERAUT(Lineage.PLUMO, Stage.ADULT_CARED, "Héraut"),
    PIGEON_OPERA(Lineage.PLUMO, Stage.ADULT_ECCENTRIC, "Pigeon d'opéra"),
    CORBEAU_NOTAIRE(Lineage.PLUMO, Stage.ADULT_NEGLECTED, "Corbeau notaire"),

    MOTTE_BEBE(Lineage.MOTTE, Stage.BABY, "Bébé Motte"),
    POUSSE(Lineage.MOTTE, Stage.TEEN_CARED, "Pousse"),
    CAILLOU(Lineage.MOTTE, Stage.TEEN_SCRUFFY, "Caillou"),
    JARDIN_AMBULANT(Lineage.MOTTE, Stage.ADULT_CARED, "Jardin ambulant"),
    MONOLITHE(Lineage.MOTTE, Stage.ADULT_ECCENTRIC, "Monolithe"),
    TERRIER_HANTE(Lineage.MOTTE, Stage.ADULT_NEGLECTED, "Terrier hanté"),
    ;

    enum class Stage { BABY, TEEN_CARED, TEEN_SCRUFFY, ADULT_CARED, ADULT_ECCENTRIC, ADULT_NEGLECTED }

    companion object {
        /** null pour un hybride (pas encore d'arbre). */
        fun of(lineage: Lineage, stage: Stage): Form? = entries.firstOrNull { it.lineage == lineage && it.stage == stage }
    }
}

/** Bébé vers ado : score de soin du stade bébé ≥ 60 donne l'ado Soigné. */
internal fun teenStage(stats: CareStats, tuning: Tuning): Form.Stage =
    if (stats.careScore >= tuning.teenCaredScore) Form.Stage.TEEN_CARED else Form.Stage.TEEN_SCRUFFY

/**
 * Ado vers adulte, dans l'ordre : 1. négligence ≥ 24 h : négligé ; 2. jouer ou coucher > 40 %
 * des actions : excentrique ; 3. score ≥ 70 : soigné ; 4. sinon excentrique.
 */
internal fun adultStage(stats: CareStats, tuning: Tuning): Form.Stage {
    val playful = (stats.actions[ActionType.PLAY] ?: 0) + (stats.actions[ActionType.BED] ?: 0)
    return when {
        stats.neglectHours >= tuning.adultNeglectHours -> Form.Stage.ADULT_NEGLECTED
        stats.totalActions > 0 && playful > tuning.eccentricActionShare * stats.totalActions -> Form.Stage.ADULT_ECCENTRIC
        stats.careScore >= tuning.adultCaredScore -> Form.Stage.ADULT_CARED
        else -> Form.Stage.ADULT_ECCENTRIC
    }
}
