package com.sauravultra.displaytuner

object HinglishDictionary {

    private val hinglishMap = linkedMapOf(
        "kya" to listOf("kya / क्या", "kar", "rahe", "ho"),
        "kar" to listOf("kar / कर", "raha", "rahe", "lo"),
        "kaise" to listOf("kaise / कैसे", "ho", "hai", "hain"),
        "hai" to listOf("hai / है", "hain", "na", "kya"),
        "nahi" to listOf("nahi / नहीं", "yaar", "hai", "abhi"),
        "haan" to listOf("haan / हाँ", "bhai", "bilkul", "theek"),
        "acha" to listOf("acha / अच्छा", "theek", "hai", "ji"),
        "theek" to listOf("theek / ठीक", "hai", "hoon", "thak"),
        "bhai" to listOf("bhai / भाई", "kya", "kahan", "aaja"),
        "yaar" to listOf("yaar / यार", "kya", "chal", "mast"),
        "kahan" to listOf("kahan / कहाँ", "ho", "hai", "ja"),
        "aaj" to listOf("aaj / आज", "kal", "abhi", "sham"),
        "kal" to listOf("kal / कल", "milte", "subah", "aaj"),
        "ghar" to listOf("ghar / घर", "pe", "jaa", "aaya"),
        "mast" to listOf("mast / मस्त", "hai", "ekdum", "lag"),
        "chalo" to listOf("chalo / चलो", "nikalte", "milte", "phir"),
        "abhi" to listOf("abhi / अभी", "just", "aa", "raha"),
        "raha" to listOf("raha / रहा", "hoon", "hai", "tha"),
        "hoon" to listOf("hoon / हूँ", "main", "theek", "yaar"),
        "main" to listOf("main / मैं", "hoon", "aa", "raha"),
        "tum" to listOf("tum / तुम", "kya", "kaise", "kahan"),
        "mera" to listOf("mera / मेरा", "naam", "kaam", "ghar"),
        "tera" to listOf("tera / तेरा", "kya", "bhai", "plan"),
        "namaste" to listOf("namaste / नमस्ते", "ji", "kaise", "ho"),
        "dhanyawad" to listOf("dhanyawad / धन्यवाद", "shukriya", "ji", "bhai")
    )

    private val englishWords = listOf(
        "the", "and", "you", "that", "was", "for", "are", "with", "his", "they",
        "this", "have", "from", "one", "had", "word", "but", "not", "what", "all",
        "were", "when", "your", "can", "said", "there", "use", "each", "which", "she",
        "how", "their", "will", "other", "about", "out", "many", "then", "them", "these",
        "some", "her", "would", "make", "like", "him", "into", "time", "has", "look",
        "two", "more", "write", "see", "number", "way", "could", "people", "my", "than",
        "first", "water", "been", "call", "who", "oil", "now", "find", "long", "down",
        "day", "did", "get", "come", "made", "may", "part", "good", "hello", "thanks",
        "please", "okay", "sure", "great", "awesome", "working", "phone", "screen"
    )

    fun suggest(prefix: String, language: String): List<String> {
        val clean = prefix.trim().lowercase()
        if (clean.isEmpty()) {
            return if (language == "hinglish") {
                listOf("kya / क्या", "haan / हाँ", "theek / ठीक", "bhai / भाई")
            } else {
                listOf("I", "The", "Hello", "Thanks")
            }
        }
        if (language == "hinglish") {
            hinglishMap[clean]?.let { return it }
            val matched = hinglishMap.keys.filter { it.startsWith(clean) }.take(4)
            if (matched.isNotEmpty()) {
                return matched.map { hinglishMap[it]?.firstOrNull() ?: it }
            }
        }
        val enMatches = englishWords.filter { it.startsWith(clean) }.take(4)
        return if (enMatches.isNotEmpty()) enMatches else listOf(clean)
    }

    fun matchSwipeWord(swipedChars: String, language: String): String {
        val clean = swipedChars.lowercase()
        if (clean.length <= 1) return clean
        val pool = if (language == "hinglish") {
            hinglishMap.keys.toList() + englishWords
        } else {
            englishWords
        }
        val first = clean.first()
        val last = clean.last()
        val exact = pool.firstOrNull { it.first() == first && it.last() == last && it.length in (clean.length - 2)..(clean.length + 2) }
        if (exact != null) return exact
        val starts = pool.firstOrNull { it.first() == first && it.contains(last) }
        return starts ?: clean.take(6)
    }
}
