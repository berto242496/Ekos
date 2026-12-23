package com.ecosdolugar.localization

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import ecosdolugar.composeapp.generated.resources.Res
import ecosdolugar.composeapp.generated.resources.flag_en
import ecosdolugar.composeapp.generated.resources.flag_es
import ecosdolugar.composeapp.generated.resources.flag_gl
import org.jetbrains.compose.resources.DrawableResource

enum class AppLanguage(val code: String, val displayName: String, val flag: DrawableResource) {
    SPANISH("es", "Español", Res.drawable.flag_es),
    GALICIAN("gl", "Galego", Res.drawable.flag_gl),
    ENGLISH("en", "English", Res.drawable.flag_en);

    companion object {
        fun fromLanguageTag(languageTag: String?): AppLanguage =
            when (languageTag?.substringBefore('-')?.substringBefore('_')?.lowercase()) {
                "es" -> SPANISH
                "gl" -> GALICIAN
                else -> ENGLISH
            }
    }
}

class AppLanguageController internal constructor(
    private val state: MutableState<AppLanguage>,
    private val persist: (AppLanguage) -> Unit
) {
    val current: AppLanguage
        get() = state.value

    fun select(language: AppLanguage) {
        state.value = language
        persist(language)
    }
}

@Composable
expect fun rememberAppLanguageController(): AppLanguageController
