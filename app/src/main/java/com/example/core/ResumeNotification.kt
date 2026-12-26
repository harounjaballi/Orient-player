package com.example.core

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity
import com.example.R
import com.example.core.i18n.tr

/** Rappel affiché sur téléphone quand on quitte l'app au milieu d'un film ou d'un épisode. */
object ResumeNotification {
    const val EXTRA_RESUME = "resume_playback"
    private const val CHANNEL = "resume"
    private const val ID = 1

    /** Une télévision n'affiche pas les notifications : l'accueil y tient ce rôle. */
    fun isUseful(context: Context) = !context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    @SuppressLint("MissingPermission") // areNotificationsEnabled est faux sans l'autorisation.
    fun show(context: Context, title: String, remainingMinutes: Long) {
        val notifications = NotificationManagerCompat.from(context)
        if (!isUseful(context) || !notifications.areNotificationsEnabled()) return
        if (Build.VERSION.SDK_INT >= 26) {
            notifications.createNotificationChannel(NotificationChannel(CHANNEL, tr("Reprise de lecture"), NotificationManager.IMPORTANCE_LOW))
        }
        val open = Intent(context, MainActivity::class.java).putExtra(EXTRA_RESUME, true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        notifications.notify(
            ID,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_resume)
                .setContentTitle(tr("Reprendre « %1 »", title))
                .setContentText(if (remainingMinutes > 0L) tr("Reste %1 min", remainingMinutes) else tr("Continuer à regarder"))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build()
        )
    }

    fun clear(context: Context) = NotificationManagerCompat.from(context).cancel(ID)
}
