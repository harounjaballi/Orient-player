package com.example.core

import com.example.core.i18n.tr
import com.example.data.local.DeviceEntity
import com.example.data.local.SubscriptionPlan
import java.net.URLEncoder

/** Rappel avant la fin de l'abonnement. [key] change à chaque étape et à chaque renouvellement : un rappel fermé ne revient pas. */
data class Renewal(val daysLeft: Int, val isTrial: Boolean, val key: String) {
    companion object {
        private const val DAY_MS = 86_400_000L
        private val STEPS = listOf(1, 3, 7)

        /** Null quand la fin est à plus de 7 jours, déjà passée, ou quand l'activation est à vie. */
        fun of(device: DeviceEntity?, now: Long): Renewal? {
            val end = device?.expirationDateMillis ?: return null
            if (end <= now || device.subscriptionPlan == SubscriptionPlan.PERMANENT.name) return null
            val days = (end - now + DAY_MS - 1) / DAY_MS
            val step = STEPS.firstOrNull { days <= it } ?: return null
            return Renewal(days.toInt(), device.subscriptionPlan == SubscriptionPlan.TRIAL.name, "$end/$step")
        }

        /** Ouvre WhatsApp avec un message déjà écrit. Le client n'a plus qu'à l'envoyer. */
        fun whatsappLink(number: String, mac: String): String =
            "https://wa.me/$number?text=" + URLEncoder.encode(tr("Bonjour, je veux renouveler Orient Player. Adresse MAC : %1", mac), "UTF-8").replace("+", "%20")
    }
}
