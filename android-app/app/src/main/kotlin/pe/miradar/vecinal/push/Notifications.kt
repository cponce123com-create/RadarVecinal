package pe.miradar.vecinal.push

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.annotation.DrawableRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import pe.miradar.vecinal.MainActivity
import pe.miradar.vecinal.R

object Notifications {
    private const val PANIC_CHANNEL = "panico"
    private const val REPORTS_CHANNEL = "reportes"

    fun createChannels(context: Context) {
        val panic = NotificationChannel(
            PANIC_CHANNEL,
            "Emergencias cerca de ti",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Robos, peleas, incendios y otras alertas a 1 o 2 km"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 500, 200, 500, 200, 500)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
        val reports = NotificationChannel(
            REPORTS_CHANNEL,
            "Tus reportes",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = "Cuando sale un reporte que hiciste sin señal" }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannels(listOf(panic, reports))
    }

    fun isAllowed(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (
                Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                )

    fun panicNearby(context: Context, notice: PanicNotice, distance: Double) = show(
        context,
        id = "panico-${notice.alertId}".hashCode(),
        channel = PANIC_CHANNEL,
        icon = R.drawable.ic_siren,
        title = notice.title,
        text = notice.textFor(distance),
    )

    fun reportDelivered(context: Context, title: String) = show(
        context, title.hashCode(), REPORTS_CHANNEL, R.drawable.ic_check,
        "Tu reporte ya se envió", title,
    )

    fun reportRejected(context: Context, title: String, reason: String) = show(
        context, title.hashCode(), REPORTS_CHANNEL, R.drawable.ic_triangle_alert,
        "No se pudo enviar tu reporte", "$title. $reason",
    )

    @SuppressLint("MissingPermission") // Lo comprueba isAllowed.
    private fun show(
        context: Context,
        id: Int,
        channel: String,
        @DrawableRes icon: Int,
        title: String,
        text: String,
    ) {
        if (!isAllowed(context)) return
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(
                if (channel == PANIC_CHANNEL) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_DEFAULT,
            )
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        NotificationManagerCompat.from(context).notify(id, notification)
    }
}
