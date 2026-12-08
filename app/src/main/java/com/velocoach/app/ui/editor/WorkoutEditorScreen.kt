package com.velocoach.app.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.velocoach.app.VeloCoachApp
import com.velocoach.app.data.BlockType
import com.velocoach.app.data.WorkoutBlockEntity
import com.velocoach.app.domain.Sports
import com.velocoach.app.domain.WorkoutMath
import com.velocoach.app.ui.VeloCoachViewModelFactory
import com.velocoach.app.ui.components.PowerProfileChart
import com.velocoach.app.ui.components.blockTitle
import com.velocoach.app.ui.components.colorFor
import com.velocoach.app.ui.components.labelFor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditorScreen(
    onDone: () -> Unit,
    workoutId: Long = -1L,
    viewModel: WorkoutEditorViewModel = run {
        val app = LocalContext.current.applicationContext as VeloCoachApp
        viewModel(
            key = "editor-$workoutId",
            factory = VeloCoachViewModelFactory(app, workoutId)
        )
    }
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val maxHeartRate by viewModel.maxHeartRate.collectAsStateWithLifecycle()
    var editingIndex by remember { mutableStateOf<Int?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.id == 0L) "Nouvelle séance" else "Modifier la séance") },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.save(onDone) }) {
                        Icon(Icons.Filled.Check, contentDescription = "Enregistrer")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                OutlinedTextField(
                    value = state.name,
                    onValueChange = viewModel::updateName,
                    label = { Text("Nom de la séance") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            item {
                OutlinedTextField(
                    value = state.description,
                    onValueChange = viewModel::updateDescription,
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            item {
                Column {
                    Text("Profil de puissance", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    PowerProfileChart(
                        blocks = state.blocks,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "Durée : ${WorkoutMath.formatDuration(WorkoutMath.totalDurationSeconds(state.blocks))}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = if (state.sport == "STRENGTH") {
                                "Volume : " + WorkoutMath.formatDuration(
                                    state.blocks.sumOf { b ->
                                        b.repetitions.coerceAtLeast(1) * b.durationSeconds +
                                            b.recoverySeconds * (b.repetitions - 1).coerceAtLeast(0)
                                    }
                                )
                            } else if (state.blocks.all { it.powerLow <= 0 && it.powerHigh <= 0 && (it.hrLow > 0 || it.hrHigh > 0) }) {
                                "Intensité : cible cardio"
                            } else {
                                "Intensité : ${WorkoutMath.averagePowerPercent(state.blocks)} " +
                                    Sports.intensityLabel(state.sport)
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            item {
                Column {
                    Text("Ajouter un bloc", style = MaterialTheme.typography.titleSmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.addBlock(BlockType.WARMUP) },
                            label = { Text("Échauff.") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.addBlock(BlockType.STEADY) },
                            label = { Text("Continu") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.addBlock(BlockType.INTERVAL) },
                            label = { Text("Intervalles") }
                        )
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.addBlock(BlockType.COOLDOWN) },
                            label = { Text("Retour calme") }
                        )
                    }
                }
            }
            item {
                Text("Structure", style = MaterialTheme.typography.titleSmall)
            }
            itemsIndexed(state.blocks) { index, block ->
                BlockCard(
                    block = block,
                    sport = state.sport,
                    maxHeartRate = maxHeartRate,
                    onEdit = { editingIndex = index },
                    onRemove = { viewModel.removeBlock(index) }
                )
            }
        }
    }

    editingIndex?.let { index ->
        val block = state.blocks.getOrNull(index)
        if (block == null) {
            editingIndex = null
        } else {
            BlockEditDialog(
                block = block,
                sport = state.sport,
                maxHeartRate = maxHeartRate,
                onDismiss = { editingIndex = null },
                onConfirm = { updated ->
                    viewModel.updateBlock(index, updated)
                    editingIndex = null
                }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BlockCard(
    block: WorkoutBlockEntity,
    sport: String,
    maxHeartRate: Int,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(colorFor(block.type), CircleShape)
            )
            Spacer(modifier = Modifier.size(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(blockTitle(block, sport), style = MaterialTheme.typography.titleSmall)
                Text(
                    text = Sports.blockSummary(block, sport, ftp = 0, maxHeartRate),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Filled.Edit, contentDescription = "Modifier le bloc")
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = "Supprimer le bloc")
            }
        }
    }
}

@Composable
private fun BlockEditDialog(
    block: WorkoutBlockEntity,
    sport: String,
    maxHeartRate: Int,
    onDismiss: () -> Unit,
    onConfirm: (WorkoutBlockEntity) -> Unit
) {
    val isInterval = block.type == BlockType.INTERVAL
    val isStrength = sport == "STRENGTH"
    var label by remember { mutableStateOf(block.label) }
    var durationMinutes by remember { mutableStateOf((block.durationSeconds / 60).toString()) }
    var durationSeconds by remember { mutableStateOf(block.durationSeconds.toString()) }
    var powerLow by remember { mutableStateOf(block.powerLow.toString()) }
    var powerHigh by remember { mutableStateOf(block.powerHigh.toString()) }
    // Mode de cible : puissance (% FTP / % allure) ou cardio (% FC max).
    var useHr by remember {
        mutableStateOf(
            block.powerLow <= 0 && block.powerHigh <= 0 && (block.hrLow > 0 || block.hrHigh > 0)
        )
    }
    var hrLow by remember { mutableStateOf(block.hrLow.toString()) }
    var hrHigh by remember { mutableStateOf(block.hrHigh.toString()) }
    var repetitions by remember { mutableStateOf(block.repetitions.toString()) }
    var recovery by remember { mutableStateOf(block.recoverySeconds.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (isStrength) "Exercice" else labelFor(block.type)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (isStrength) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it.take(60) },
                        label = { Text("Nom de l'exercice") },
                        placeholder = { Text("Squats, Pompes...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                when {
                    isInterval -> {
                        NumberField("Durée d'un effort (s)", durationSeconds) { durationSeconds = it }
                        NumberField("Répétitions", repetitions) { repetitions = it }
                        NumberField("Récupération entre efforts (s)", recovery) { recovery = it }
                    }
                    isStrength -> {
                        NumberField("Durée d'une série (s)", durationSeconds) { durationSeconds = it }
                        NumberField("Séries", repetitions) { repetitions = it }
                        NumberField("Récupération entre séries (s)", recovery) { recovery = it }
                    }
                    else -> {
                        NumberField("Durée (min)", durationMinutes) { durationMinutes = it }
                    }
                }
                if (!isStrength) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !useHr,
                            onClick = { useHr = false },
                            label = { Text(if (sport == "RUN") "% allure" else "% FTP") }
                        )
                        FilterChip(
                            selected = useHr,
                            onClick = { useHr = true },
                            label = { Text("Cardio (% FC max)") }
                        )
                    }
                    if (useHr) {
                        val hint = if (maxHeartRate > 0) {
                            "FC max ${maxHeartRate} bpm"
                        } else {
                            "Règle ta FC max dans le Profil pour voir les bpm"
                        }
                        Text(hint, style = MaterialTheme.typography.bodySmall)
                        NumberField("Cardio min (% FC max)", hrLow) { hrLow = it }
                        NumberField("Cardio max (% FC max)", hrHigh) { hrHigh = it }
                    } else {
                        val unit = if (sport == "RUN") "% allure" else "% FTP"
                        NumberField("Intensité min ($unit)", powerLow) { powerLow = it }
                        NumberField("Intensité max ($unit)", powerHigh) { powerHigh = it }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                // Selon le mode : la cible active est renseignée, l'autre est effacée.
                val newPowerLow = if (useHr || isStrength) 0 else
                    (powerLow.toIntOrNull() ?: block.powerLow).coerceIn(0, 400)
                val newPowerHigh = if (useHr || isStrength) 0 else
                    (powerHigh.toIntOrNull() ?: block.powerHigh).coerceIn(0, 400)
                val newHrLow = if (!useHr || isStrength) 0 else
                    (hrLow.toIntOrNull() ?: block.hrLow).coerceIn(0, 100)
                val newHrHigh = if (!useHr || isStrength) 0 else
                    (hrHigh.toIntOrNull() ?: block.hrHigh).coerceIn(0, 100)
                val newBlock = when {
                    isInterval -> block.copy(
                        label = label.trim(),
                        durationSeconds = (durationSeconds.toIntOrNull() ?: block.durationSeconds)
                            .coerceAtLeast(1),
                        repetitions = (repetitions.toIntOrNull() ?: block.repetitions).coerceAtLeast(1),
                        recoverySeconds = (recovery.toIntOrNull() ?: block.recoverySeconds).coerceAtLeast(0),
                        powerLow = newPowerLow,
                        powerHigh = newPowerHigh,
                        hrLow = newHrLow,
                        hrHigh = newHrHigh
                    )
                    isStrength -> block.copy(
                        label = label.trim(),
                        durationSeconds = (durationSeconds.toIntOrNull() ?: block.durationSeconds)
                            .coerceAtLeast(1),
                        repetitions = (repetitions.toIntOrNull() ?: block.repetitions).coerceAtLeast(1),
                        recoverySeconds = (recovery.toIntOrNull() ?: block.recoverySeconds).coerceAtLeast(0),
                        powerLow = 0,
                        powerHigh = 0,
                        hrLow = 0,
                        hrHigh = 0
                    )
                    else -> block.copy(
                        label = label.trim(),
                        durationSeconds = ((durationMinutes.toIntOrNull() ?: (block.durationSeconds / 60)) * 60)
                            .coerceAtLeast(60),
                        powerLow = newPowerLow,
                        powerHigh = newPowerHigh,
                        hrLow = newHrLow,
                        hrHigh = newHrHigh
                    )
                }
                onConfirm(newBlock)
            }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
private fun NumberField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter { it.isDigit() }.take(5)) },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true
    )
}
