package app.androlive.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.androlive.AndroliveApp
import app.androlive.R
import app.androlive.sim.Creature
import app.androlive.sim.Phase
import app.androlive.sim.ReminderKind
import app.androlive.sim.Role
import app.androlive.sim.upcomingReminders
import java.time.Duration
import java.time.ZoneId
import java.util.concurrent.TimeUnit

private const val CHANNEL_ID = "rappels"
private const val WORK_NAME = "prochain-rappel"
private const val KEY_KIND = "kind"

/**
 * Un seul rappel planifié à la fois (REPLACE), pour l'instant le plus proche permis par les règles.
 * Pas d'alarme exacte : quelques minutes de décalage sont acceptables.
 */
object ReminderScheduler {
    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL_ID, "Rappels", NotificationManager.IMPORTANCE_DEFAULT)
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    /** Replanifie à partir de l'état sauvegardé. À appeler quand le joueur quitte l'écran. */
    suspend fun reschedule(context: Context) {
        val app = context.applicationContext as AndroliveApp
        val work = WorkManager.getInstance(context)
        val household = app.repository.advance(app.clock.now())
        val creature = household?.members?.get(Role.PRINCIPAL)
        if (creature == null || creature.phase == Phase.DEAD || creature.phase == Phase.EGG) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val zone = ZoneId.systemDefault()
        val settings = app.reminderSettings
        val next = ReminderPlanner.next(upcomingReminders(creature, zone, climate = household?.let(app.repository::climateOf)), settings.current(), zone, settings::sentOn)
        if (next == null) {
            work.cancelUniqueWork(WORK_NAME)
            return
        }
        val delay = Duration.between(app.clock.now(), next.at).coerceAtLeast(Duration.ZERO)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(KEY_KIND to next.kind.name))
            .build()
        work.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }
}

/** Relance la simulation, vérifie que la condition tient toujours, notifie, puis planifie le suivant. */
class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as AndroliveApp
        val kind = inputData.getString(KEY_KIND)?.let(ReminderKind::valueOf) ?: return Result.success()
        val now = app.clock.now()
        val creature = app.repository.advance(now)?.members?.get(Role.PRINCIPAL)
        if (creature != null && stillTrue(kind, creature)) {
            notify(kind, creature)
            app.repository.reminderSent(now)
            app.reminderSettings.recordSent(now.atZone(ZoneId.systemDefault()).toLocalDate())
        }
        ReminderScheduler.reschedule(applicationContext)
        return Result.success()
    }

    private fun stillTrue(kind: ReminderKind, c: Creature): Boolean = c.phase != Phase.DEAD && when (kind) {
        // Le joueur a pu passer entre-temps : on vérifie que ça urge encore.
        ReminderKind.HUNGER_URGENT -> c.needs.hunger <= 30.0
        ReminderKind.CLEAN_URGENT -> c.needs.clean <= 30.0
        ReminderKind.DISTRESS_WILL -> c.distress >= 48.0
    }

    private fun notify(kind: ReminderKind, c: Creature) {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        if (!granted) return
        val text = when (kind) {
            ReminderKind.HUNGER_URGENT -> "${c.name} a essayé de manger son reflet. Il a encore faim."
            ReminderKind.CLEAN_URGENT -> "${c.name} commence à sentir. Les mouches prennent des notes."
            ReminderKind.DISTRESS_WILL -> "${c.name} a commencé à rédiger quelque chose."
        }
        val launch = applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)
        val pending = launch?.let {
            android.app.PendingIntent.getActivity(
                applicationContext, 0, it,
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
        }
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(c.name)
            .setContentText(text)
            .setContentIntent(pending)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(applicationContext).notify(kind.ordinal, notification)
    }
}
