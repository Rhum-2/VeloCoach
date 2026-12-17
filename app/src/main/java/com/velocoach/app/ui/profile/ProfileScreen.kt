package com.velocoach.app.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.velocoach.app.util.AppUpdater

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    viewModel: ProfileViewModel = viewModel()
) {
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val garminState by viewModel.garminState.collectAsStateWithLifecycle()
    val garminMfa by viewModel.garminMfa.collectAsStateWithLifecycle()
    val raceGoals by viewModel.raceGoals.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var ftpText by remember { mutableStateOf("") }
    var hrText by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(profile?.ftpWatts) {
        profile?.let { ftpText = if (it.ftpWatts > 0) it.ftpWatts.toString() else "" }
    }
    LaunchedEffect(profile?.maxHeartRate) {
        profile?.let { hrText = if (it.maxHeartRate > 0) it.maxHeartRate.toString() else "" }
    }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Profil") }) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("FTP — Functional Threshold Power", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "La puissance moyenne maximale que tu peux tenir pendant une heure. " +
                            "Elle sert à calibrer l'intensité de tes séances (% FTP) et à afficher des watts cibles.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = ftpText,
                        onValueChange = {
                            ftpText = it.filter { char -> char.isDigit() }.take(3)
                            saved = false
                        },
                        label = { Text("FTP (watts)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            ftpText.toIntOrNull()?.let { watts ->
                                viewModel.setFtp(watts)
                                saved = true
                            }
                        },
                        enabled = ftpText.toIntOrNull() != null
                    ) {
                        Text("Enregistrer")
                    }
                    if (saved) {
                        Text(
                            "FTP enregistrée ✓",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("FC max — fréquence cardiaque maximale", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Ta fréquence cardiaque maximale en bpm (test terrain ou 220 − âge). " +
                            "Elle sert aux cibles cardio de tes séances quand tu n'as pas " +
                            "de capteur de puissance, et à l'export .fit vers Garmin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = hrText,
                        onValueChange = {
                            hrText = it.filter { char -> char.isDigit() }.take(3)
                            saved = false
                        },
                        label = { Text("FC max (bpm)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            hrText.toIntOrNull()?.let { bpm ->
                                viewModel.setMaxHeartRate(bpm)
                                saved = true
                            }
                        },
                        enabled = hrText.toIntOrNull() != null
                    ) {
                        Text("Enregistrer")
                    }
                    if (saved) {
                        Text(
                            "Enregistré ✓",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // ————— Cibles des séances : % FTP ou % FC max —————
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Cibles des séances", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Force les cibles de tes entraînements (génération de semaine, " +
                            "affichage, export .fit et synchro Garmin) selon le matériel " +
                            "dont tu disposes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        androidx.compose.material3.FilterChip(
                            selected = (profile?.targetMode ?: "FTP") == "FTP",
                            onClick = { viewModel.setTargetMode("FTP") },
                            label = { Text("% FTP (watts)") }
                        )
                        androidx.compose.material3.FilterChip(
                            selected = (profile?.targetMode ?: "FTP") == "HR",
                            onClick = { viewModel.setTargetMode("HR") },
                            label = { Text("% FC max (bpm)") }
                        )
                    }
                    Text(
                        if ((profile?.targetMode ?: "FTP") == "HR") {
                            "Mode FC : les séances générées affichent des plages de " +
                                "fréquence cardiaque (bpm) — idéal sans capteur de puissance."
                        } else {
                            "Mode FTP : les séances générées affichent des plages de " +
                                "puissance en watts (nécessite un capteur de puissance)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // —————— Garmin Connect ——————
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Garmin Connect", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Connecte ton compte pour synchroniser tes séances planifiées " +
                            "directement dans le calendrier Garmin (onglet Semaine → « Synchroniser Garmin »).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    when (val gs = garminState) {
                        is GarminState.Connected -> {
                            Text(
                                "Connecté : ${gs.email} ✓",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            TextButton(onClick = viewModel::logoutGarmin) {
                                Text("Se déconnecter")
                            }
                        }
                        is GarminState.LoggingIn -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(18.dp).width(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Connexion à Garmin…", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is GarminState.Error -> {
                            Text(
                                "Erreur : ${gs.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> {}
                    }
                    if (garminState !is GarminState.Connected && garminState !is GarminState.LoggingIn) {
                        var garminEmail by remember { mutableStateOf(viewModel.garminEmailPrefill) }
                        var garminPassword by remember { mutableStateOf("") }
                        OutlinedTextField(
                            value = garminEmail,
                            onValueChange = { garminEmail = it },
                            label = { Text("Email Garmin") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
                        )
                        OutlinedTextField(
                            value = garminPassword,
                            onValueChange = { garminPassword = it },
                            label = { Text("Mot de passe") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation()
                        )
                        Button(
                            onClick = { viewModel.loginGarmin(garminEmail.trim(), garminPassword) },
                            enabled = garminEmail.isNotBlank() && garminPassword.isNotBlank()
                        ) {
                            Text("Se connecter")
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Objectif", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Le coach adaptatif choisit le type de séances selon cet objectif " +
                            "et ta forme du moment (onglet Forme).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.velocoach.app.domain.WorkoutSuggester.GOALS.forEach { goal ->
                            androidx.compose.material3.FilterChip(
                                selected = (profile?.goal ?: "FITNESS") == goal,
                                onClick = { viewModel.setGoal(goal) },
                                label = {
                                    Text(com.velocoach.app.domain.WorkoutSuggester.goalLabel(goal))
                                }
                            )
                        }
                    }
                }
            }


            // ————— Mise à jour de l'application —————
            // ———— Objectif course / plan multi-semaines ————
            RaceGoalCard(raceGoals = raceGoals, viewModel = viewModel)

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Application", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Version ${AppUpdater.currentVersionName()} " +
                            "(build ${AppUpdater.currentVersionCode()}). L'app vérifie " +
                            "automatiquement les nouvelles versions sur GitHub.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    when (val state = updateState) {
                        is UpdateState.Checking, is UpdateState.Downloading -> {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(
                                    modifier = Modifier.height(18.dp).width(18.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    if (state is UpdateState.Downloading) "Téléchargement…" else "Recherche de mise à jour…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        is UpdateState.Available -> {
                            Text(
                                "Nouvelle version disponible : ${state.info.tag}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Button(
                                onClick = { viewModel.downloadUpdate(state.info) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Télécharger et installer")
                            }
                        }
                        is UpdateState.ReadyToInstall -> {
                            Text(
                                "APK ${state.info.tag} téléchargé — touche « Installer » pour " +
                                    "terminer la mise à jour.",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Button(
                                onClick = { viewModel.installUpdate(context, state.file) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Installer")
                            }
                        }
                        is UpdateState.UpToDate -> {
                            Text(
                                "Tu es à jour ✓",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        is UpdateState.Error -> {
                            Text(
                                "Erreur : ${state.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                        else -> {}
                    }
                    TextButton(onClick = viewModel::checkForUpdates) {
                        Text("Rechercher une mise à jour")
                    }
                }
            }

            val currentHr = profile?.maxHeartRate ?: 0
            if (currentHr > 0) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Zones cardio (% FC max)", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        HrZoneRow("Récupération", "50–60 %", currentHr * 50 / 100, currentHr * 60 / 100)
                        HrZoneRow("Endurance", "60–72 %", currentHr * 60 / 100, currentHr * 72 / 100)
                        HrZoneRow("Tempo", "73–82 %", currentHr * 73 / 100, currentHr * 82 / 100)
                        HrZoneRow("Seuil", "83–90 %", currentHr * 83 / 100, currentHr * 90 / 100)
                        HrZoneRow("VO2max", "91–97 %", currentHr * 91 / 100, currentHr * 97 / 100)
                    }
                }
            }

            val currentFtp = profile?.ftpWatts ?: 0
            if (currentFtp > 0) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Zones d'entraînement", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        ZoneRow("Récupération", "40–55 %", currentFtp * 40 / 100, currentFtp * 55 / 100)
                        ZoneRow("Endurance", "56–75 %", currentFtp * 56 / 100, currentFtp * 75 / 100)
                        ZoneRow("Tempo", "76–90 %", currentFtp * 76 / 100, currentFtp * 90 / 100)
                        ZoneRow("Seuil", "91–105 %", currentFtp * 91 / 100, currentFtp * 105 / 100)
                        ZoneRow("VO2max", "106–120 %", currentFtp * 106 / 100, currentFtp * 120 / 100)
                        ZoneRow("Sprint / PMA", "> 120 %", currentFtp * 121 / 100, currentFtp * 2)
                    }
                }
            }
        }
    }

    // —————— Dialog : code de vérification Garmin (MFA) ——————
    garminMfa?.let { method ->
        var mfaCode by remember(method) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = viewModel::cancelGarminMfa,
            title = { Text("Code de vérification") },
            text = {
                Column {
                    Text(
                        "Garmin a envoyé un code de vérification ($method). " +
                            "Saisis-le pour terminer la connexion."
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = mfaCode,
                        onValueChange = { mfaCode = it.filter { c -> c.isLetterOrDigit() }.take(8) },
                        label = { Text("Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.submitGarminMfaCode(mfaCode) },
                    enabled = mfaCode.isNotBlank()
                ) {
                    Text("Valider")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelGarminMfa) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun HrZoneRow(name: String, percent: String, lowBpm: Int, highBpm: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Text(
            "$percent · $lowBpm–$highBpm bpm",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ZoneRow(name: String, percent: String, lowWatts: Int, highWatts: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium)
        Text(
            "$percent · $lowWatts–$highWatts W",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * Carte « Objectifs course » : gère plusieurs courses/objectifs datés dans
 * l'année (nom, date, km, D+, vitesse ou allure cible). Pour chaque objectif,
 * le bouton « Générer ma semaine » de l'onglet Semaine suit le plan
 * multi-semaines avant la course, adapté à la fois à l'objectif et à la forme
 * du moment (CTL/ATL).
 */
@Composable
private fun RaceGoalCard(
    raceGoals: List<com.velocoach.app.data.RaceGoalEntity>,
    viewModel: ProfileViewModel
) {
    var editingId by remember { mutableStateOf<Long?>(null) }
    var name by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }
    var distanceText by remember { mutableStateOf("") }
    var dPlusText by remember { mutableStateOf("") }
    var speedText by remember { mutableStateOf("") }
    var paceText by remember { mutableStateOf("") }
    var isRun by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun startEditing(goal: com.velocoach.app.data.RaceGoalEntity?) {
        editingId = goal?.id ?: 0L
        error = null
        name = goal?.name ?: ""
        dateText = goal?.let {
            java.time.LocalDate.ofEpochDay(it.raceDateEpochDay).toString()
        } ?: ""
        distanceText = goal?.distanceKm?.takeIf { d -> d > 0 }?.toString() ?: ""
        dPlusText = goal?.dPlusM?.takeIf { d -> d > 0 }?.toString() ?: ""
        speedText = goal?.targetSpeedKmh?.takeIf { v -> v > 5 }?.toString() ?: ""
        paceText = goal?.targetPaceSecPerKm?.takeIf { p -> p > 0 }?.let { p ->
            "${p / 60}:${(p % 60).toString().padStart(2, '0')}"
        } ?: ""
        isRun = goal?.sport == com.velocoach.app.domain.Sports.RUN
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Objectifs course", style = MaterialTheme.typography.titleMedium)
            Text(
                "Ajoute une ou plusieurs courses ou objectifs datés dans l'année : " +
                    "le coach construit un plan sur plusieurs semaines (foncier → " +
                    "vélocité → force → puissance → spécifique → affûtage), adapté à " +
                    "la fois à chaque objectif (km, D+, allure/vitesse) et à ta forme " +
                    "du moment (CTL/ATL). L'onglet Semaine suit le prochain objectif à venir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // ———— Liste des objectifs ————
            raceGoals.forEach { goal ->
                val weeksLeft = com.velocoach.app.domain.RacePlanGenerator.weeksToRace(
                    com.velocoach.app.domain.RacePlanGenerator.inputOf(goal),
                    java.time.LocalDate.now().toEpochDay()
                )
                val (phase, _) = com.velocoach.app.domain.RacePlanGenerator.phaseFor(
                    com.velocoach.app.domain.RacePlanGenerator.inputOf(goal),
                    java.time.LocalDate.now().toEpochDay()
                )
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        buildString {
                            append("🏁 ${goal.name}")
                            append(" — ")
                            append(
                                java.time.LocalDate.ofEpochDay(goal.raceDateEpochDay)
                                    .format(java.time.format.DateTimeFormatter.ofPattern("d MMM yyyy", java.util.Locale.FRENCH))
                            )
                            if (goal.distanceKm > 0) append(" · ${goal.distanceKm} km")
                            if (goal.dPlusM > 0) append(" · ${goal.dPlusM} m D+")
                            if (goal.sport == com.velocoach.app.domain.Sports.RIDE && goal.targetSpeedKmh > 5) {
                                append(" · cible ${goal.targetSpeedKmh} km/h")
                            }
                            if (goal.sport == com.velocoach.app.domain.Sports.RUN && goal.targetPaceSecPerKm > 0) {
                                append(" · cible ${com.velocoach.app.domain.RacePlanGenerator.formatPace(goal.targetPaceSecPerKm)}/km")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        when {
                            weeksLeft <= 0 -> "Semaine de la course — affûtage final !"
                            else -> "J-${weeksLeft * 7} · phase actuelle : ${phase.label}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { startEditing(goal) }) { Text("Modifier") }
                        TextButton(onClick = { viewModel.deleteRaceGoal(goal.id) }) { Text("Supprimer") }
                    }
                }
            }

            // ———— Formulaire (nouvel objectif ou modification) ————
            if (editingId != null) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la course / objectif") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Date (AAAA-MM-JJ)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilterChip(
                        selected = !isRun,
                        onClick = { isRun = false },
                        label = { Text("Vélo") }
                    )
                    androidx.compose.material3.FilterChip(
                        selected = isRun,
                        onClick = { isRun = true },
                        label = { Text("Course à pied") }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = distanceText,
                        onValueChange = { distanceText = it.filter { c -> c.isDigit() }.take(4) },
                        label = { Text("Distance (km)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = dPlusText,
                        onValueChange = { dPlusText = it.filter { c -> c.isDigit() }.take(5) },
                        label = { Text("D+ (m)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
                if (isRun) {
                    OutlinedTextField(
                        value = paceText,
                        onValueChange = { paceText = it },
                        label = { Text("Allure cible (min:sec/km, ex. 5:30)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                } else {
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { speedText = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(4) },
                        label = { Text("Vitesse moyenne cible (km/h)") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            val speed = speedText.replace(',', '.').toDoubleOrNull() ?: 0.0
                            val paceParts = paceText.trim().split(":")
                            val pace = if (paceParts.size == 2) {
                                (paceParts[0].toIntOrNull() ?: 0) * 60 + (paceParts[1].toIntOrNull() ?: 0)
                            } else 0
                            viewModel.saveRaceGoal(
                                id = editingId ?: 0L,
                                name = name,
                                dateText = dateText,
                                distanceKm = distanceText.toIntOrNull() ?: 0,
                                dPlusM = dPlusText.toIntOrNull() ?: 0,
                                targetSpeedKmh = speed,
                                targetPaceSecPerKm = pace,
                                sport = if (isRun) com.velocoach.app.domain.Sports.RUN
                                else com.velocoach.app.domain.Sports.RIDE
                            ) { err ->
                                if (err != null) error = err else editingId = null
                            }
                        },
                        enabled = name.isNotBlank() && dateText.isNotBlank()
                    ) {
                        Text("Enregistrer l'objectif")
                    }
                    TextButton(onClick = { editingId = null }) { Text("Annuler") }
                }
            } else {
                Button(onClick = { startEditing(null) }) {
                    Text("Ajouter un objectif")
                }
            }
        }
    }
}
