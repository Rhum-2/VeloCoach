package com.velocoach.app.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.velocoach.app.data.WorkoutWithBlocks
import com.velocoach.app.domain.Sports
import com.velocoach.app.domain.WorkoutMath
import com.velocoach.app.domain.WorkoutTemplates

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    onOpenWorkout: (Long) -> Unit,
    onCreateWorkout: () -> Unit,
    onTemplateCreated: (Long) -> Unit,
    viewModel: LibraryViewModel = viewModel()
) {
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    var showTemplates by remember { mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Mes séances") }) },
        floatingActionButton = {
            FloatingActionButton(onClick = { showTemplates = true }) {
                Icon(Icons.Filled.Add, contentDescription = "Nouvelle séance")
            }
        }
    ) { padding ->
        if (workouts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Aucune séance pour le moment", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Touche + pour choisir une séance suggérée (vélo, course, muscu) " +
                        "ou créer une séance sur mesure.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(workouts, key = { it.workout.id }) { workout ->
                    WorkoutCard(
                        workout = workout,
                        onClick = { onOpenWorkout(workout.workout.id) },
                        onDelete = { viewModel.delete(workout.workout.id) }
                    )
                }
            }
        }
    }

    if (showTemplates) {
        TemplatePickerDialog(
            onDismiss = { showTemplates = false },
            onEmptyWorkout = {
                showTemplates = false
                onCreateWorkout()
            },
            onPick = { template ->
                showTemplates = false
                viewModel.createFromTemplate(template, onTemplateCreated)
            }
        )
    }
}

/** Catalogue de séances suggérées, à la manière de l'onglet Entraînement de Strava. */
@Composable
private fun TemplatePickerDialog(
    onDismiss: () -> Unit,
    onEmptyWorkout: () -> Unit,
    onPick: (WorkoutTemplates.Template) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouvelle séance") },
        text = {
            LazyColumn(modifier = Modifier.height(380.dp)) {
                item {
                    TextButton(onClick = onEmptyWorkout, modifier = Modifier.fillMaxWidth()) {
                        Text("Séance vierge (créer de zéro)")
                    }
                    HorizontalDivider()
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WorkoutCard(
    workout: WorkoutWithBlocks,
    onClick: () -> Unit,
    onDelete: () -> Unit
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = workout.workout.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = Sports.label(workout.workout.sport) + " · " +
                        WorkoutMath.formatDuration(WorkoutMath.totalDurationSeconds(workout.blocks)) + " · " +
                        "${workout.blocks.size} blocs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Supprimer")
            }
        }
    }
}
