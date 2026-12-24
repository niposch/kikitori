package de.niposch.immersion

/** Which language a title or description is in: by its script, or by the small words only one language has */
internal object TextLanguage {
    private val SMALL = mapOf(
        "en" to "the of and to is you that it for are with they this have what your how",
        "de" to "der die das und ist nicht ein eine mit den von zu auf für ich wir sie wie dem im",
        "es" to "el los las del que y es una con para por cómo más su al lo hay muy está",
        "fr" to "le les des et est une que pour dans pas sur avec vous nous je du au qui ce",
        "it" to "il gli di che è un per non sono con della più come nel questo ho alla dei",
        "pt" to "o os do da em um uma não que é com para mais como você ao dos isso foi",
        "nl" to "het een en van is dat niet te zijn met voor aan ook maar bij ik je wat",
        "pl" to "i w na z się nie do to jest że jak o czy dla po od co jego",
        "sv" to "och att det som en är på av för med den till inte om ett jag har",
        "tr" to "bir ve bu da de için ile çok ne ama gibi daha değil ben sen",
        "cs" to "a se v na je že to s z do pro jak ale si jsem není které",
        "id" to "yang dan di ini itu dengan untuk tidak dari dalam akan pada saya",
        "vi" to "và là của có không cho một với những được này trong người",
        "ru" to "и в не на что я с как это по но из за так вы для",
        "uk" to "і в не на що я з як це та але від за для є ви",
    ).mapValues { it.value.split(' ').toSet() }

    private fun script(language: String): (Char) -> Boolean = when (language) {
        "ja" -> { c -> c in 'ぁ'..'ヿ' }
        "zh" -> { c -> c in '一'..'鿿' }
        "ko" -> { c -> c in '가'..'힣' }
        "ar" -> { c -> c in '؀'..'ۿ' }
        "hi" -> { c -> c in 'ऀ'..'ॿ' }
        "el" -> { c -> c in 'Ͱ'..'Ͽ' }
        else -> { _ -> false }
    }

    /** The one of [languages] that [text] is in; null if nothing says so */
    fun of(text: String, languages: List<String>): String? {
        val letters = text.count(Char::isLetter)
        if (letters == 0) return null
        // Japanese before Chinese, whose characters it has too
        languages.sortedBy { if (it == "zh") 1 else 0 }.firstOrNull { language -> text.count(script(language)) > letters / 10 }?.let { return it }
        val words = text.lowercase().split(Regex("[^\\p{L}\\p{M}]+"))
        val counts = languages.associateWith { language -> words.count { it in SMALL[language].orEmpty() } }
        val best = languages.maxByOrNull { counts.getValue(it) } ?: return null
        // Not a text in yet another language, which has a few of them
        val count = counts.getValue(best)
        return best.takeIf { count >= 2 && SMALL.none { (other, small) -> other != best && words.count { it in small } > count } }
    }
}
