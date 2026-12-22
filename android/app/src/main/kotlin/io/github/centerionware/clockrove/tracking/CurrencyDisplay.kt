package io.github.centerionware.clockrove.tracking

import android.content.Context
import java.util.Currency
import java.util.Locale

/** Display-only currency symbol/name resolution; stored money stays in ISO codes. */
internal object CurrencyDisplay {
    fun locale(strings: Context): Locale =
        strings.resources.configuration.locales[0] ?: Locale.getDefault()

    fun symbol(
        currency: String,
        strings: Context,
        overrides: Map<String, String> = emptyMap(),
    ): String {
        overrides[currency]?.takeIf { it.isNotBlank() }?.let { return it }
        return CurrencyCatalog.symbol(currency, locale(strings))
    }

    fun name(currency: String, strings: Context): String = try {
        Currency.getInstance(currency).getDisplayName(locale(strings))
            .takeIf { it.isNotBlank() } ?: currency
    } catch (_: IllegalArgumentException) {
        currency
    }
}
