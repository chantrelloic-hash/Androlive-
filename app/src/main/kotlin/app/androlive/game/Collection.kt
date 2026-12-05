package app.androlive.game

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.androlive.game.art.Expression
import app.androlive.game.art.Look
import app.androlive.game.art.drawCreature
import app.androlive.game.art.drawEgg
import app.androlive.game.art.inUnits
import app.androlive.game.art.poseAt
import app.androlive.sim.Creature
import app.androlive.sim.Form
import app.androlive.sim.Lineage
import app.androlive.sim.Phase

/** Pages qui remplacent l'écran de jeu le temps d'une visite. */
enum class Page { GAME, CODEX, FAMILY }

private fun portraitLook(form: Form): Look = Look(
    lineage = form.lineage,
    form = form,
    size = when (form.stage) {
        Form.Stage.BABY -> 0.7f
        Form.Stage.TEEN_CARED, Form.Stage.TEEN_SCRUFFY -> 0.85f
        else -> 1f
    },
    expression = Expression.CALM,
)

/** Une créature immobile, dessinée comme dans la scène. */
@Composable
fun Portrait(form: Form, size: Dp, modifier: Modifier = Modifier) {
    val look = portraitLook(form)
    Canvas(modifier.size(size)) {
        inUnits(0f, 0f, this.size.minDimension) { drawCreature(look, poseAt(0f, look)) }
    }
}

/** Un membre du foyer en vignette : sa forme, ou son œuf. */
@Composable
fun MemberPortrait(c: Creature, size: Dp, modifier: Modifier = Modifier) {
    val form = c.form
    if (form != null) {
        Portrait(form, size, modifier)
    } else {
        Canvas(modifier.size(size)) {
            inUnits(0f, 0f, this.size.minDimension) { drawEgg(c.lineage, 0f) }
        }
    }
}

/** Forme pas encore vue : une silhouette muette. */
@Composable
private fun Unknown(size: Dp) {
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) { Text("?", style = MaterialTheme.typography.headlineSmall) }
}

/** Indice pour une forme inconnue : on dit le chemin, pas comment l'obtenir. */
private fun stageHint(stage: Form.Stage): String = when (stage) {
    Form.Stage.BABY -> "bébé"
    Form.Stage.TEEN_CARED -> "ado bien tenu"
    Form.Stage.TEEN_SCRUFFY -> "ado débraillé"
    Form.Stage.ADULT_CARED -> "adulte choyé"
    Form.Stage.ADULT_ECCENTRIC -> "adulte original"
    Form.Stage.ADULT_NEGLECTED -> "adulte délaissé"
}

private fun lineageLabel(l: Lineage): String = l.name.lowercase().replaceFirstChar { it.uppercase() }

@Composable
private fun BackHeader(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack) { Text("← Retour") }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}

/** Le carnet d'évolution : les 18 formes, celles déjà vues dessinées, les autres en silhouette. */
@Composable
fun CodexPage(discovered: Set<Form>, onBack: () -> Unit) {
    BackHeader("Carnet d'évolution", onBack)
    Text(
        "${discovered.size} formes vues sur ${Form.entries.size}. Le carnet se transmet d'une vie à l'autre.",
        style = MaterialTheme.typography.bodyMedium,
    )
    for (lineage in listOf(Lineage.BULBE, Lineage.PLUMO, Lineage.MOTTE)) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(lineageLabel(lineage), style = MaterialTheme.typography.titleMedium)
                Form.entries.filter { it.lineage == lineage }.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        row.forEach { form ->
                            Column(Modifier.width(96.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (form in discovered) Portrait(form, 72.dp) else Unknown(72.dp)
                                Text(
                                    if (form in discovered) form.displayName else stageHint(form.stage),
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center,
                                    fontStyle = if (form in discovered) FontStyle.Normal else FontStyle.Italic,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * L'arbre de la lignée, une génération par rang, de la plus ancienne à la plus récente.
 * Au MVP la lignée est une simple chaîne ; parents et enfants (V1.2) s'y rangeront par génération.
 */
@Composable
fun FamilyPage(members: List<Creature>, onBack: () -> Unit) {
    BackHeader("La lignée", onBack)
    if (members.isEmpty()) {
        Text("La lignée commence à peine. Il n'y a encore personne à ranger ici.")
        return
    }
    val generations = members.groupBy { it.generation }.toSortedMap()
    generations.entries.forEachIndexed { i, (generation, list) ->
        if (i > 0) {
            Text("│", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
        }
        Text("Génération $generation", style = MaterialTheme.typography.labelLarge)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            list.sortedBy { it.bornAt }.forEach { c -> FamilyNode(c) }
        }
    }
    HorizontalDivider()
    Text(
        "Chaque œuf posé sur une tombe ouvre une nouvelle génération.",
        style = MaterialTheme.typography.bodySmall,
        fontStyle = FontStyle.Italic,
    )
}

@Composable
private fun FamilyNode(c: Creature) {
    Column(Modifier.width(120.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val form = c.form
        if (form != null) Portrait(form, 64.dp) else Unknown(64.dp)
        Text(c.name.ifBlank { "Sans nom" }, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        Text(
            when (c.phase) {
                Phase.DEAD -> "${form?.displayName ?: ""} · ${ageDays(c)} j"
                Phase.EGG -> "œuf"
                else -> "en vie · ${ageDays(c)} j"
            },
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
        c.scar?.let { Text("cicatrice : ${traitLabel(it)}", style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic) }
    }
}
