package com.example.data.remote

import com.example.data.local.EpgProgramEntity
import org.xml.sax.Attributes
import org.xml.sax.InputSource
import org.xml.sax.helpers.DefaultHandler
import java.io.BufferedInputStream
import java.io.InputStream
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.zip.GZIPInputStream
import javax.xml.parsers.SAXParserFactory

/** Lit un guide XMLTV (compressé ou non) au fil de l'eau, sans le charger entièrement en mémoire. */
object XmltvParser {
    private const val BATCH_SIZE = 1000

    /**
     * @param channelIds identifiants XMLTV utiles, en minuscules
     * @param onBatch reçoit les programmes compris entre [from] et [to], par lots
     */
    fun parse(
        source: InputStream,
        playlistId: Long,
        channelIds: Set<String>,
        from: Long,
        to: Long,
        onBatch: (List<EpgProgramEntity>) -> Unit
    ) {
        val input = BufferedInputStream(source)
        input.mark(2)
        val isGzip = input.read() == 0x1f && input.read() == 0x8b
        input.reset()

        var batch = ArrayList<EpgProgramEntity>()
        val handler = object : DefaultHandler() {
            private var channelId: String? = null
            private var start = 0L
            private var end = 0L
            private var title = ""
            private var description = ""
            private val text = StringBuilder()

            override fun resolveEntity(publicId: String?, systemId: String?) = InputSource("".reader())

            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                text.setLength(0)
                if (qName != "programme") return
                val id = attributes.getValue("channel")?.trim()?.lowercase()
                start = parseTime(attributes.getValue("start"))
                end = parseTime(attributes.getValue("stop"))
                channelId = id?.takeIf { it in channelIds && start > 0L && end > from && start < to }
                title = ""
                description = ""
            }

            override fun characters(chars: CharArray, offset: Int, length: Int) {
                if (channelId != null) text.append(chars, offset, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                val id = channelId ?: return
                when (qName) {
                    "title" -> if (title.isEmpty()) title = text.toString().trim()
                    "desc" -> if (description.isEmpty()) description = text.toString().trim()
                    "programme" -> {
                        if (title.isNotEmpty()) {
                            batch.add(EpgProgramEntity(0, playlistId, "$playlistId|m|$id", title, description, start, end))
                        }
                        if (batch.size >= BATCH_SIZE) {
                            onBatch(batch)
                            batch = ArrayList()
                        }
                        channelId = null
                    }
                }
            }
        }
        SAXParserFactory.newInstance().newSAXParser().parse(if (isGzip) GZIPInputStream(input) else input, handler)
        if (batch.isNotEmpty()) onBatch(batch)
    }

    private val withZone = SimpleDateFormat("yyyyMMddHHmmss Z", Locale.ROOT)
    private val withoutZone = SimpleDateFormat("yyyyMMddHHmmss", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }

    @Synchronized
    private fun parseTime(value: String?): Long {
        val text = value?.trim().orEmpty()
        return try {
            when {
                text.length > 14 -> withZone.parse(text.take(14) + " " + text.substring(14).trim())?.time ?: 0L
                text.length == 14 -> withoutZone.parse(text)?.time ?: 0L
                else -> 0L
            }
        } catch (_: ParseException) {
            0L
        }
    }
}
