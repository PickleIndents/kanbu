package com.ricky.kanbu.data.anilist

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A character's page, from AniList. */
@Serializable
data class CharacterInfo(
    val aniListId: Int,
    val name: String,
    val nativeName: String? = null,
    val alternativeNames: List<String> = emptyList(),
    val imageUrl: String? = null,
    /** Short facts such as age, height and birthday, in AniList's order. */
    val facts: List<CharacterFact> = emptyList(),
    /** The description with spoilers removed, and with them shown; equal when there are none. */
    val about: String = "",
    val aboutWithSpoilers: String = "",
    val favourites: Int = 0,
    val siteUrl: String? = null,
    val appearances: List<CharacterAppearance> = emptyList(),
    val voiceActors: List<CharacterVoice> = emptyList(),
)

@Serializable
data class CharacterFact(val label: String, val value: String)

/** An anime the character is in; [malId] is null when AniList has no MyAnimeList link for it. */
@Serializable
data class CharacterAppearance(val malId: Int?, val title: String, val imageUrl: String?, val role: String, val isAdult: Boolean = false, val type: String? = null)

@Serializable
data class CharacterVoice(val name: String, val imageUrl: String?, val language: String)

// AniList's response shapes.

@Serializable
internal data class AlCharacterData(@SerialName("Character") val character: AlCharacterFull? = null)

@Serializable
internal data class AlCharacterFull(
    val id: Int = 0,
    val name: AlCharName = AlCharName(),
    val image: AlCover? = null,
    val description: String? = null,
    val gender: String? = null,
    val age: String? = null,
    val bloodType: String? = null,
    val dateOfBirth: AlFuzzyDate? = null,
    val favourites: Int? = null,
    val siteUrl: String? = null,
    val media: AlCharMedia? = null,
)

@Serializable
internal data class AlCharName(val full: String? = null, val native: String? = null, val alternative: List<String?> = emptyList())

@Serializable
data class AlFuzzyDate(val year: Int? = null, val month: Int? = null, val day: Int? = null)

@Serializable
internal data class AlCharMedia(val edges: List<AlCharMediaEdge> = emptyList())

@Serializable
internal data class AlCharMediaEdge(
    val characterRole: String? = null,
    val node: AlMedia? = null,
    val voiceActors: List<AlVoice> = emptyList(),
)

@Serializable
internal data class AlVoice(val id: Int = 0, val name: AlFullName = AlFullName(), val image: AlCover? = null, val languageV2: String? = null)

@Serializable
internal data class AlSearchCharacters(@SerialName("Page") val page: AlCharacterPage = AlCharacterPage())

@Serializable
internal data class AlCharacterPage(val characters: List<AlCharacterNameOnly> = emptyList())

@Serializable
internal data class AlCharacterNameOnly(val id: Int = 0, val name: AlCharName = AlCharName())

@Serializable
internal data class AlMediaCharacters(@SerialName("Media") val media: AlMediaCharNodes? = null)

@Serializable
internal data class AlMediaCharNodes(val characters: AlCharacterPage2 = AlCharacterPage2())

@Serializable
internal data class AlCharacterPage2(val nodes: List<AlCharacterNameOnly> = emptyList())

/** Turns AniList's character fields into [CharacterInfo]: pulls "__Label:__ value" lines out as facts and cleans the markdown. */
internal fun AlCharacterFull.toInfo(): CharacterInfo {
    val facts = mutableListOf<CharacterFact>()
    fun fact(label: String, value: String?) {
        val v = value?.trim().orEmpty()
        if (v.isNotEmpty() && facts.none { it.label.equals(label, ignoreCase = true) }) facts += CharacterFact(label, v)
    }
    fact("Gender", gender)
    fact("Age", age)
    dateOfBirth?.let { d -> formatBirthday(d)?.let { fact("Birthday", it) } }
    fact("Blood type", bloodType)

    val body = StringBuilder()
    description.orEmpty().replace("\r", "").lines().forEach { line ->
        val m = FACT_LINE.find(line.trim())
        if (m != null && m.groupValues[2].isNotBlank()) {
            // A spoiler fact stays hidden behind its own spoiler marks in the value.
            fact(cleanMarkdown(m.groupValues[1]).trim(), cleanMarkdown(m.groupValues[2].replace(SPOILER, "")))
        } else body.appendLine(line)
    }
    val raw = body.toString().trim()
    val withSpoilers = cleanMarkdown(raw.replace(SPOILER) { it.groupValues[1] })
    val noSpoilers = cleanMarkdown(raw.replace(SPOILER, "")).replace(Regex("\n{3,}"), "\n\n").trim()
    val edges = media?.edges.orEmpty()
    return CharacterInfo(
        aniListId = id,
        name = name.full.orEmpty(),
        nativeName = name.native?.takeIf { it.isNotBlank() },
        alternativeNames = name.alternative.filterNotNull().filter { it.isNotBlank() },
        imageUrl = image?.large ?: image?.medium,
        facts = facts.filter { it.value.isNotBlank() },
        about = noSpoilers,
        aboutWithSpoilers = withSpoilers.replace(Regex("\n{3,}"), "\n\n").trim(),
        favourites = favourites ?: 0,
        siteUrl = siteUrl,
        appearances = edges.mapNotNull { e ->
            val m = e.node ?: return@mapNotNull null
            CharacterAppearance(
                malId = m.idMal,
                title = m.title.english ?: m.title.romaji ?: m.title.native ?: "",
                imageUrl = m.coverImage?.large,
                role = e.characterRole?.lowercase()?.replaceFirstChar { it.uppercase() }.orEmpty(),
                isAdult = m.isAdult,
                type = formatType(m.format),
            )
        }.distinctBy { it.malId ?: it.title },
        voiceActors = edges.flatMap { it.voiceActors }.distinctBy { it.id }.map { va ->
            CharacterVoice(va.name.full.orEmpty(), va.image?.large ?: va.image?.medium, va.languageV2.orEmpty())
        },
    )
}

private val FACT_LINE = Regex("""^__([^_]{1,40}?):?__:?\s*(.*)$""")
private val SPOILER = Regex("""~!(.*?)!~""", RegexOption.DOT_MATCHES_ALL)

private val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")

private fun formatBirthday(d: AlFuzzyDate): String? {
    val month = d.month?.takeIf { it in 1..12 }?.let { MONTHS[it - 1] }
    return when {
        month != null && d.day != null && d.year != null -> "$month ${d.day}, ${d.year}"
        month != null && d.day != null -> "$month ${d.day}"
        month != null && d.year != null -> "$month ${d.year}"
        d.year != null -> d.year.toString()
        else -> null
    }
}

/** Plain text from AniList's markdown: links keep their text, emphasis marks and HTML go. */
internal fun cleanMarkdown(text: String): String = text
    .replace(Regex("""\[([^\]]*)]\([^)]*\)"""), "$1")
    .replace(Regex("""(?i)<br\s*/?>"""), "\n")
    .replace(Regex("""<[^>]+>"""), "")
    .replace(Regex("""__(.+?)__"""), "$1")
    .replace(Regex("""\*\*(.+?)\*\*"""), "$1")
    .replace(Regex("""(?<![\w])_(.+?)_(?![\w])"""), "$1")
    .replace(Regex("""(?<![\w*])\*(?!\s)(.+?)\*"""), "$1")
    // HTML entities such as &uuml; and &#039;.
    .replace(Regex("""&(#\d+|#x[0-9a-fA-F]+|[a-zA-Z]+);""")) { androidx.core.text.HtmlCompat.fromHtml(it.value, androidx.core.text.HtmlCompat.FROM_HTML_MODE_LEGACY).toString() }
    .trim()

/** Compares names regardless of order and punctuation ("Ikari, Shinji" matches "Shinji Ikari"). */
internal fun sameName(a: String, b: String): Boolean {
    fun words(s: String) = s.lowercase().split(Regex("""[\s,.\-'"]+""")).filter { it.isNotEmpty() }.sorted()
    val wa = words(a)
    return wa.isNotEmpty() && wa == words(b)
}
