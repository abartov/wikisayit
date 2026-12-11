package wiki.asaf.wikisayit.data.commons

import java.util.Locale

/** MediaWiki title syntax forbids these regardless of namespace/config. */
private val ILLEGAL_TITLE_CHARS = charArrayOf('#', '<', '>', '[', ']', '|', '{', '}')

/** Safe upper bound for a Commons file title (incl. extension); the hard cap is 255 bytes UTF-8. */
private const val MAX_TITLE_BYTES = 240

private const val EXTENSION = ".ogg"

private const val PREFIX = "SI"

/**
 * Builds a Commons filename per the product spec: `SI_<LID|QID>_(<iso3>)_<speaker>_<label>.ogg`
 * (e.g. `SI_L63595_(heb)_Ijon_אבא.ogg`, `SI_Q432522_(heb)_Ijon_יונתן רטוש.ogg`). The speaker is
 * [speakerName] when non-blank — someone other than the account holder is speaking, e.g. on a
 * shared account — else [username]. [isoCode] is converted to ISO 639-3 via [toIso6393].
 *
 * Note MediaWiki treats `_` and space as the same character in titles, so Commons will display
 * these names with spaces (`SI L63595 (heb) Ijon אבא.ogg`); both spellings name the same file.
 *
 * [label] and [speakerName] are sanitized for MediaWiki title syntax and, if the result would
 * exceed Commons' title length cap, [label] is truncated — the prefix, entity id, language code,
 * speaker, and extension never are, since those are what make the filename findable and attributable.
 */
fun buildCommonsFilename(
    isoCode: String,
    entityId: String,
    label: String,
    username: String,
    speakerName: String = "",
): String {
    val sanitizedSpeakerName = sanitizeTitleLabel(speakerName)
    val speaker = sanitizedSpeakerName.ifBlank { username }
    val prefix = "${PREFIX}_${entityId}_(${toIso6393(isoCode)})_${speaker}_"
    val maxLabelBytes = MAX_TITLE_BYTES - prefix.utf8Length() - EXTENSION.utf8Length()
    val sanitizedLabel = truncateToUtf8Bytes(sanitizeTitleLabel(label), maxLabelBytes.coerceAtLeast(0))
    return "$prefix$sanitizedLabel$EXTENSION"
}

/**
 * Converts a Wikimedia language code to its ISO 639-3 form for filenames: a two-letter base
 * language is mapped to its three-letter code (`he` → `heb`) and any variant subtag is kept
 * (`zh-hant` → `zho-hant`, `be-tarask` → `bel-tarask`). Codes that are already three letters, or
 * that [Locale] doesn't know, pass through unchanged.
 */
internal fun toIso6393(isoCode: String): String {
    val code = isoCode.trim().lowercase()
    val base = code.substringBefore('-')
    if (base.length != 2) return code
    val iso3 = runCatching { Locale(base).isO3Language }.getOrNull()
    if (iso3.isNullOrBlank()) return code
    return iso3 + code.removePrefix(base)
}

private fun sanitizeTitleLabel(label: String): String =
    label
        .map { if (it in ILLEGAL_TITLE_CHARS || it.isISOControl()) ' ' else it }
        .joinToString("")
        .trim()
        .replace(Regex(" {2,}"), " ")

private fun truncateToUtf8Bytes(
    text: String,
    maxBytes: Int,
): String {
    if (text.utf8Length() <= maxBytes) return text
    var end = text.length
    while (end > 0 && text.substring(0, end).utf8Length() > maxBytes) end--
    return text.substring(0, end).trimEnd()
}

private fun String.utf8Length(): Int = toByteArray(Charsets.UTF_8).size
