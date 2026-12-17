package com.velocoach.app.ui.plan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.velocoach.app.data.BlockType
import com.velocoach.app.data.WorkoutWithBlocks
import com.velocoach.app.domain.Sports
import com.velocoach.app.domain.WeeklyPlanner
import com.velocoach.app.domain.WorkoutMath
import com.velocoach.app.domain.WorkoutTemplates
import com.velocoach.app.domain.Weeks
import com.velocoach.app.ui.components.TemplatePickerDialog

@Composable
fun PlanScreen(
    onOpenWorkout: (Long) -> Unit,
    onCreateWorkout: () -> Unit,
    viewModel: PlanViewModel = viewModel()
) {
    val weekStart by viewModel.weekStart.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val generating by viewModel.generating.collectAsStateWithLifecycle()
    val trainingStatus by viewModel.trainingStatus.collectAsStateWithLifecycle()
    val garminSync by viewModel.garminSync.collectAsStateWithLifecycle()
    val raceGoal by viewModel.raceGoal.collectAsStateWithLifecycle()
    val raceGoals by viewModel.raceGoals.collectAsStateWithLifecycle()
    val calendarStart by viewModel.calendarStart.collectAsStateWithLifecycle()
    val calendarPlan by viewModel.calendarPlan.collectAsStateWithLifecycle()
    // Profil (FTP / FC max / mode de cible) pour le choix à la génération.
    val profile by viewModel.profile.collectAsStateWithLifecycle()
    // Type de semaine recommandé par le coach selon la forme du moment (CTL/ATL).
    val weekType = remember(trainingStatus) { WeeklyPlanner.weekTypeFor(trainingStatus.shape) }
    var assignDay by remember { mutableStateOf<Long?>(null) }
    var catalogDay by remember { mutableStateOf<Long?>(null) }
    var showGenerateDialog by remember { mutableStateOf(false) }
    var showGarminDialog by remember { mutableStateOf(false) }
    // Entêtes repliables : le plan et le calendrier se déplient/replient.
    var planExpanded by remember { mutableStateOf(true) }
    var calendarExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = viewModel::previousWeek) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Semaine précédente")
            }
            Text(
                text = Weeks.weekTitle(weekStart),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = viewModel::nextWeek) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Semaine suivante")
            }
        }
        Button(
            onClick = { showGenerateDialog = true },
            enabled = !generating,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (generating) {
                CircularProgressIndicator(
                    modifier = Modifier.height(18.dp).width(18.dp),
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
            }
            Text("Générer ma semaine (2 × 15 km / jour)")
        }
        Spacer(modifier = Modifier.height(8.dp))

        // ————— Synchronisation Garmin Connect (calendrier) —————
        OutlinedButton(
            onClick = { showGarminDialog = true },
            enabled = garminSync !is GarminSyncState.InProgress,
            modifier = Modifier.fillMaxWidth()
        ) {
            when (val s = garminSync) {
                is GarminSyncState.InProgress -> {
                    CircularProgressIndicator(
                        modifier = Modifier.height(18.dp).width(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Synchronisation ${s.done}/${s.total}…")
                }
                else -> Text("Synchroniser Garmin")
            }
        }
        when (val s = garminSync) {
            is GarminSyncState.Success -> Text(
                "${s.count} séance(s) ajoutée(s) au calendrier Garmin ✓",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            is GarminSyncState.Error -> Text(
                s.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
            else -> {}
        }

        val activeGoal = raceGoal

        // Tout le contenu bas est dans la liste scrollable : plan avant course,
        // calendrier 4 semaines puis les jours de la semaine affichée.
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // ———————— Plan avant course (objectif daté) ————————
            if (activeGoal != null && activeGoal.raceDateEpochDay > 0) {
                item(key = "race-plan") {
                    RacePlanOverviewCard(
                        goal = activeGoal,
                        goals = raceGoals,
                        weekStart = weekStart,
                        onSelectGoal = viewModel::selectGoal,
                        expanded = planExpanded,
                        onToggle = { planExpanded = !planExpanded }
                    )
                }
            }

            // ———————— Calendrier défilable sur 4 semaines ————————
            item(key = "calendar") {
                CalendarCard(
                    calStart = calendarStart,
                    plan = calendarPlan,
                    raceGoal = raceGoal,
                    expanded = calendarExpanded,
                    onToggle = { calendarExpanded = !calendarExpanded },
                    onPrev = { viewModel.shiftCalendar(-1) },
                    onNext = { viewModel.shiftCalendar(1) },
                    onToday = viewModel::resetCalendar
                )
            }

            itemsIndexed((0..6).toList()) { _, index ->
                val epochDay = weekStart + index
                val sessions = plan[epochDay] ?: emptyList()
                DayCard(
                    epochDay = epochDay,
                    sessions = sessions,
                    highlight = epochDay == java.time.LocalDate.now().toEpochDay(),
                    ftp = profile?.ftpWatts ?: 0,
                    maxHeartRate = profile?.maxHeartRate ?: 0,
                    preferHr = (profile?.targetMode ?: "FTP") == "HR",
                    onOpenSession = { onOpenWorkout(it) },
                    onRemoveSession = { workoutId -> viewModel.removeEntry(epochDay, workoutId) },
                    onAddSession = { assignDay = epochDay }
                )
            }
        }
    }

    assignDay?.let { day ->
        AssignWorkoutDialog(
            workouts = workouts,
            onDismiss = { assignDay = null },
            onAssign = { workoutId ->
                viewModel.assign(day, workoutId)
                assignDay = null
            },
            onCreateWorkout = {
                assignDay = null
                onCreateWorkout()
            },
            onOpenCatalog = {
                assignDay = null
                catalogDay = day
            }
        )
    }

    // Catalogue de séances (vélo / course / muscu) : la séance créée est
    // directement assignée au jour choisi, n'importe quel jour de la semaine.
    catalogDay?.let { day ->
        TemplatePickerDialog(
            onDismiss = { catalogDay = null },
            onEmptyWorkout = null,
            onPick = { template ->
                viewModel.createAndAssign(day, template)
                catalogDay = null
            }
        )
    }

    if (showGenerateDialog) {
        // Choix des cibles demandé à chaque génération (impossible à régler
        // côté Garmin) : % FTP (watts) ou % FC max (bpm). Présélection =
        // dernier choix mémorisé dans le profil.
        val savedTargetMode = profile?.targetMode ?: "FTP"
        var targetMode by remember(showGenerateDialog, savedTargetMode) {
            mutableStateOf(savedTargetMode)
        }
        // Si un objectif de course est défini, la semaine suit le plan avant course.
        val activeGoal = raceGoal?.takeIf { it.raceDateEpochDay > 0 }
        val raceWeekPlan = if (activeGoal != null) {
            val input = remember(activeGoal) {
                com.velocoach.app.domain.RacePlanGenerator.inputOf(activeGoal)
            }
            remember(input, weekStart, trainingStatus) {
                com.velocoach.app.domain.RacePlanGenerator.generateWeek(
                    input, weekStart, trainingStatus.shape, WeeklyPlanner.WeekendMode.LONG_RIDE
                )
            }
        } else null
        AlertDialog(
            onDismissRequest = { showGenerateDialog = false },
            title = { Text("Générer la semaine") },
            text = {
                Column {
                    if (raceWeekPlan != null) {
                        Text(
                            "Plan ${raceGoal?.name} — phase ${raceWeekPlan.phase.label} (J-${(raceWeekPlan.weeksToRace * 7).coerceAtLeast(0)})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(raceWeekPlan.coachNote, style = MaterialTheme.typography.bodySmall)
                    } else {
                        Text(
                            weekType.label,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(weekType.coachNote, style = MaterialTheme.typography.bodySmall)
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Forme actuelle : " + trainingStatus.formLabel() +
                            " (" + trainingStatus.formValue() + ")\n\n" +
                            (if (raceWeekPlan != null) {
                                "Structure : lundi vélo + muscu, mardi/jeudi qualités, " +
                                    "mercredi footing, vendredi double 15 km, samedi sortie " +
                                    "longue, dimanche repos.\n\n"
                            } else {
                                "Lundi → vendredi : 2 séances de 15 km par jour, intensité " +
                                    "modulée par le coach. Choisis la séance du samedi ; le " +
                                    "dimanche reste libre (repos, muscu ou course).\n\n"
                            }) +
                            "Les jours déjà remplis ne sont pas modifiés."
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "Cibles des séances :",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = targetMode == "FTP",
                            onClick = { targetMode = "FTP" },
                            label = { Text("% FTP (watts)") }
                        )
                        FilterChip(
                            selected = targetMode == "HR",
                            onClick = { targetMode = "HR" },
                            label = { Text("% FC max (bpm)") }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        if (targetMode == "HR") {
                            "Cibles en % FC max — utilisé pour l'affichage, " +
                                "l'export .fit et la synchro Garmin (le choix est mémorisé)."
                        } else {
                            "Cibles en % FTP (watts) — utilisé pour l'affichage, " +
                                "l'export .fit et la synchro Garmin (le choix est mémorisé)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.generateWeek(weekStart, WeeklyPlanner.WeekendMode.LONG_RIDE, targetMode)
                    showGenerateDialog = false
                }) { Text("Sortie longue") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        viewModel.generateWeek(weekStart, WeeklyPlanner.WeekendMode.HOME_TRAINER, targetMode)
                        showGenerateDialog = false
                    }) { Text("Home trainer") }
                    TextButton(onClick = { showGenerateDialog = false }) { Text("Annuler") }
                }
            }
        )
    }

    // ————— Dialog : confirmation synchronisation Garmin —————
    if (showGarminDialog) {
        AlertDialog(
            onDismissRequest = { showGarminDialog = false },
            title = { Text("Synchroniser avec Garmin") },
            text = {
                Text(
                    "Chaque séance planifiée cette semaine sera créée dans ta " +
                        "bibliothèque Garmin Connect et ajoutée au calendrier à sa " +
                        "date (elle se synchronisera vers ta montre).\n\n" +
                        "Attention : si tu synchronises deux fois la même semaine, " +
                        "les séances seront créées en double."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showGarminDialog = false
                    viewModel.syncWeekToGarmin()
                }) { Text("Synchroniser") }
            },
            dismissButton = {
                TextButton(onClick = { showGarminDialog = false }) { Text("Annuler") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayCard(
    epochDay: Long,
    sessions: List<WorkoutWithBlocks>,
    highlight: Boolean,
    ftp: Int,
    maxHeartRate: Int,
    preferHr: Boolean,
    onOpenSession: (Long) -> Unit,
    onRemoveSession: (Long) -> Unit,
    onAddSession: () -> Unit
) {
    Card(
        onClick = onAddSession,
        modifier = if (highlight) {
            Modifier
                .fillMaxWidth()
                .border(2.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
        } else {
            Modifier.fillMaxWidth()
        },
        colors = if (highlight) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer
            )
        } else {
            CardDefaults.cardColors()
        }
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(56.dp)) {
                Text(
                    text = Weeks.dayLabel(epochDay),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = Weeks.dayNumber(epochDay),
                    style = MaterialTheme.typography.titleLarge
                )
                if (highlight) {
                    Text(
                        text = "Aujourd'hui",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                if (sessions.isEmpty()) {
                    Text(
                        text = "Repos",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Toucher pour planifier une séance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    sessions.forEach { session ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp)
                                    .clickable { onOpenSession(session.workout.id) }
                            ) {
                                Text(
                                    text = session.workout.name,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    text = Sports.label(session.workout.sport) + " · " +
                                        WorkoutMath.formatDuration(
                                            WorkoutMath.totalDurationSeconds(session.blocks)
                                        ),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                // Cibles des blocs de travail, dans le mode
                                // choisi (% FTP ou % FC max). Pas d'affichage
                                // pour la muscu (séries × durée déjà claires).
                                val targets = if (session.workout.sport == Sports.STRENGTH) "" else session.blocks
                                    .filter {
                                        it.type == BlockType.INTERVAL || it.type == BlockType.STEADY
                                    }
                                    .joinToString(" · ") {
                                        Sports.blockSummary(
                                            it, session.workout.sport, ftp, maxHeartRate, preferHr
                                        )
                                    }
                                if (targets.isNotBlank()) {
                                    Text(
                                        text = targets,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 2,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                            }
                            IconButton(onClick = { onRemoveSession(session.workout.id) }) {
                                Icon(Icons.Filled.Close, contentDescription = "Retirer la séance")
                            }
                        }
                    }
                    Text(
                        text = "+ Ajouter une séance",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun AssignWorkoutDialog(
    workouts: List<WorkoutWithBlocks>,
    onDismiss: () -> Unit,
    onAssign: (Long) -> Unit,
    onCreateWorkout: () -> Unit,
    onOpenCatalog: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assigner une séance") },
        text = {
            Column {
                if (workouts.isEmpty()) {
                    Text("Aucune séance dans ta bibliothèque.")
                    Spacer(modifier = Modifier.height(8.dp))
                    TextButton(onClick = onCreateWorkout) { Text("Créer une séance") }
                } else {
                    LazyColumn(modifier = Modifier.height(240.dp)) {
                        itemsIndexed(workouts, key = { _, w -> w.workout.id }) { _, workout ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(workout.workout.name, style = MaterialTheme.typography.bodyLarge)
                                    Text(
                                        text = Sports.label(workout.workout.sport) + " · " +
                                            WorkoutMath.formatDuration(
                                                WorkoutMath.totalDurationSeconds(workout.blocks)
                                            ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { onAssign(workout.workout.id) }) { Text("Choisir") }
                            }
                        }
                    }
                }
                HorizontalDivider()
                Spacer(modifier = Modifier.height(8.dp))
                TextButton(onClick = onOpenCatalog, modifier = Modifier.fillMaxWidth()) {
                    Text("+ Nouvelle séance (catalogue vélo / course / muscu)")
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

/** Emoji court par sport, pour les cellules du calendrier. */
private fun sportEmoji(sport: String): String = when (sport) {
    Sports.RUN -> "🏃"
    Sports.STRENGTH -> "💪"
    else -> "🚴"
}

private val DAY_LABELS = listOf("Lun", "Mar", "Mer", "Jeu", "Ven", "Sam", "Dim")

/**
 * Calendrier défilable sur 4 semaines : chaque semaine est une ligne
 * (lundi → dimanche) avec, par jour, le numéro du jour et les séances
 * prévues (emoji du sport). Les flèches font défiler le calendrier semaine
 * par semaine ; « Aujourd'hui » recentre sur la semaine courante. Les
 * semaines couvertes par un plan avant course affichent leur phase.
 */
@Composable
private fun CalendarCard(
    calStart: Long,
    plan: Map<Long, List<WorkoutWithBlocks>>,
    raceGoal: com.velocoach.app.data.RaceGoalEntity?,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit
) {
    val today = remember { java.time.LocalDate.now().toEpochDay() }
    val activeGoal = raceGoal?.takeIf { it.raceDateEpochDay > 0 }
    val raceInput = if (activeGoal != null) {
        remember(activeGoal) { com.velocoach.app.domain.RacePlanGenerator.inputOf(activeGoal) }
    } else null

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            // ———— En-tête repliable ————
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() }
            ) {
                Text(
                    "📅 Calendrier (4 semaines)",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Replier" else "Déplier"
                )
            }
            if (!expanded) return@Column
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPrev) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "4 semaines précédentes")
                }
                Text(
                    "Défilement",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onNext) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "4 semaines suivantes")
                }
            }
            if (calStart != com.velocoach.app.domain.Weeks.currentWeekStart()) {
                TextButton(onClick = onToday) { Text("Aujourd'hui") }
            }

            // ———— Jours de la semaine ————
            Row(modifier = Modifier.fillMaxWidth()) {
                DAY_LABELS.forEach { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }

            // ———— 4 semaines ————
            (0..3).forEach { weekIndex ->
                val weekStart = calStart + weekIndex * 7
                val phaseLabel = raceInput
                    ?.takeIf { weekStart <= it.raceEpochDay + 6 }
                    ?.let { input ->
                        com.velocoach.app.domain.RacePlanGenerator.phaseFor(input, weekStart).first.label
                    }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            java.time.LocalDate.ofEpochDay(weekStart)
                                .format(java.time.format.DateTimeFormatter.ofPattern("'S.' w", java.util.Locale.FRENCH)),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (phaseLabel != null) {
                            Text(
                                phaseLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        (0..6).forEach { dayOffset ->
                            val epochDay = weekStart + dayOffset
                            val sessions = plan[epochDay].orEmpty()
                            val isToday = epochDay == today
                            val isRaceDay = raceInput?.raceEpochDay == epochDay
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 1.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    java.time.LocalDate.ofEpochDay(epochDay).dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when {
                                        isRaceDay -> MaterialTheme.colorScheme.primary
                                        isToday -> MaterialTheme.colorScheme.onPrimary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    },
                                    modifier = Modifier
                                        .then(
                                            if (isToday) {
                                                Modifier.background(
                                                    MaterialTheme.colorScheme.primary,
                                                    CircleShape
                                                )
                                            } else Modifier
                                        )
                                        .padding(horizontal = 4.dp)
                                )
                                if (isRaceDay) {
                                    Text("🏁", style = MaterialTheme.typography.labelSmall)
                                } else if (sessions.isNotEmpty()) {
                                    val bySport = sessions.groupBy { it.workout.sport }
                                    val emojis = bySport.entries.joinToString("") { (sport, list) ->
                                        if (list.size > 1) "${list.size}${sportEmoji(sport)}" else sportEmoji(sport)
                                    }
                                    Text(
                                        emojis,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                } else {
                                    Text("·", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            Text(
                "🚴 vélo · 🏃 course · 💪 muscu · 🏁 course J — utilise les flèches pour faire défiler",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Carte « 🏁 Plan avant course » : résumé de l'objectif, sélecteur quand
 * plusieurs objectifs existent, et vue des semaines restantes avec leur phase.
 */
@Composable
private fun RacePlanOverviewCard(
    goal: com.velocoach.app.data.RaceGoalEntity,
    goals: List<com.velocoach.app.data.RaceGoalEntity>,
    weekStart: Long,
    onSelectGoal: (Long) -> Unit,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val input = remember(goal) { com.velocoach.app.domain.RacePlanGenerator.inputOf(goal) }
    val overview = remember(input, weekStart) {
        com.velocoach.app.domain.RacePlanGenerator.overview(input, weekStart)
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggle() }
            ) {
                Text(
                    "🏁 Plan avant course — ${goal.name}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (expanded) "Replier" else "Déplier"
                )
            }
            if (!expanded) return@Column
            // Sélecteur d'objectif quand plusieurs sont définis.
            if (goals.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    goals.forEach { g ->
                        androidx.compose.material3.FilterChip(
                            selected = goal.id == g.id,
                            onClick = { onSelectGoal(g.id) },
                            label = { Text(g.name) }
                        )
                    }
                }
            }
            Text(
                buildString {
                    if (goal.distanceKm > 0) append("${goal.distanceKm} km")
                    if (goal.dPlusM > 0) append(" · ${goal.dPlusM} m D+")
                    if (goal.sport == Sports.RIDE && goal.targetSpeedKmh > 5) {
                        append(" · cible ${goal.targetSpeedKmh} km/h")
                    }
                    if (goal.sport == Sports.RUN && goal.targetPaceSecPerKm > 0) {
                        append(" · cible ${com.velocoach.app.domain.RacePlanGenerator.formatPace(goal.targetPaceSecPerKm)}/km")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            overview.forEach { week ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        java.time.LocalDate.ofEpochDay(week.startEpochDay)
                            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM", java.util.Locale.FRENCH))
                            + (if (week.isRaceWeek) " 🏁" else ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (week.isRaceWeek) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        week.phase.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (week.isRaceWeek) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                "Chaque semaine générée reste adaptée à ta forme du moment : " +
                    "si la forme est négative, les intensités du plan sont " +
                    "remplacées par de l'endurance.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
