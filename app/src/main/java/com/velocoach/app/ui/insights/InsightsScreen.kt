package com.velocoach.app.ui.insights

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.velocoach.app.data.ActivityEntity
import com.velocoach.app.domain.ActivityFormat
import com.velocoach.app.domain.TrainingMath
import com.velocoach.app.domain.Weeks
import com.velocoach.app.domain.WorkoutSuggester
import com.velocoach.app.ui.components.RouteMap
import com.velocoach.app.util.PointsJson
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel = viewModel()
) {
    val activities by viewModel.activities.collectAsStateWithLifecycle()
    val status by viewModel.status.collectAsStateWithLifecycle()
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val stravaState by viewModel.stravaState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showStravaDialog by remember { mutableStateOf(false) }
    var suggestionForDay by remember { mutableStateOf<WorkoutSuggester.Suggestion?>(null) }

    val gpxPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> uri?.let(viewModel::importGpx) }

    LaunchedEffect(message) {
        message?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.dismissMessage()
        }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Forme") }) },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item { FormCard(status, activities) }
            item {
                ImportCard(
                    stravaState = stravaState,
                    onConnectStrava = { showStravaDialog = true },
                    onSyncStrava = viewModel::syncStrava,
                    onDisconnect = viewModel::disconnectStrava,
                    onImportGpx = {
                        gpxPicker.launch(arrayOf("*/*"))
                    }
                )
            }
            item {
                Text("Séances conseillées", style = MaterialTheme.typography.titleMedium)
            }
            items(suggestions) { suggestion ->
                SuggestionCard(
                    suggestion = suggestion,
                    onAddToPlan = { suggestionForDay = suggestion }
                )
            }
            item {
                Text("Dernières activités", style = MaterialTheme.typography.titleMedium)
            }
            if (activities.isEmpty()) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Aucune activité pour le moment. Connecte Strava ou importe un " +
                                "fichier .gpx exporté depuis Garmin Connect.",
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }
            items(activities, key = { it.id }) { activity ->
                ActivityCard(
                    activity = activity,
                    onDelete = { viewModel.deleteActivity(activity.id) }
                )
            }
        }
    }

    if (showStravaDialog) {
        StravaCredentialsDialog(
            onDismiss = { showStravaDialog = false },
            onSave = { clientId, clientSecret ->
                viewModel.saveStravaCredentials(clientId, clientSecret)
                showStravaDialog = false
                // Ouvre le navigateur pour l'autorisation ; le retour arrive
                // via velocoach://oauth et est traité par le ViewModel.
                runCatching {
                    context.startActivity(
                        android.content.Intent(
                            android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(viewModel.stravaAuthorizeUrl())
                        )
                    )
                }
            }
        )
    }

    suggestionForDay?.let { suggestion ->
        DayPickerDialog(
            suggestion = suggestion,
            onDismiss = { suggestionForDay = null },
            onPick = { epochDay ->
                viewModel.addSuggestionToDay(suggestion, epochDay)
                suggestionForDay = null
            }
        )
    }
}

@Composable
private fun FormCard(status: com.velocoach.app.domain.TrainingStatus, activities: List<ActivityEntity>) {
    val now = System.currentTimeMillis()
    val inWindow: (Long) -> Boolean = { startTime ->
        startTime >= now - 7L * 24 * 3600 * 1000
    }
    val km7 = activities.filter { inWindow(it.startTime) }.sumOf { it.distanceMeters }
    val hours7 = activities.filter { inWindow(it.startTime) }.sumOf { it.durationSeconds }
    val inWindow28: (Long) -> Boolean = { startTime ->
        startTime >= now - 28L * 24 * 3600 * 1000
    }
    val km28 = activities.filter { inWindow28(it.startTime) }.sumOf { it.distanceMeters }
    val hours28 = activities.filter { inWindow28(it.startTime) }.sumOf { it.durationSeconds }

    val formColor = when (status.shape) {
        com.velocoach.app.domain.Shape.BEGINNER -> MaterialTheme.colorScheme.outline
        com.velocoach.app.domain.Shape.VERY_FRESH -> Color(0xFF1565C0)
        com.velocoach.app.domain.Shape.FRESH -> Color(0xFF2E7D32)
        com.velocoach.app.domain.Shape.LOADED -> Color(0xFFF9A825)
        com.velocoach.app.domain.Shape.FATIGUED -> Color(0xFFC62828)
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Forme du moment", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (status.shape == com.velocoach.app.domain.Shape.BEGINNER) "—" else
                        (if (status.formValue() > 0) "+${status.formValue()}" else "${status.formValue()}"),
                    style = MaterialTheme.typography.headlineLarge,
                    color = formColor
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(status.formLabel(), style = MaterialTheme.typography.titleSmall)
                    Text(
                        status.formAdvice(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Stat("Fitness (42 j)", status.fitness.toInt().toString(), Modifier.weight(1f))
                Stat("Fatigue (7 j)", status.fatigue.toInt().toString(), Modifier.weight(1f))
                Stat("Charge 7 j", status.tss7.toInt().toString(), Modifier.weight(1f))
            }
            Text(
                "7 jours : ${ActivityFormat.kilometers(km7)} · ${ActivityFormat.hours(hours7)}\n" +
                    "28 jours : ${ActivityFormat.kilometers(km28)} · ${ActivityFormat.hours(hours28)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ImportCard(
    stravaState: StravaUiState,
    onConnectStrava: () -> Unit,
    onSyncStrava: () -> Unit,
    onDisconnect: () -> Unit,
    onImportGpx: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Importer mes activités", style = MaterialTheme.typography.titleMedium)

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.CloudSync, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Strava", style = MaterialTheme.typography.titleSmall)
                    Text(
                        when {
                            stravaState.busy -> "Synchronisation…"
                            stravaState.isConnected -> "Connecté"
                            stravaState.isConfigured -> "Configuré — autorisation requise"
                            else -> "Non connecté"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (stravaState.busy) {
                    CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp))
                }
            }

            if (stravaState.isConnected) {
                Button(onClick = onSyncStrava, modifier = Modifier.fillMaxWidth()) {
                    Text("Synchroniser Strava")
                }
                TextButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                    Text("Déconnecter Strava")
                }
            } else {
                Button(onClick = onConnectStrava, modifier = Modifier.fillMaxWidth()) {
                    Text("Connecter Strava")
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.FileUpload, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Fichier GPX", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Export depuis connect.garmin.com (Garmin) ou strava.com",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            OutlinedButton(onClick = onImportGpx, modifier = Modifier.fillMaxWidth()) {
                Text("Importer un fichier .gpx")
            }
        }
    }
}

@Composable
private fun StravaCredentialsDialog(
    onDismiss: () -> Unit,
    onSave: (clientId: String, clientSecret: String) -> Unit
) {
    var clientId by remember { mutableStateOf("") }
    var clientSecret by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connecter Strava") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "1. Crée une application sur strava.com/settings/api\n" +
                        "2. Renseigne ton Client ID et Client Secret ici\n" +
                        "3. Autorise l'app dans le navigateur qui va s'ouvrir",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = clientId,
                    onValueChange = { clientId = it },
                    label = { Text("Client ID") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = clientSecret,
                    onValueChange = { clientSecret = it },
                    label = { Text("Client Secret") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(clientId, clientSecret) },
                enabled = clientId.isNotBlank() && clientSecret.isNotBlank()
            ) { Text("Autoriser") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun SuggestionCard(
    suggestion: WorkoutSuggester.Suggestion,
    onAddToPlan: () -> Unit
) {
    val totalSeconds = WorkoutSuggester.totalDurationSeconds(suggestion.blocks)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(suggestion.title, style = MaterialTheme.typography.titleSmall)
            Text(
                suggestion.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "${ActivityFormat.hours(totalSeconds.toLong())} · " +
                        "${WorkoutSuggester.averagePowerPercent(suggestion.blocks)} % FTP",
                    style = MaterialTheme.typography.bodySmall
                )
                Button(onClick = onAddToPlan) { Text("Ajouter au planning") }
            }
        }
    }
}

@Composable
private fun DayPickerDialog(
    suggestion: WorkoutSuggester.Suggestion,
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit
) {
    val today = LocalDate.now()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Placer « ${suggestion.title} »") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                (0..6).forEach { offset ->
                    val day = today.plusDays(offset.toLong())
                    TextButton(
                        onClick = { onPick(day.toEpochDay()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (offset == 0) "Aujourd'hui" else
                                Weeks.dayLabel(day.toEpochDay()) + " " + day.dayOfMonth
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun ActivityCard(
    activity: ActivityEntity,
    onDelete: () -> Unit
) {
    val points = PointsJson.decode(activity.pointsJson)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
            ) {
                if (points.isNotEmpty()) {
                    RouteMap(
                        points = points,
                        modifier = Modifier.fillMaxSize(),
                        lineColor = MaterialTheme.colorScheme.primary,
                        backgroundColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else {
                    Text(
                        "Pas de trace GPS",
                        modifier = Modifier.align(Alignment.Center),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(activity.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            ActivityFormat.date(activity.startTime) + " · " +
                                sourceLabel(activity.source),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = "Supprimer")
                    }
                }
                Text(
                    "${ActivityFormat.hours(activity.durationSeconds)} · " +
                        "${ActivityFormat.kilometers(activity.distanceMeters)} · " +
                        "TSS ${activity.tss.toInt()}" +
                        (if (activity.averagePowerWatts > 0) " · ${activity.averagePowerWatts} W moy." else ""),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

private fun sourceLabel(source: String): String = when (source) {
    "STRAVA" -> "Strava"
    "GARMIN" -> "Garmin"
    else -> source
}
