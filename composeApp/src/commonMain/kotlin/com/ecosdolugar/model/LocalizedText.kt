package com.ecosdolugar.model

import com.ecosdolugar.localization.AppLanguage

/**
 * Texto de contenido (títulos, relatos, pistas...) con una versión por idioma.
 *
 * Solo guarda las traducciones no vacías. La lectura siempre pasa por [resolve], que aplica
 * una cadena de respaldo para que la app nunca muestre huecos aunque falte una traducción.
 */
data class LocalizedText(private val values: Map<AppLanguage, String> = emptyMap()) {

    /** True cuando ningún idioma tiene texto. */
    val isBlank: Boolean get() = values.values.all { it.isBlank() }

    /** True cuando hay texto en algún idioma. */
    val isNotBlank: Boolean get() = !isBlank

    /** Texto guardado exactamente para [language]. Puede ser vacío. */
    operator fun get(language: AppLanguage): String = values[language].orEmpty()

    /**
     * Texto para mostrar en [language]. Si falta, usa [fallback] (idioma original de la ruta,
     * español por defecto) y, después, el primer idioma con texto.
     */
    fun resolve(language: AppLanguage, fallback: AppLanguage = AppLanguage.SPANISH): String {
        val chain = listOf(language, fallback) + AppLanguage.values()
        return chain.firstNotNullOfOrNull { candidate ->
            values[candidate]?.takeIf { it.isNotBlank() }
        }.orEmpty()
    }

    /** Idiomas que tienen texto no vacío. */
    val availableLanguages: Set<AppLanguage>
        get() = values.filterValues { it.isNotBlank() }.keys

    /** Copia con el texto de [language] reemplazado. Un texto vacío elimina esa traducción. */
    fun withText(language: AppLanguage, text: String): LocalizedText {
        val updated = values.toMutableMap()
        if (text.isBlank()) updated.remove(language) else updated[language] = text
        return LocalizedText(updated)
    }

    /** Mapa limpio (sin entradas vacías) para serializar. */
    fun nonBlankValues(): Map<AppLanguage, String> = values.filterValues { it.isNotBlank() }

    /** Copia con los espacios sobrantes eliminados de cada idioma. */
    fun trimmed(): LocalizedText = LocalizedText(
        values.mapValues { it.value.trim() }.filterValues { it.isNotEmpty() }
    )

    companion object {
        val EMPTY = LocalizedText()

        fun of(language: AppLanguage, text: String): LocalizedText = EMPTY.withText(language, text)

        /** Construye un texto a partir de traducciones ya conocidas. */
        fun of(translations: Map<AppLanguage, String>): LocalizedText =
            LocalizedText(translations.filterValues { it.isNotBlank() })
    }
}


