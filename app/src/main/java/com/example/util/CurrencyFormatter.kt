package com.example.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

/** Devise proposée dans les paramètres (code affiché + libellé lisible). */
data class CurrencyOption(val code: String, val label: String, val note: String)

/** Liste courte et déterministe des devises utilisables par un dossier. */
val CURRENCIES: List<CurrencyOption> = listOf(
    CurrencyOption("FCFA", "Franc CFA (XOF/XAF)", "Afrique de l'Ouest et centrale, montants exacts au franc"),
    CurrencyOption("EUR", "Euro", "Zone euro"),
    CurrencyOption("USD", "Dollar américain", "États-Unis"),
    CurrencyOption("GBP", "Livre sterling", "Royaume-Uni"),
    CurrencyOption("GHS", "Cedi ghanéen", "Ghana"),
    CurrencyOption("NGN", "Naira nigérian", "Nigéria"),
    CurrencyOption("KES", "Shilling kényan", "Kenya"),
    CurrencyOption("MAD", "Dirham marocain", "Maroc"),
    CurrencyOption("ZAR", "Rand sud-africain", "Afrique du Sud")
)

enum class AmountDisplayMode(val label: String, val description: String) {
    STANDARD("Standard (FCFA)", "Ex: 150 000 FCFA"),
    COMPACT("Abrégé (k / M)", "Ex: 150 k FCFA"),
    COMPTABLE("Comptable Précis", "Ex: 150 000,00 FCFA"),
    DISCRET("Mode Discret", "Masque les montants (•••••• FCFA)")
}

/**
 * Devise utilisée par le formateur. La valeur par défaut reste le franc CFA ;
 * l'application la synchronise avec le profil de l'église (Paramètres → Devise).
 */
object CurrencyFormatter {

    const val DEFAULT_CURRENCY_CODE = "FCFA"
    /** Conservé pour compatibilité : code historique par défaut. */
    const val CURRENCY_CODE = DEFAULT_CURRENCY_CODE

    @Volatile
    private var activeCurrencyCode: String = DEFAULT_CURRENCY_CODE

    /** Code affiché après chaque montant (ex. « FCFA », « € »). Jamais vide. */
    val currencyCode: String
        get() = activeCurrencyCode

    /** Applique la devise du profil courant. */
    fun configure(code: String?) {
        activeCurrencyCode = code?.trim()?.takeIf { it.isNotBlank() }?.take(12) ?: DEFAULT_CURRENCY_CODE
    }

    private val symbols = DecimalFormatSymbols(Locale.FRANCE).apply {
        groupingSeparator = ' '
        decimalSeparator = ','
    }

    private val standardFormat = DecimalFormat("#,##0", symbols)
    private val preciseFormat = DecimalFormat("#,##0.00", symbols)
    private val compactDecimalFormat = DecimalFormat("#,##0.#", symbols)

    fun format(
        amount: Long,
        mode: AmountDisplayMode = AmountDisplayMode.STANDARD,
        withSign: Boolean = false,
        isPositive: Boolean? = null
    ): String {
        val signPrefix = when {
            withSign && (isPositive == true || (isPositive == null && amount > 0)) -> "+"
            withSign && (isPositive == false || (isPositive == null && amount < 0)) -> "-"
            else -> ""
        }

        val absAmount = Math.abs(amount)

        val formattedNumber = when (mode) {
            AmountDisplayMode.DISCRET -> "••••••"
            AmountDisplayMode.STANDARD -> standardFormat.format(absAmount)
            AmountDisplayMode.COMPTABLE -> preciseFormat.format(absAmount.toDouble())
            AmountDisplayMode.COMPACT -> {
                when {
                    absAmount >= 1_000_000_000L -> {
                        compactDecimalFormat.format(absAmount / 1_000_000_000.0) + " Md"
                    }
                    absAmount >= 1_000_000L -> {
                        compactDecimalFormat.format(absAmount / 1_000_000.0) + " M"
                    }
                    absAmount >= 10_000L -> {
                        compactDecimalFormat.format(absAmount / 1_000.0) + " k"
                    }
                    else -> standardFormat.format(absAmount)
                }
            }
        }

        return "$signPrefix$formattedNumber $activeCurrencyCode"
    }
}
