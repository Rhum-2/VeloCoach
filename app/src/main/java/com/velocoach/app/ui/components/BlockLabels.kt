package com.velocoach.app.ui.components

import com.velocoach.app.data.BlockType
import com.velocoach.app.data.WorkoutBlockEntity
import com.velocoach.app.domain.Sports

fun labelFor(type: BlockType): String = when (type) {
    BlockType.WARMUP -> "Échauffement"
    BlockType.STEADY -> "Continu"
    BlockType.INTERVAL -> "Intervalles"
    BlockType.RECOVERY -> "Récupération"
    BlockType.COOLDOWN -> "Retour au calme"
}

/**
 * Titre affiché d'un bloc, à la manière de Strava : le nom de l'exercice
 * (« Squats », « Pompes »...) quand il existe, sinon le type de bloc.
 */
fun blockTitle(block: WorkoutBlockEntity, sport: String): String {
    if (block.label.isNotBlank()) return block.label
    // Anciens blocs muscu sans nom d'exercice (avant le champ label).
    if (sport == Sports.STRENGTH && block.type == BlockType.STEADY) return "Exercice"
    return labelFor(block.type)
}
