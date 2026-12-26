package com.example.core

import java.text.Normalizer

/**
 * Recherche dans les noms d'un catalogue IPTV. Ignore majuscules, accents, ponctuation et espaces oubliés,
 * accepte les mots dans n'importe quel ordre et classe les meilleurs résultats en premier.
 */
class SmartSearch(query: String) {
    private val phrase = StringBuilder().also { normalize(query, it) }.toString()
    private val words = phrase.trim().split(' ').filter { it.isNotEmpty() }
    private val compact = phrase.replace(" ", "")
    private val number = query.trim().toIntOrNull()

    // Réutilisés d'un élément à l'autre : un catalogue peut en contenir 50 000.
    private val title = StringBuilder()
    private val details = StringBuilder()

    val isEmpty: Boolean get() = words.isEmpty()

    /**
     * Éléments de [items] qui correspondent, du meilleur au moins bon ; à égalité, l'ordre de la liste est gardé.
     * [detailsOf] : bouquet, genre, acteurs… qui complètent le nom. [numberOf] : numéro de chaîne.
     */
    fun <T> find(items: List<T>, titleOf: (T) -> String, detailsOf: (T) -> List<String>, numberOf: (T) -> Int = { -1 }, checkActive: () -> Unit = {}): List<T> {
        if (isEmpty) return items
        val exact = rank(items, checkActive) { item ->
            if (number != null && numberOf(item) == number) 0 else score(titleOf(item), detailsOf, item)
        }
        // Rien trouvé : on accepte une faute de frappe.
        return exact.ifEmpty { rank(items, checkActive) { typoScore(titleOf(it)) } }
    }

    private inline fun <T> rank(items: List<T>, checkActive: () -> Unit, scoreOf: (T) -> Int): List<T> {
        val found = ArrayList<Pair<Int, T>>()
        items.forEachIndexed { index, item ->
            if (index % 1_000 == 0) checkActive()
            val score = scoreOf(item)
            if (score != NONE) found += score to item
        }
        return found.sortedBy { it.first }.map { it.second }
    }

    private fun <T> score(name: String, detailsOf: (T) -> List<String>, item: T): Int {
        normalize(name, title)
        var wordScore = 0
        var missing = false
        for (word in words) {
            val score = wordScore(title, word, allowInside = true)
            if (score == NONE) missing = true else wordScore += score
        }
        if (!missing) {
            val place = title.indexOf(phrase.trimEnd())
            val tier = when {
                title.length == phrase.length && place == 0 -> 0 // nom exact
                place == 0 && title[phrase.length - 1] == ' ' -> 1 // commence par la recherche
                place == 0 -> 2
                place > 0 -> 3 // la contient telle quelle
                else -> 4 // mots séparés ou dans un autre ordre
            }
            return tier * 100 + wordScore
        }
        // « beinsport » pour « beIN Sports ».
        if (compact.length >= 4 && title.toString().replace(" ", "").contains(compact)) return 500

        details.setLength(0)
        for (text in detailsOf(item)) if (text.isNotEmpty()) normalize(text, details, append = true)
        if (details.isEmpty()) return NONE
        wordScore = 0
        for (word in words) {
            var score = wordScore(title, word, allowInside = true)
            if (score == NONE) {
                score = wordScore(details, word, allowInside = false)
                if (score == NONE) return NONE
                score += 10
            }
            wordScore += score
        }
        return 600 + wordScore
    }

    private fun wordScore(text: StringBuilder, word: String, allowInside: Boolean): Int {
        val isNumber = word[0].isDigit()
        var place = text.indexOf(word)
        var best = NONE
        while (place >= 0) {
            val startsWord = text[place - 1] == ' '
            if (startsWord && text[place + word.length] == ' ') return 0
            // « 2 » ne cherche pas « 12 » ; « on » au milieu d'un mot est rarement voulu.
            if (startsWord) best = minOf(best, 1) else if (allowInside && !isNumber && word.length >= 3) best = minOf(best, 5)
            place = text.indexOf(word, place + 1)
        }
        return best
    }

    private fun typoScore(name: String): Int {
        normalize(name, title)
        var total = 0
        for (word in words) {
            val exact = wordScore(title, word, allowInside = true)
            if (exact != NONE) {
                total += exact
                continue
            }
            val allowed = if (word[0].isDigit() || word.length < 4) return NONE else if (word.length >= 8) 2 else 1
            var best = NONE
            var start = 1
            while (start < title.length) {
                val end = title.indexOf(" ", start)
                if (end - start >= 3) best = minOf(best, typos(word, start, end, allowed))
                start = end + 1
            }
            if (best > allowed) return NONE
            total += 10 * best
        }
        return total * 1_000 + title.length // à faute égale, le nom le plus court est le plus proche
    }

    /** Lettres à changer pour que [word] soit le début du mot de [title] entre [start] et [end], ou [NONE] au-delà de [allowed]. */
    private fun typos(word: String, start: Int, end: Int, allowed: Int): Int {
        val length = minOf(end - start, word.length + allowed)
        if (length < word.length - allowed) return NONE
        var beforePrevious = IntArray(length + 1)
        var previous = IntArray(length + 1) { it }
        var current = IntArray(length + 1)
        for (i in 1..word.length) {
            current[0] = i
            var lowest = i
            for (j in 1..length) {
                val same = word[i - 1] == title[start + j - 1]
                var cost = minOf(previous[j - 1] + if (same) 0 else 1, previous[j] + 1, current[j - 1] + 1)
                // Deux lettres inversées comptent pour une seule faute.
                if (i > 1 && j > 1 && word[i - 1] == title[start + j - 2] && word[i - 2] == title[start + j - 1]) cost = minOf(cost, beforePrevious[j - 2] + 1)
                current[j] = cost
                lowest = minOf(lowest, cost)
            }
            if (lowest > allowed) return NONE
            val reused = beforePrevious
            beforePrevious = previous
            previous = current
            current = reused
        }
        return previous.min().let { if (it > allowed) NONE else it }
    }

    companion object {
        private const val NONE = Int.MAX_VALUE
        private const val SKIP = '\u0000'

        /** Écrit [text] dans [out] sous la forme « ⎵mot⎵mot⎵ », en minuscules, sans accents ni ponctuation. */
        internal fun normalize(text: String, out: StringBuilder, append: Boolean = false) {
            if (!append) out.setLength(0)
            if (out.isEmpty()) out.append(' ')
            for (raw in text) {
                when (raw) {
                    'œ', 'Œ' -> { addLetter('o', out); addLetter('e', out) }
                    'æ', 'Æ' -> { addLetter('a', out); addLetter('e', out) }
                    '+' -> { endWord(out); out.append("plus ") }
                    else -> when (val char = fold(raw)) {
                        SKIP -> {}
                        ' ' -> endWord(out)
                        else -> addLetter(char, out)
                    }
                }
            }
            endWord(out)
        }

        private fun endWord(out: StringBuilder) {
            if (out.last() != ' ') out.append(' ')
        }

        /** « Sport1 » devient « sport 1 », pour être trouvé comme « Sport 1 ». */
        private fun addLetter(char: Char, out: StringBuilder) {
            val last = out.last()
            if (last != ' ' && last.isDigit() != char.isDigit()) out.append(' ')
            out.append(char)
        }

        private fun fold(char: Char): Char = when (val code = char.code) {
            in 0..0x7F -> when (char) {
                in 'a'..'z', in '0'..'9' -> char
                in 'A'..'Z' -> char + 32
                else -> ' '
            }
            in 0x80 until 0x300 -> LATIN[code]
            in 0x300..0x36F -> SKIP // accent écrit à part
            in 0x600..0x6FF -> foldArabic(char, code)
            in 0x1D00..0x209F -> foldByUnicode(char) // « ᴴᴰ », « ¹ »
            else -> if (char.isLetterOrDigit()) char.lowercaseChar() else ' '
        }

        private val LATIN = CharArray(0x300) { foldByUnicode(it.toChar()) }

        private fun foldByUnicode(char: Char): Char {
            val base = Normalizer.normalize(char.toString(), Normalizer.Form.NFKD).firstOrNull() ?: return ' '
            return if (base.isLetterOrDigit()) base.lowercaseChar() else ' '
        }

        private fun foldArabic(char: Char, code: Int): Char = when (char) {
            'أ', 'إ', 'آ', 'ٱ' -> 'ا'
            'ة' -> 'ه'
            'ى', 'ئ', 'ی' -> 'ي'
            'ؤ' -> 'و'
            'ک', 'گ' -> 'ك'
            'ـ' -> SKIP
            else -> when {
                code in 0x64B..0x65F || code == 0x670 -> SKIP // voyelles
                code in 0x660..0x669 -> '0' + (code - 0x660)
                char.isLetterOrDigit() -> char
                else -> ' '
            }
        }
    }
}
