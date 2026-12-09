package ba.dhairstudio.salonmanager.utils

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import ba.dhairstudio.salonmanager.data.model.Appointment
import ba.dhairstudio.salonmanager.data.model.MessagingChannel

enum class MessageTemplateType(val label: String) {
    PODSJETNIK("Podsjetnik za dolazak"),
    POTVRDA("Potvrda zakazanog termina"),
    PROMJENA("Obavještenje o promjeni termina"),
    OTKAZIVANJE("Obavještenje o otkazivanju"),
    ZAHVALNICA("Zahvalnica nakon posjete"),
    NAREDNA_POSJETA("Podsjetnik za narednu posjetu")
}

sealed class ChannelLaunchOutcome {
    data class Opened(val channel: MessagingChannel, val infoMessage: String) : ChannelLaunchOutcome()
    data class AppUnavailable(val channel: MessagingChannel, val fallbackMessage: String) : ChannelLaunchOutcome()
}

object SalonMessaging {

    private fun getGreetingName(fullName: String?): String {
        val trimmed = fullName?.trim().orEmpty()
        if (trimmed.isEmpty() ||
            trimmed.equals("klijent", ignoreCase = true) ||
            trimmed.equals("klijentica", ignoreCase = true)
        ) {
            return "Poštovani"
        }
        val firstName = trimmed.split(Regex("\\s+")).firstOrNull().orEmpty()
        return if (firstName.isBlank()) "Poštovani" else "Poštovana $firstName"
    }

    fun buildFormalSalonMessage(
        type: MessageTemplateType,
        customerName: String?,
        dateIso: String?,
        startTime: String?,
        serviceNames: String?,
        suggestedDate: String? = null
    ): String {
        val greeting = getGreetingName(customerName)
        val dateStr = if (!dateIso.isNullOrBlank()) SalonFormatters.formatDateDMY(dateIso) else "danas"
        val timeStr = startTime?.takeIf { it.isNotBlank() } ?: "10:00"
        val serviceStr = serviceNames?.takeIf { it.isNotBlank() } ?: "frizerske usluge"

        return when (type) {
            MessageTemplateType.PODSJETNIK -> """
                $greeting,

                Ljubazno Vas podsjećamo da imate zakazan termin u D’Hair Studio danas u $timeStr časova za uslugu $serviceStr.

                Radujemo se Vašem dolasku!

                Srdačan pozdrav,
                D’Hair Studio
            """.trimIndent()

            MessageTemplateType.POTVRDA -> """
                $greeting,

                Potvrđujemo Vaš termin u D’Hair Studio dana $dateStr. u $timeStr časova za uslugu $serviceStr.

                Radujemo se Vašem dolasku!

                Srdačan pozdrav,
                D’Hair Studio
            """.trimIndent()

            MessageTemplateType.PROMJENA -> """
                $greeting,

                Obavještavamo Vas o promjeni termina u D’Hair Studio. Vaš novi termin je dana $dateStr. u $timeStr časova za uslugu $serviceStr.

                Molimo Vas da nam javite ako Vam vrijeme odgovara.

                Srdačan pozdrav,
                D’Hair Studio
            """.trimIndent()

            MessageTemplateType.OTKAZIVANJE -> """
                $greeting,

                Obavještavamo Vas da je Vaš termin u D’Hair Studio zakazan za $dateStr. u $timeStr časova ($serviceStr) otkazan.

                Slobodno nam se javite za dogovor novog termina.

                Srdačan pozdrav,
                D’Hair Studio
            """.trimIndent()

            MessageTemplateType.ZAHVALNICA -> """
                $greeting,

                Hvala Vam što ste danas posjetili D’Hair Studio! Nadamo se da ste zadovoljni uslugom ($serviceStr) i jedva čekamo Vaš ponovni dolazak.

                Srdačan pozdrav,
                D’Hair Studio
            """.trimIndent()

            MessageTemplateType.NAREDNA_POSJETA -> {
                val suggestedPart = if (!suggestedDate.isNullOrBlank()) {
                    " (preporučeni datum oko ${SalonFormatters.formatDateDMY(suggestedDate)}.)"
                } else {
                    ""
                }
                """
                    $greeting,

                    Želimo Vas podsjetiti da je uskoro idealno vrijeme za Vašu narednu posjetu u D’Hair Studio$suggestedPart za održavanje usluge $serviceStr.

                    Javite nam se za rezervaciju termina!

                    Srdačan pozdrav,
                    D’Hair Studio
                """.trimIndent()
            }
        }
    }

    fun buildAppointmentMessage(type: MessageTemplateType, apt: Appointment): String =
        buildFormalSalonMessage(
            type = type,
            customerName = apt.customerName,
            dateIso = apt.date,
            startTime = apt.startTime,
            serviceNames = apt.effectiveServicesLabel(),
            suggestedDate = apt.nextVisitSuggestedDate
        )

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    /**
     * Opens Viber, WhatsApp, or SMS with prepared text.
     * NEVER auto-sends any message without explicit user confirmation in the external app.
     */
    fun launchMessagingChannel(
        context: Context,
        channel: MessagingChannel,
        phone: String,
        messageText: String
    ): ChannelLaunchOutcome {
        val digits = SalonFormatters.normalizePhoneDigits(phone)
        val encoded = Uri.encode(messageText)

        return when (channel) {
            MessagingChannel.VIBER -> {
                // Backup message to clipboard in case Viber version ignores draft parameter
                copyToClipboard(context, "D'Hair Studio poruka", messageText)
                val viberUri = if (digits.isNotBlank()) {
                    Uri.parse("viber://chat?number=%2B$digits&draft=$encoded")
                } else {
                    Uri.parse("viber://forward?text=$encoded")
                }
                try {
                    val intent = Intent(Intent.ACTION_VIEW, viberUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    ChannelLaunchOutcome.Opened(
                        MessagingChannel.VIBER,
                        "Otvoren Viber (tekst je i kopiran u clipboard kao rezerva). Potvrdite slanje u Viberu."
                    )
                } catch (_: ActivityNotFoundException) {
                    ChannelLaunchOutcome.AppUnavailable(
                        MessagingChannel.VIBER,
                        "Viber nije instaliran na ovom uređaju. Tekst poruke je kopiran u clipboard — možete poslati putem WhatsAppa ili SMS-a."
                    )
                }
            }

            MessagingChannel.WHATSAPP -> {
                val waUri = if (digits.isNotBlank()) {
                    Uri.parse("https://wa.me/$digits?text=$encoded")
                } else {
                    Uri.parse("https://wa.me/?text=$encoded")
                }
                try {
                    val intent = Intent(Intent.ACTION_VIEW, waUri).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    ChannelLaunchOutcome.Opened(
                        MessagingChannel.WHATSAPP,
                        "Otvoren WhatsApp sa pripremljenom porukom. Potvrdite slanje u WhatsAppu."
                    )
                } catch (_: ActivityNotFoundException) {
                    copyToClipboard(context, "D'Hair Studio poruka", messageText)
                    ChannelLaunchOutcome.AppUnavailable(
                        MessagingChannel.WHATSAPP,
                        "WhatsApp nije pronađen na ovom uređaju. Tekst poruke je kopiran u clipboard."
                    )
                }
            }

            MessagingChannel.SMS -> {
                val target = if (digits.isNotBlank()) "+$digits" else phone.replace(Regex("\\s+"), "")
                val smsUri = Uri.parse("smsto:$target")
                try {
                    val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
                        putExtra("sms_body", messageText)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    ChannelLaunchOutcome.Opened(
                        MessagingChannel.SMS,
                        "Otvorena SMS aplikacija sa pripremljenim tekstom. Potvrdite slanje."
                    )
                } catch (_: ActivityNotFoundException) {
                    copyToClipboard(context, "D'Hair Studio poruka", messageText)
                    ChannelLaunchOutcome.AppUnavailable(
                        MessagingChannel.SMS,
                        "SMS aplikacija nije dostupna na ovom uređaju. Tekst poruke je kopiran u clipboard."
                    )
                }
            }

            MessagingChannel.PRESKOCENO -> {
                ChannelLaunchOutcome.Opened(MessagingChannel.PRESKOCENO, "Slanje poruke je preskočeno.")
            }
        }
    }

    fun launchPhoneDialer(context: Context, phone: String): Boolean {
        val clean = phone.trim()
        if (clean.isEmpty()) return false
        return try {
            val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}
