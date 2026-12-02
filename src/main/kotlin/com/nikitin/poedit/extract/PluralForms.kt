package com.nikitin.poedit.extract

/** `Plural-Forms` header values for common languages (from the CLDR / gettext defaults). */
object PluralForms {
    private const val ONE_OTHER = "nplurals=2; plural=(n != 1);"
    private const val ZERO_ONE_OTHER = "nplurals=2; plural=(n > 1);"
    private const val NONE = "nplurals=1; plural=0;"
    private const val EAST_SLAVIC =
        "nplurals=3; plural=(n%10==1 && n%100!=11 ? 0 : n%10>=2 && n%10<=4 && (n%100<10 || n%100>=20) ? 1 : 2);"
    private const val WEST_SLAVIC = "nplurals=3; plural=(n==1) ? 0 : (n>=2 && n<=4) ? 1 : 2;"

    private val BY_LANGUAGE = mapOf(
        "en" to ONE_OTHER, "de" to ONE_OTHER, "nl" to ONE_OTHER, "sv" to ONE_OTHER, "da" to ONE_OTHER, "nb" to ONE_OTHER,
        "nn" to ONE_OTHER, "no" to ONE_OTHER, "fi" to ONE_OTHER, "et" to ONE_OTHER, "es" to ONE_OTHER, "it" to ONE_OTHER,
        "pt" to ONE_OTHER, "el" to ONE_OTHER, "hu" to ONE_OTHER, "bg" to ONE_OTHER, "he" to ONE_OTHER, "kk" to ONE_OTHER,
        "az" to ONE_OTHER, "ka" to ONE_OTHER, "hy" to ONE_OTHER, "uz" to ONE_OTHER, "tr" to ONE_OTHER,
        "fr" to ZERO_ONE_OTHER, "pt_BR" to ZERO_ONE_OTHER,
        "ja" to NONE, "zh" to NONE, "ko" to NONE, "vi" to NONE, "th" to NONE, "id" to NONE, "ms" to NONE,
        "ru" to EAST_SLAVIC, "uk" to EAST_SLAVIC, "be" to EAST_SLAVIC, "sr" to EAST_SLAVIC, "hr" to EAST_SLAVIC, "bs" to EAST_SLAVIC,
        "cs" to WEST_SLAVIC, "sk" to WEST_SLAVIC,
        "pl" to "nplurals=3; plural=(n==1 ? 0 : n%10>=2 && n%10<=4 && (n%100<10 || n%100>=20) ? 1 : 2);",
        "lt" to "nplurals=3; plural=(n%10==1 && n%100!=11 ? 0 : n%10>=2 && (n%100<10 || n%100>=20) ? 1 : 2);",
        "lv" to "nplurals=3; plural=(n%10==1 && n%100!=11 ? 0 : n != 0 ? 1 : 2);",
        "ro" to "nplurals=3; plural=(n==1 ? 0 : (n==0 || (n%100 > 0 && n%100 < 20)) ? 1 : 2);",
        "sl" to "nplurals=4; plural=(n%100==1 ? 0 : n%100==2 ? 1 : n%100==3 || n%100==4 ? 2 : 3);",
        "ar" to "nplurals=6; plural=(n==0 ? 0 : n==1 ? 1 : n==2 ? 2 : n%100>=3 && n%100<=10 ? 3 : n%100>=11 ? 4 : 5);",
    )

    fun forLanguage(language: String): String {
        val normalized = language.replace('-', '_')
        return BY_LANGUAGE[normalized] ?: BY_LANGUAGE[normalized.substringBefore('_')] ?: ONE_OTHER
    }
}
