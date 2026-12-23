package com.ecosdolugar.model

import com.ecosdolugar.localization.AppLanguage

enum class Category(val displayName: String) {
    ALL("Todas"),
    HISTORIA("Historia"),
    LEYENDAS("Leyendas"),
    NATURALEZA("Naturaleza"),
    GASTRONOMIA("Gastronomía"),
    ARTE("Arte"),
    TRADICIONES("Tradiciones")
}

enum class Difficulty(val label: String, val detail: String) {
    FACIL("Fácil", "Paseo accesible"),
    MEDIA("Media", "Camino tradicional"),
    EXIGENTE("Exigente", "Costa o desnivel")
}

enum class TrialType(val label: String) {
    ACERTIJO("Acertijo Clásico"),
    PUZLE_RUNICO("Puzle Rúnico"),
    CIFRADO_MAGICO("Cifrado Mágico"),
    ALINEACION_SIMBOLOS("Alineación de Símbolos"),
    PUZLE_IMAGEN("Puzle de imagen"),
    ORDENAR_PALABRA("Ordenar palabra"),
    COMPLETAR_FRASE("Completar frase")
}

enum class StopAudioMode { WRITTEN, TTS, RECORDED }

enum class NarrationVoice { FEMALE, MALE }

/**
 * Campos de texto que se muestran al jugador se guardan como [LocalizedText].
 * Las respuestas escritas (enigma.answer, cipherWord, missingWord) también son multiidioma: cada
 * idioma tiene su propia palabra o frase. Las letras desordenadas se calculan al jugar.
 * correctRuneOrder no depende del idioma (son glifos).
 */
data class RuneGlyph(
    val id: String,
    val glyph: String,
    val name: LocalizedText = LocalizedText.EMPTY,
    val desc: LocalizedText = LocalizedText.EMPTY
)

data class StopTrial(
    val type: TrialType = TrialType.ACERTIJO,
    val title: LocalizedText = LocalizedText.EMPTY,
    val loreContext: LocalizedText = LocalizedText.EMPTY,
    val question: LocalizedText = LocalizedText.EMPTY,
    /** Opciones mostradas al jugador; se elige por índice, así que cada idioma tiene su propia lista. */
    val options: List<LocalizedText> = emptyList(),
    val correctOptionIndex: Int = 0,
    val runes: List<RuneGlyph> = emptyList(),
    val correctRuneOrder: List<String> = emptyList(),
    val cipherWord: LocalizedText = LocalizedText.EMPTY,
    val cipherClue: LocalizedText = LocalizedText.EMPTY,
    // For 'puzle_imagen': imagen completa que se trocea y se desordena
    val imageUrl: String = "",
    val puzzleGridSize: Int = 3,
    // For 'completar_frase': frase completa y palabra oculta en ella (por idioma)
    val sentence: LocalizedText = LocalizedText.EMPTY,
    val missingWord: LocalizedText = LocalizedText.EMPTY,
    val generalHint: LocalizedText = LocalizedText.EMPTY,
    val characterClues: Map<String, LocalizedText> = emptyMap(),
    val solutionExplanation: LocalizedText = LocalizedText.EMPTY,
    val magicalReward: LocalizedText = LocalizedText.EMPTY
)

data class FieldEnigma(
    val question: LocalizedText = LocalizedText.EMPTY,
    val hint: LocalizedText = LocalizedText.EMPTY,
    val answer: LocalizedText = LocalizedText.EMPTY
)

/** Narración de una parada en un idioma concreto: cada idioma puede tener la suya. */
data class StopNarration(
    val mode: StopAudioMode = StopAudioMode.WRITTEN,
    val voice: NarrationVoice = NarrationVoice.FEMALE,
    val recordedAudioUrl: String? = null
)

data class RouteStop(
    val id: String,
    val order: Int,
    val title: LocalizedText,
    val subtitle: LocalizedText,
    val locationName: LocalizedText,
    val story: LocalizedText,
    val historicalNote: LocalizedText,
    val enigma: FieldEnigma,
    val trial: StopTrial? = null,
    val challengeId: String? = null,
    val audioDuration: String,
    val audioNarration: LocalizedText = LocalizedText.EMPTY,
    val imageUrl: String = "",
    /** Narración por idioma. Un idioma sin entrada se reproduce como texto. */
    val narrations: Map<AppLanguage, StopNarration> = emptyMap(),
    val latitude: Double,
    val longitude: Double,
    val mapPositionX: Float, // 0f to 100f
    val mapPositionY: Float  // 0f to 100f
) {
    fun narrationFor(language: AppLanguage): StopNarration = narrations[language] ?: StopNarration()
}

data class OverviewFeature(
    val iconName: String,
    val title: LocalizedText,
    val description: LocalizedText,
    val accentTag: String
)

data class GuideAuthor(
    val id: String,
    val name: String,
    val title: String,
    val bio: String,
    val rating: Double = 4.9,
    val reviewsCount: Int = 42,
    val location: String = "Tui - Valença",
    val verified: Boolean = true,
    val routesCount: Int = 3,
    val avatarUrl: String? = null
)

data class RouteReview(
    val routeId: String,
    val routeTitle: String = "",
    val guideId: String,
    val userId: String,
    val routeRating: Int,
    val guideRating: Int,
    val comment: String,
    val createdAt: String
)

data class GuideProfileInfo(
    val userId: String,
    val displayName: String,
    val bio: String,
    val avatarUrl: String?
)

data class RouteItem(
    val id: String,
    val title: LocalizedText,
    val subtitle: LocalizedText,
    val description: LocalizedText,
    /** Idioma en el que el guía escribió la ruta; es el respaldo cuando falta una traducción. */
    val sourceLanguage: AppLanguage = AppLanguage.SPANISH,
    val location: String,
    val region: String,
    val imageUrl: String,
    val isFeatured: Boolean = false,
    val stopsCount: Int,
    val duration: String,
    val distance: String,
    val difficulty: Difficulty,
    val categories: List<Category>,
    val audioTag: String,
    val tomoRef: String,
    val price: String = "Gratis",
    val isFree: Boolean = true,
    /** Importe total de la ruta en céntimos. 0 si es gratuita. */
    val priceCents: Int = 0,
    val guide: GuideAuthor = GuideAuthor(
        id = "guia_oficial",
        name = "Arquivo Histórico da Raia",
        title = "Investigadores Territoriais do Miño",
        bio = "Especialistas na memoria oral, arquivos transfronteirizos e camiños clandestinos."
    ),
    val overviewFeatures: List<OverviewFeature>,
    val stops: List<RouteStop>,
    val status: String = "publicada",
    val startedCount: Int = 0,
    val rating: Double = 0.0,
    val reviewsCount: Int = 0,
    /** Trazado a pie que une las paradas en orden. Vacío si aún no se ha calculado. */
    val path: List<GeoPoint> = emptyList()
)

data class GeoPoint(val latitude: Double, val longitude: Double)

data class FieldNote(
    val id: String,
    val routeId: String,
    val routeTitle: String,
    val stopTitle: String? = null,
    val content: String,
    val timestamp: String
)

data class Achievement(
    val id: String,
    val title: String,
    val description: String,
    val icon: String
)

data class UserProfile(
    val name: String = "Explorador da Raia",
    val email: String = "explorador@ecosdolugar.gal",
    val isVisitor: Boolean = true,
    /** Null until a character is chosen (guides start without one). */
    val characterId: String? = null,
    /** Foto de perfil de Google; null si no hay. */
    val photoUrl: String? = null,
    val isGoogleAuthenticated: Boolean = false,
    val isGuideAccount: Boolean = false,
    val googleId: String? = null,
    val savedRouteIds: Set<String> = emptySet(),
    val visitedStopIds: Set<String> = emptySet(),
    val solvedEnigmaIds: Set<String> = emptySet(),
    val totalScore: Int = 0,
    /** Puntuación acumulada por parada (llegada + prueba + bonificación de ruta en la última parada). */
    val stopScores: Map<String, Int> = emptyMap()
) {
    /** Personaje usado para puntuar; sin elección se usa el por defecto. */
    val effectiveCharacterId: String get() = characterId ?: Scoring.CHARACTER_MEIGA
}

data class UserAchievementStatus(
    val id: String,
    val title: String,
    val description: String,
    val icon: String,
    val isUnlocked: Boolean
)
