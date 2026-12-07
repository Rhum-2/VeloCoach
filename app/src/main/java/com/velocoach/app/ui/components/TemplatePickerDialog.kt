package com.velocoach.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.velocoach.app.domain.Sports
import com.velocoach.app.domain.WorkoutTemplates

/**
 * Catalogue de séances suggérées, à la manière de l'onglet Entraînement de
 * Strava : vélo, course à pied et musculation. Utilisé depuis la bibliothèque
 * ET depuis le planning (ajout d'une séance n'importe quel jour).
 */
@Composable
fun TemplatePickerDialog(
    onDismiss: () -> Unit,
    onEmptyWorkout: (() -> Unit)?,
    onPick: (WorkoutTemplates.Template) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Catalogue de séances") },
        text = {
            LazyColumn(modifier = Modifier.height(380.dp)) {
                if (onEmptyWorkout != null) {
                    item {
                        TextButton(onClick = onEmptyWorkout, modifier = Modifier.fillMaxWidth()) {
                            Text("Séance vierge (créer de zéro)")
                        }
                        HorizontalDivider()
                    }
                }
                listOf(
                    Sports.RIDE to "Vélo",
                    Sports.RUN to "Course à pied",
                    Sports.STRENGTH to "Musculation"
                ).forEach { (sport, label) ->
                    item {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(WorkoutTemplates.bySport(sport)) { template ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                        ) {
                            Text(template.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                text = template.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(onClick = { onPick(template) }) {
                                Text("Utiliser ce modèle")
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
