package io.github.centerionware.clockrove.tracking

import java.util.Locale

/** Generated CLDR currency metadata; avoids Android API-dependent currency tables. */
internal object CurrencyCatalog {
    private val digitsByCode: Map<String, Int> = mapOf(
        "ADP" to 0, "AED" to 2, "AFA" to 2, "AFN" to 2, "ALL" to 2, "AMD" to 2, "ANG" to 2, "AOA" to 2,
        "ARS" to 2, "ATS" to 2, "AUD" to 2, "AWG" to 2, "AYM" to 2, "AZM" to 2, "AZN" to 2, "BAM" to 2,
        "BBD" to 2, "BDT" to 2, "BEF" to 0, "BGL" to 2, "BGN" to 2, "BHD" to 3, "BIF" to 0, "BMD" to 2,
        "BND" to 2, "BOB" to 2, "BOV" to 2, "BRL" to 2, "BSD" to 2, "BTN" to 2, "BWP" to 2, "BYB" to 0,
        "BYN" to 2, "BYR" to 0, "BZD" to 2, "CAD" to 2, "CDF" to 2, "CHE" to 2, "CHF" to 2, "CHW" to 2,
        "CLF" to 4, "CLP" to 0, "CNH" to 2, "CNY" to 2, "COP" to 2, "COU" to 2, "CRC" to 2, "CSD" to 2,
        "CUC" to 2, "CUP" to 2, "CVE" to 2, "CYP" to 2, "CZK" to 2, "DEM" to 2, "DJF" to 0, "DKK" to 2,
        "DOP" to 2, "DZD" to 2, "EEK" to 2, "EGP" to 2, "ERN" to 2, "ESP" to 0, "ETB" to 2, "EUR" to 2,
        "FIM" to 2, "FJD" to 2, "FKP" to 2, "FRF" to 2, "GBP" to 2, "GEL" to 2, "GHC" to 2, "GHS" to 2,
        "GIP" to 2, "GMD" to 2, "GNF" to 0, "GRD" to 0, "GTQ" to 2, "GWP" to 2, "GYD" to 2, "HKD" to 2,
        "HNL" to 2, "HRK" to 2, "HTG" to 2, "HUF" to 2, "IDR" to 2, "IEP" to 2, "ILS" to 2, "INR" to 2,
        "IQD" to 3, "IRR" to 2, "ISK" to 0, "ITL" to 0, "JMD" to 2, "JOD" to 3, "JPY" to 0, "KES" to 2,
        "KGS" to 2, "KHR" to 2, "KMF" to 0, "KPW" to 2, "KRW" to 0, "KWD" to 3, "KYD" to 2, "KZT" to 2,
        "LAK" to 2, "LBP" to 2, "LKR" to 2, "LRD" to 2, "LSL" to 2, "LTL" to 2, "LUF" to 0, "LVL" to 2,
        "LYD" to 3, "MAD" to 2, "MDL" to 2, "MGA" to 2, "MGF" to 0, "MKD" to 2, "MMK" to 2, "MNT" to 2,
        "MOP" to 2, "MRO" to 2, "MRU" to 2, "MTL" to 2, "MUR" to 2, "MVR" to 2, "MWK" to 2, "MXN" to 2,
        "MXV" to 2, "MYR" to 2, "MZM" to 2, "MZN" to 2, "NAD" to 2, "NGN" to 2, "NIO" to 2, "NLG" to 2,
        "NOK" to 2, "NPR" to 2, "NZD" to 2, "OMR" to 3, "PAB" to 2, "PEN" to 2, "PGK" to 2, "PHP" to 2,
        "PKR" to 2, "PLN" to 2, "PTE" to 0, "PYG" to 0, "QAR" to 2, "ROL" to 0, "RON" to 2, "RSD" to 2,
        "RUB" to 2, "RUR" to 2, "RWF" to 0, "SAR" to 2, "SBD" to 2, "SCR" to 2, "SDD" to 2, "SDG" to 2,
        "SEK" to 2, "SGD" to 2, "SHP" to 2, "SIT" to 2, "SKK" to 2, "SLE" to 2, "SLL" to 2, "SOS" to 2,
        "SRD" to 2, "SRG" to 2, "SSP" to 2, "STD" to 2, "STN" to 2, "SVC" to 2, "SYP" to 2, "SZL" to 2,
        "THB" to 2, "TJS" to 2, "TMM" to 2, "TMT" to 2, "TND" to 3, "TOP" to 2, "TPE" to 0, "TRL" to 0,
        "TRY" to 2, "TTD" to 2, "TWD" to 2, "TZS" to 2, "UAH" to 2, "UGX" to 0, "USD" to 2, "USN" to 2,
        "USS" to 2, "UYI" to 0, "UYU" to 2, "UYW" to 4, "UZS" to 2, "VEB" to 2, "VED" to 2, "VEF" to 2,
        "VES" to 2, "VND" to 0, "VUV" to 0, "WST" to 2, "XAD" to 2, "XAF" to 0, "XCD" to 2, "XCG" to 2,
        "XOF" to 0, "XPF" to 0, "YER" to 2, "YUM" to 2, "ZAR" to 2, "ZMK" to 2, "ZMW" to 2, "ZWD" to 2,
        "ZWG" to 2, "ZWL" to 2, "ZWN" to 2, "ZWR" to 2,
    )

    private val baseSymbols: Map<String, String> = mapOf(
        "AED" to "AED", "AFN" to "؋", "ALL" to "ALL", "AMD" to "֏", "AOA" to "Kz", "ARS" to "\$",
        "AUD" to "A\$", "AWG" to "AWG", "AZN" to "₼", "BAM" to "KM", "BBD" to "\$", "BDT" to "৳",
        "BHD" to "BHD", "BIF" to "BIF", "BMD" to "\$", "BND" to "\$", "BOB" to "Bs", "BOV" to "BOV",
        "BRL" to "R\$", "BSD" to "\$", "BTN" to "BTN", "BWP" to "P", "BYN" to "BYN", "BZD" to "\$",
        "CAD" to "CA\$", "CDF" to "CDF", "CHE" to "CHE", "CHF" to "Fr.", "CHW" to "CHW", "CLF" to "CLF",
        "CLP" to "\$", "CNH" to "CNH", "CNY" to "CN¥", "COP" to "\$", "COU" to "COU", "CRC" to "₡",
        "CUP" to "\$", "CVE" to "CVE", "CZK" to "Kč", "DJF" to "DJF", "DKK" to "kr", "DOP" to "\$",
        "DZD" to "DZD", "EGP" to "E£", "ERN" to "ERN", "ETB" to "ETB", "EUR" to "€", "FJD" to "\$",
        "FKP" to "£", "GBP" to "£", "GEL" to "₾", "GHS" to "GH₵", "GIP" to "£", "GMD" to "GMD",
        "GNF" to "FG", "GTQ" to "Q", "GYD" to "\$", "HKD" to "HK\$", "HNL" to "L", "HTG" to "HTG",
        "HUF" to "Ft", "IDR" to "Rp", "ILS" to "₪", "INR" to "₹", "IQD" to "IQD", "IRR" to "IRR",
        "ISK" to "kr", "JMD" to "\$", "JOD" to "JOD", "JPY" to "¥", "KES" to "KES", "KGS" to "⃀",
        "KHR" to "៛", "KMF" to "CF", "KPW" to "₩", "KRW" to "₩", "KWD" to "KWD", "KYD" to "\$",
        "KZT" to "₸", "LAK" to "₭", "LBP" to "L£", "LKR" to "Rs", "LRD" to "\$", "LSL" to "LSL",
        "LYD" to "LYD", "MAD" to "MAD", "MDL" to "MDL", "MGA" to "Ar", "MKD" to "MKD", "MMK" to "K",
        "MNT" to "₮", "MOP" to "MOP", "MRU" to "MRU", "MUR" to "Rs", "MVR" to "MVR", "MWK" to "MWK",
        "MXN" to "MX\$", "MXV" to "MXV", "MYR" to "RM", "MZN" to "MZN", "NAD" to "\$", "NGN" to "₦",
        "NIO" to "C\$", "NOK" to "kr", "NPR" to "Rs", "NZD" to "NZ\$", "OMR" to "OMR", "PAB" to "PAB",
        "PEN" to "PEN", "PGK" to "PGK", "PHP" to "₱", "PKR" to "Rs", "PLN" to "zł", "PYG" to "₲",
        "QAR" to "QAR", "RON" to "lei", "RSD" to "RSD", "RUB" to "₽", "RWF" to "RF", "SAR" to "SAR",
        "SBD" to "\$", "SCR" to "SCR", "SDG" to "SDG", "SEK" to "kr", "SGD" to "\$", "SHP" to "£",
        "SLE" to "SLE", "SOS" to "SOS", "SRD" to "\$", "SSP" to "£", "STN" to "Db", "SYP" to "£",
        "SZL" to "SZL", "THB" to "฿", "TJS" to "TJS", "TMT" to "TMT", "TND" to "TND", "TOP" to "T\$",
        "TRY" to "₺", "TTD" to "\$", "TWD" to "NT\$", "TZS" to "TZS", "UAH" to "₴", "UGX" to "UGX",
        "USD" to "\$", "USN" to "USN", "UYI" to "UYI", "UYU" to "\$", "UYW" to "UYW", "UZS" to "UZS",
        "VED" to "VED", "VES" to "VES", "VND" to "₫", "VUV" to "VUV", "WST" to "WST", "XAD" to "XAD",
        "XAF" to "FCFA", "XCD" to "EC\$", "XCG" to "Cg.", "XOF" to "F CFA", "XPF" to "CFPF", "YER" to "YER",
        "ZAR" to "R", "ZMW" to "ZK", "ZWG" to "ZWG",
    )

    private val localeSymbols: Map<String, Map<String, String>> = mapOf(
        "af" to mapOf(
            "BYN" to "р.", "CAD" to "\$", "CHF" to "fr", "JPY" to "JP¥",
            "MXN" to "\$", "RON" to "leu",
        ),
        "am" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "ETB" to "ብር", "JPY" to "JP¥",
            "USD" to "US\$",
        ),
        "ar" to mapOf(
            "AED" to "د.إ.‏", "ARS" to "AR\$", "AUD" to "AU\$", "BBD" to "BB\$",
            "BHD" to "د.ب.‏", "BMD" to "BM\$", "BND" to "BN\$", "BSD" to "BS\$",
            "BYN" to "р.", "BZD" to "BZ\$", "CHF" to "Fr", "CLP" to "CL\$",
            "COP" to "CO\$", "CUP" to "CU\$", "DOP" to "DO\$", "DZD" to "د.ج.‏",
            "EGP" to "ج.م.‏", "FJD" to "FJ\$", "GBP" to "UK£", "GYD" to "GY\$",
            "IQD" to "د.ع.‏", "IRR" to "ر.إ.", "JMD" to "JM\$", "JOD" to "د.أ.‏",
            "JPY" to "JP¥", "KWD" to "د.ك.‏", "KYD" to "KY\$", "LBP" to "ل.ل.‏",
            "LRD" to "\$LR", "LYD" to "د.ل.‏", "MAD" to "د.م.‏", "MRU" to "أ.م.",
            "OMR" to "ر.ع.‏", "QAR" to "ر.ق.‏", "SAR" to "ر.س.‏", "SBD" to "SB\$",
            "SDG" to "ج.س.", "SRD" to "SR\$", "SYP" to "ل.س.‏", "TND" to "د.ت.‏",
            "TTD" to "TT\$", "USD" to "US\$", "UYU" to "UY\$", "YER" to "ر.ي.‏",
        ),
        "az" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "RON" to "ley", "SYP" to "S£",
            "USD" to "US\$",
        ),
        "be" to mapOf(
            "BBD" to "Bds\$", "BMD" to "BD\$", "BSD" to "B\$", "BYN" to "Br",
            "BZD" to "BZ\$", "CUP" to "\$MN", "DOP" to "RD\$", "FJD" to "FJ\$",
            "FKP" to "FK£", "GYD" to "G\$", "ISK" to "Íkr", "JMD" to "J\$",
            "KYD" to "CI\$", "LRD" to "L\$", "NAD" to "N\$", "SBD" to "SI\$",
            "SGD" to "S\$", "TTD" to "TT\$", "UYU" to "\$U",
        ),
        "bg" to mapOf(
            "AFN" to "Af", "AMD" to "AMD", "ARS" to "ARS", "AUD" to "AUD",
            "AZN" to "AZN", "BBD" to "BBD", "BDT" to "BDT", "BMD" to "BMD",
            "BND" to "BND", "BRL" to "BRL", "BSD" to "BSD", "BZD" to "BZD",
            "CAD" to "CAD", "CLP" to "CLP", "CNY" to "CNY", "COP" to "COP",
            "CRC" to "CRC", "CUP" to "CUP", "DOP" to "DOP", "FJD" to "FJD",
            "FKP" to "FKP", "GHS" to "GHS", "GIP" to "GIP", "GYD" to "GYD",
            "HKD" to "HKD", "ILS" to "ILS", "INR" to "INR", "JMD" to "JMD",
            "KHR" to "KHR", "KRW" to "KRW", "KYD" to "KYD", "KZT" to "KZT",
            "LAK" to "LAK", "LRD" to "LRD", "MNT" to "MNT", "MXN" to "MXN",
            "NAD" to "NAD", "NGN" to "NGN", "NZD" to "NZD", "PHP" to "PHP",
            "PYG" to "PYG", "RON" to "RON", "SBD" to "SBD", "SGD" to "SGD",
            "SRD" to "SRD", "SSP" to "SSP", "TRY" to "TRY", "TTD" to "TTD",
            "TWD" to "TWD", "UAH" to "UAH", "USD" to "щ.д.", "UYU" to "UYU",
            "VND" to "VND", "XCD" to "\$",
        ),
        "bn" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "USD" to "US\$",
        ),
        "ca" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "MXN" to "\$", "XCD" to "\$", "XCG" to "XCG",
        ),
        "cs" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "JPY" to "JP¥", "RON" to "L",
            "USD" to "US\$",
        ),
        "da" to mapOf(
            "AUD" to "AU\$", "BYN" to "Br.", "CAD" to "\$", "DKK" to "kr.",
            "ISK" to "kr.", "JPY" to "JP¥", "NOK" to "kr.", "RON" to "L",
            "SEK" to "kr.",
        ),
        "de" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "FKP" to "Fl£", "GHS" to "₵",
            "GNF" to "F.G.", "KMF" to "FC", "RON" to "L", "RWF" to "F.Rw",
            "SYP" to "SYP", "ZMW" to "K",
        ),
        "el" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥",
        ),
        "en-AU" to mapOf(
            "AUD" to "\$", "BDT" to "Tk", "CAD" to "\$", "CNY" to "¥",
            "CUP" to "₱", "EGP" to "£", "HKD" to "\$", "ISK" to "Kr",
            "MXN" to "\$", "NZD" to "\$", "PYG" to "Gs", "SCR" to "Rs",
            "SEK" to "Kr", "TWD" to "\$", "UYU" to "\$U", "XAF" to "XAF",
            "XCD" to "\$", "XOF" to "XOF", "XPF" to "CFP",
        ),
        "en-CA" to mapOf(
            "CAD" to "\$", "JPY" to "JP¥", "USD" to "US\$", "XCG" to "Cg",
        ),
        "en-GB" to mapOf(
            "JPY" to "JP¥", "USD" to "US\$",
        ),
        "en-IN" to mapOf(
            "JPY" to "JP¥",
        ),
        "en-SG" to mapOf(
            "JPY" to "JP¥", "USD" to "US\$",
        ),
        "en-ZA" to mapOf(
            "JPY" to "JP¥", "USD" to "US\$",
        ),
        "es" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "EGP" to "EGP", "HKD" to "\$", "MXN" to "\$", "NZD" to "\$",
            "RON" to "L", "USD" to "US\$", "XAF" to "XAF", "XCD" to "\$",
            "XOF" to "XOF",
        ),
        "es-419" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "FKP" to "FK£", "HKD" to "\$", "MXN" to "\$", "NZD" to "\$",
            "RON" to "L", "SSP" to "SD£", "SYP" to "S£", "XAF" to "XAF",
            "XCD" to "\$", "XOF" to "XOF",
        ),
        "es-US" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "MXN" to "\$", "NZD" to "\$", "XAF" to "XAF",
            "XCD" to "\$", "XOF" to "XOF",
        ),
        "et" to mapOf(
            "AUD" to "AU\$", "CHF" to "Fr",
        ),
        "eu" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "USD" to "US\$",
        ),
        "fa" to mapOf(
            "BYN" to "Br", "CAD" to "\$CA", "CHF" to "Fr.‎", "CNY" to "¥CN",
            "HKD" to "\$HK", "IRR" to "ریال", "MXN" to "\$MX", "NZD" to "\$NZ",
            "XCD" to "\$EC", "XCG" to "XCG", "XOF" to "فرانک CFA",
        ),
        "fa-AE" to mapOf(
            "BYN" to "Br", "CAD" to "\$CA", "CHF" to "Fr.‎", "CNY" to "¥CN",
            "HKD" to "\$HK", "IRR" to "ریال", "MXN" to "\$MX", "NZD" to "\$NZ",
            "XCD" to "\$EC", "XCG" to "XCG", "XOF" to "فرانک CFA",
        ),
        "fa-AF" to mapOf(
            "BYN" to "Br", "CAD" to "\$CA", "CHF" to "Fr.‎", "CNY" to "¥CN",
            "HKD" to "\$HK", "IRR" to "ریال", "MXN" to "\$MX", "NZD" to "\$NZ",
            "XCD" to "\$EC", "XCG" to "XCG", "XOF" to "فرانک CFA",
        ),
        "fa-IR" to mapOf(
            "BYN" to "Br", "CAD" to "\$CA", "CHF" to "Fr.‎", "CNY" to "¥CN",
            "HKD" to "\$HK", "IRR" to "ریال", "MXN" to "\$MX", "NZD" to "\$NZ",
            "XCD" to "\$EC", "XCG" to "XCG", "XOF" to "فرانک CFA",
        ),
        "fi" to mapOf(
            "AOA" to "AOA", "ARS" to "ARS", "AUD" to "AUD", "BAM" to "BAM",
            "BBD" to "BBD", "BDT" to "BDT", "BMD" to "BMD", "BND" to "BND",
            "BOB" to "BOB", "BRL" to "BRL", "BSD" to "BSD", "BWP" to "BWP",
            "BZD" to "BZD", "CAD" to "CAD", "CLP" to "CLP", "CNY" to "CNY",
            "COP" to "COP", "CRC" to "CRC", "CUP" to "CUP", "CZK" to "CZK",
            "DKK" to "DKK", "DOP" to "DOP", "EGP" to "EGP", "FJD" to "FJD",
            "FKP" to "FKP", "GEL" to "GEL", "GIP" to "GIP", "GNF" to "GNF",
            "GTQ" to "GTQ", "GYD" to "GYD", "HKD" to "HKD", "HNL" to "HNL",
            "HUF" to "HUF", "IDR" to "IDR", "ILS" to "ILS", "INR" to "INR",
            "ISK" to "ISK", "JMD" to "JMD", "KHR" to "KHR", "KMF" to "KMF",
            "KPW" to "KPW", "KRW" to "KRW", "KYD" to "KYD", "KZT" to "KZT",
            "LAK" to "LAK", "LBP" to "LBP", "LKR" to "LKR", "LRD" to "LRD",
            "MGA" to "MGA", "MMK" to "MMK", "MNT" to "MNT", "MUR" to "MUR",
            "MXN" to "MXN", "MYR" to "MYR", "NAD" to "NAD", "NGN" to "NGN",
            "NIO" to "NIO", "NOK" to "NOK", "NPR" to "NPR", "NZD" to "NZD",
            "PHP" to "PHP", "PKR" to "PKR", "PLN" to "PLN", "PYG" to "PYG",
            "RON" to "RON", "RWF" to "RWF", "SBD" to "SBD", "SEK" to "SEK",
            "SGD" to "SGD", "SHP" to "SHP", "SRD" to "SRD", "SSP" to "SSP",
            "STN" to "STD", "SYP" to "SYP", "THB" to "THB", "TOP" to "TOP",
            "TRY" to "TRY", "TTD" to "TTD", "TWD" to "TWD", "UAH" to "UAH",
            "UYU" to "UYU", "VND" to "VND", "XCD" to "XCD", "XPF" to "XPF",
            "ZAR" to "ZAR", "ZMW" to "ZMW",
        ),
        "fil" to mapOf(
            "BYN" to "р.",
        ),
        "fr" to mapOf(
            "ARS" to "\$AR", "AUD" to "\$AU", "BMD" to "\$BM", "BND" to "\$BN",
            "BYN" to "р.", "BZD" to "\$BZ", "CAD" to "\$CA", "CHF" to "fr.",
            "CLP" to "\$CL", "CNY" to "¥", "COP" to "\$CO", "EGP" to "£E",
            "FJD" to "\$FJ", "FKP" to "£FK", "GBP" to "£GB", "GIP" to "£GI",
            "HKD" to "\$", "KMF" to "FC", "LBP" to "£LB", "MXN" to "\$MX",
            "NAD" to "\$NA", "NIO" to "\$C", "NZD" to "\$NZ", "RON" to "L",
            "RWF" to "FR", "SBD" to "\$SB", "SGD" to "\$SG", "SRD" to "\$SR",
            "TOP" to "\$T", "TTD" to "\$TT", "USD" to "\$US", "UYU" to "\$UY",
            "WST" to "\$WS", "XCD" to "\$", "XPF" to "FCFP", "ZMW" to "Kw",
        ),
        "fr-CA" to mapOf(
            "AUD" to "\$ AU", "BYN" to "Br", "CAD" to "\$", "CHF" to "fr.",
            "EGP" to "£E", "GEL" to "GEL", "HKD" to "\$ HK", "LBP" to "£L",
            "MXN" to "\$", "NZD" to "\$ NZ", "RON" to "L", "RWF" to "FR",
            "SGD" to "\$ SG", "TOP" to "\$T", "USD" to "\$ US", "XAF" to "XAF",
            "XCD" to "\$", "XOF" to "XOF", "XPF" to "XPF",
        ),
        "gl" to mapOf(
            "BYN" to "Br", "JPY" to "JP¥", "KMF" to "FC", "MXN" to "\$MX",
            "RUB" to "руб", "XCD" to "\$", "XCG" to "ƒ",
        ),
        "gu" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "MUR" to "રૂ.", "USD" to "US\$",
        ),
        "he" to mapOf(
            "BYN" to "р", "CNY" to "‎CN¥‎",
        ),
        "hi" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "RON" to "लेई",
        ),
        "hr" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "MXN" to "\$", "NZD" to "\$", "XCD" to "\$",
            "XPF" to "XPF",
        ),
        "hu" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "MXN" to "\$", "NZD" to "\$", "XCD" to "\$",
        ),
        "hy" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥",
        ),
        "id" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "INR" to "Rs", "JPY" to "JP¥",
            "USD" to "US\$",
        ),
        "is" to mapOf(
            "AUD" to "\$", "CAD" to "\$", "DKK" to "kr.", "ISK" to "kr.",
            "JPY" to "JP¥", "MXN" to "\$", "NOK" to "kr.", "NZD" to "\$",
            "SEK" to "kr.", "XCG" to "XCG",
        ),
        "it" to mapOf(
            "BYN" to "Br", "EGP" to "£E", "HKD" to "\$", "MXN" to "\$",
            "NOK" to "NKr", "XCG" to "Cf",
        ),
        "ja" to mapOf(
            "BYN" to "р.", "CNY" to "元", "JPY" to "￥", "RON" to "レイ",
            "XCG" to "Cg",
        ),
        "ka" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CNY" to "¥", "HKD" to "\$",
            "NZD" to "\$", "USD" to "US\$",
        ),
        "kk" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "LSL" to "ЛСЛ",
        ),
        "km" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "LSL" to "ឡូទី",
        ),
        "kn" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "RON" to "ಲೀ",
        ),
        "ko" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "JPY" to "JP¥", "RON" to "L",
            "USD" to "US\$",
        ),
        "ky" to mapOf(
            "AUD" to "\$", "BMD" to "BD\$", "BSD" to "B\$", "BYN" to "р.",
            "BZD" to "BZ\$", "CAD" to "C\$", "DOP" to "RD\$", "EGP" to "LE",
            "JMD" to "J\$", "JPY" to "JP¥", "KGS" to "сом", "MXN" to "\$",
            "NZD" to "\$", "TTD" to "TT\$", "XCD" to "\$",
        ),
        "lo" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "USD" to "US\$",
        ),
        "lt" to mapOf(
            "AUD" to "\$", "BDT" to "BDT", "BYN" to "Br", "CAD" to "\$",
            "CNY" to "¥", "HKD" to "\$", "ILS" to "ILS", "INR" to "INR",
            "KHR" to "KHR", "LAK" to "LAK", "MNT" to "MNT", "MXN" to "\$",
            "NZD" to "\$", "PLN" to "zl", "PYG" to "Gs", "RUB" to "rb",
            "TWD" to "\$", "VND" to "VND", "XAF" to "XAF", "XCD" to "\$",
            "XOF" to "XOF", "XPF" to "XPF",
        ),
        "lv" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "GHS" to "GHS",
        ),
        "mk" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CNY" to "¥", "HKD" to "\$",
            "MKD" to "ден.", "NZD" to "\$", "USD" to "US\$",
        ),
        "ml" to mapOf(
            "BYN" to "р.",
        ),
        "mn" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "SEK" to "кр",
        ),
        "mr" to mapOf(
            "JPY" to "JP¥",
        ),
        "ms" to mapOf(
            "BYN" to "р.", "CAD" to "\$", "JPY" to "JP¥", "MXN" to "\$",
        ),
        "ms-MY" to mapOf(
            "BYN" to "р.", "CAD" to "\$", "JPY" to "JP¥", "MXN" to "\$",
        ),
        "my" to mapOf(
            "AWG" to "Afl", "BBD" to "Bds\$", "BSD" to "B\$", "BYN" to "р.",
            "HTG" to "G", "JPY" to "JP¥", "PAB" to "B/.", "TTD" to "TT\$",
            "USD" to "US\$",
        ),
        "nb" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "MXN" to "\$", "NZD" to "\$", "RON" to "L",
            "XAF" to "XAF", "XCD" to "\$", "XPF" to "XPF",
        ),
        "ne" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "NPR" to "नेरू", "USD" to "US\$",
        ),
        "nl" to mapOf(
            "AUD" to "AU\$", "BYN" to "Br", "CAD" to "C\$", "FJD" to "FJ\$",
            "JPY" to "JP¥", "SBD" to "SI\$", "USD" to "US\$", "XPF" to "XPF",
            "ZWG" to "ZiG",
        ),
        "pa" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "USD" to "US\$",
        ),
        "pl" to mapOf(
            "AUD" to "\$", "CAD" to "\$", "CNY" to "¥", "HKD" to "\$",
            "MXN" to "\$", "NZD" to "\$", "RON" to "lej", "XCG" to "XCG",
        ),
        "pt" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "JPY" to "JP¥", "RON" to "L",
            "USD" to "US\$",
        ),
        "pt-BR" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "JPY" to "JP¥", "RON" to "L",
            "SYP" to "S£", "USD" to "US\$",
        ),
        "pt-PT" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "JPY" to "JP¥", "RON" to "L",
            "USD" to "US\$",
        ),
        "rm" to mapOf(
            "JPY" to "JP¥",
        ),
        "ro" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "MXN" to "\$", "NZD" to "\$", "XCD" to "\$",
        ),
        "ru" to mapOf(
            "BYN" to "р.", "GEL" to "ლ", "RON" to "L", "TMT" to "ТМТ",
            "XCG" to "Cg",
        ),
        "si" to mapOf(
            "BYN" to "р.", "CHF" to "ෆ්‍රෑ.", "JPY" to "JP¥", "LKR" to "රු.",
            "USD" to "US\$", "XOF" to "සිෆ්එ",
        ),
        "sk" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "ILS" to "NIS", "NZD" to "\$", "XCG" to "Cg",
        ),
        "sl" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "MXN" to "\$",
            "NZD" to "\$", "XCD" to "\$",
        ),
        "sq" to mapOf(
            "AFN" to "AFN", "ALL" to "Lekë", "AMD" to "AMD", "AOA" to "AOA",
            "ARS" to "ARS", "AZN" to "AZN", "BAM" to "BAM", "BBD" to "BBD",
            "BDT" to "BDT", "BMD" to "BMD", "BND" to "BND", "BOB" to "BOB",
            "BRL" to "BRL", "BSD" to "BSD", "BWP" to "BWP", "BZD" to "BZD",
            "CLP" to "CLP", "COP" to "COP", "CRC" to "CRC", "CUP" to "CUP",
            "CZK" to "CZK", "DKK" to "DKK", "DOP" to "DOP", "EGP" to "EGP",
            "FJD" to "FJD", "FKP" to "FKP", "GEL" to "GEL", "GIP" to "GIP",
            "GNF" to "GNF", "GTQ" to "GTQ", "GYD" to "GYD", "HNL" to "HNL",
            "HUF" to "HUF", "IDR" to "IDR", "ISK" to "ISK", "JMD" to "JMD",
            "JPY" to "JP¥", "KHR" to "KHR", "KMF" to "KMF", "KPW" to "KPW",
            "KYD" to "KYD", "KZT" to "KZT", "LAK" to "LAK", "LBP" to "LBP",
            "LKR" to "LKR", "LRD" to "LRD", "MGA" to "MGA", "MMK" to "MMK",
            "MNT" to "MNT", "MUR" to "MUR", "MYR" to "MYR", "NAD" to "NAD",
            "NGN" to "NGN", "NIO" to "NIO", "NOK" to "NOK", "NPR" to "NPR",
            "PHP" to "PHP", "PKR" to "PKR", "PLN" to "PLN", "PYG" to "PYG",
            "RON" to "RON", "RUB" to "RUB", "RWF" to "RWF", "SBD" to "SBD",
            "SEK" to "SEK", "SGD" to "SGD", "SHP" to "SHP", "SRD" to "SRD",
            "SSP" to "SSP", "STN" to "STN", "SYP" to "SYP", "TOP" to "TOP",
            "TRY" to "TRY", "TTD" to "TTD", "UAH" to "UAH", "USD" to "US\$",
            "UYU" to "UYU", "XCG" to "ANG", "ZAR" to "ZAR", "ZMW" to "ZMW",
        ),
        "sr" to mapOf(
            "AUD" to "\$", "BAM" to "КМ", "BYN" to "р.", "GEL" to "ლ",
            "NZD" to "\$", "USD" to "US\$",
        ),
        "sv" to mapOf(
            "AUD" to "\$", "BBD" to "Bds\$", "BMD" to "BM\$", "BRL" to "BR\$",
            "BSD" to "BS\$", "BYN" to "р.", "BZD" to "BZ\$", "CNY" to "¥",
            "DKK" to "Dkr", "DOP" to "RD\$", "EGP" to "EG£", "HKD" to "\$",
            "ISK" to "Ikr", "JMD" to "JM\$", "NOK" to "Nkr", "NZD" to "\$",
            "RON" to "L", "USD" to "US\$", "XCG" to "XCG",
        ),
        "sw" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥", "KES" to "Ksh", "TZS" to "TSh",
            "USD" to "US\$",
        ),
        "ta" to mapOf(
            "BYN" to "р.",
        ),
        "te" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥",
        ),
        "th" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "USD" to "US\$",
        ),
        "tr" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "RON" to "L",
        ),
        "uk" to mapOf(
            "AUD" to "\$", "BYN" to "р.", "CAD" to "\$", "CNY" to "¥",
            "HKD" to "\$", "MXN" to "\$", "NZD" to "\$", "TWD" to "\$",
            "XCD" to "\$",
        ),
        "ur" to mapOf(
            "BYN" to "р.", "JPY" to "JP¥",
        ),
        "vi" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "USD" to "US\$",
        ),
        "zh-Hans" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "CNY" to "¥", "JPY" to "JP¥",
            "USD" to "US\$",
        ),
        "zh-Hant" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "KRW" to "￦", "RON" to "L",
            "TWD" to "\$", "USD" to "US\$",
        ),
        "zh-Hant-HK" to mapOf(
            "AUD" to "AU\$", "BYN" to "р.", "RON" to "L", "USD" to "US\$",
        ),
    )

    fun digits(code: String): Int? = digitsByCode[code]
    fun requireDigits(code: String): Int =
        digitsByCode[code] ?: throw IllegalArgumentException("INVALID_CURRENCY")
    fun valid(code: String): Boolean = code in digitsByCode

    fun symbol(code: String, locale: Locale): String {
        val tag = locale.toLanguageTag()
        val localized = localeSymbols[tag]
            ?: localeSymbols[locale.language]
        return localized?.get(code) ?: baseSymbols[code] ?: code
    }
}
