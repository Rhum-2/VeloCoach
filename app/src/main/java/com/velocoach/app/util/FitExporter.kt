package com.velocoach.app.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.velocoach.app.data.WorkoutWithBlocks
import java.io.File
import java.text.Normalizer

/**
 * Export d'une séance au format FIT (.fit), importable dans Garmin Connect
 * (Entraînement → Séances → Importer) ou copiable sur une montre Garmin.
 */
object FitExporter {

    fun share(
        context: Context,
        workout: WorkoutWithBlocks,
        maxHeartRate: Int = 0,
        targetMode: String = "FTP"
    ) {
        val uri = export(context, workout, maxHeartRate, targetMode)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Exporter la séance (.fit)"))
    }

    private fun export(
        context: Context,
        workout: WorkoutWithBlocks,
        maxHeartRate: Int,
        targetMode: String
    ): android.net.Uri {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val bytes = FitWorkoutEncoder.encode(
            workoutName = workout.workout.name,
            sport = workout.workout.sport,
            blocks = workout.blocks.sortedBy { it.orderIndex },
            maxHeartRate = maxHeartRate,
            targetMode = targetMode
        )
        val file = File(dir, "velocoach-${slug(workout.workout.name)}.fit")
        file.writeBytes(bytes)
        return FileProvider.getUriForFile(context, "com.velocoach.app.fileprovider", file)
    }

    /** Nom de fichier sûr : sans accents, espaces ni caractères spéciaux. */
    private fun slug(name: String): String {
        val normalized = Normalizer.normalize(name, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
        return normalized
            .replace(Regex("[^A-Za-z0-9]+"), "-")
            .trim('-')
            .lowercase()
            .take(50)
            .ifEmpty { "seance" }
    }
}
