package com.ecosdolugar.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ecosdolugar.localization.AppLanguage
import com.ecosdolugar.localization.StopEditorStrings
import com.ecosdolugar.model.FieldEnigma
import com.ecosdolugar.model.LocalizedText
import com.ecosdolugar.model.NarrationVoice
import com.ecosdolugar.model.RouteStop
import com.ecosdolugar.model.StopAudioMode
import com.ecosdolugar.model.StopNarration

import com.ecosdolugar.model.StopTrial
import com.ecosdolugar.model.TrialType

/** Inserta [text] en [language] conservando las traducciones que ya tenga [this]. */
internal fun LocalizedText?.updatedIn(language: AppLanguage, text: String): LocalizedText =
    (this ?: LocalizedText.EMPTY).withText(language, text)

internal data class StopDraft(
    val title: String,
    val location: String,
    val story: String,
    val latitude: Double,
    val longitude: Double,
    val imageUrl: String,
    val audioMode: StopAudioMode,
    val narrationVoice: NarrationVoice,
    val recordedAudioUrl: String?,
    val trialType: TrialType,
    val question: String,
    val hint: String,
    val answer: String,
    val wrongAnswers: List<String>,
    val puzzleImageUrl: String,
    val puzzleGridSize: Int,
    val word: String,
    val statement: String = "",
    val sentence: String,
    val missingWord: String,
    val source: RouteStop? = null,
    /** Parada previa (sin editar) cuyas traducciones a otros idiomas se conservan al guardar. */
    val base: RouteStop? = null
) {
    companion object {
        /** Carga los textos del idioma [language]; las demás traducciones se conservan en [base]. */
        fun fromRouteStop(stop: RouteStop, strings: StopEditorStrings, language: AppLanguage): StopDraft {
            val trial = stop.trial
            val optionTexts = trial?.options.orEmpty().map { it[language] }
            return StopDraft(
                title = stop.title[language],
                location = stop.locationName[language],
                story = stop.story[language],
                latitude = stop.latitude,
                longitude = stop.longitude,
                imageUrl = stop.imageUrl,
                audioMode = stop.narrationFor(language).mode,
                narrationVoice = stop.narrationFor(language).voice,
                recordedAudioUrl = stop.narrationFor(language).recordedAudioUrl,
                trialType = trial?.type ?: TrialType.ACERTIJO,
                question = trial?.question?.get(language)?.takeIf { it.isNotBlank() }
                    ?: stop.enigma.question[language],
                hint = trial?.generalHint?.get(language)?.takeIf { it.isNotBlank() }
                    ?: stop.enigma.hint[language],
                answer = optionTexts.getOrNull(trial?.correctOptionIndex ?: -1) ?: stop.enigma.answer[language],
                wrongAnswers = optionTexts
                    .filterIndexed { index, _ -> index != trial?.correctOptionIndex }
                    .takeIf { it.isNotEmpty() }
                    ?: listOf(strings.defaultWrongAnswer),
                puzzleImageUrl = trial?.imageUrl.orEmpty(),
                puzzleGridSize = trial?.puzzleGridSize ?: 3,
                word = trial?.cipherWord?.get(language).orEmpty(),
                statement = trial?.takeIf { it.type == TrialType.ORDENAR_PALABRA }?.question?.get(language).orEmpty(),
                sentence = trial?.sentence?.get(language).orEmpty(),
                missingWord = trial?.missingWord?.get(language).orEmpty(),
                source = stop,
                base = stop
            )
        }
    }
}

/** Formulario de una nueva parada. Se reinicia tras añadirla. */
internal class StopFormState {
    var title by mutableStateOf("")
    var location by mutableStateOf("")
    var story by mutableStateOf("")
    var imageUrl by mutableStateOf("")
    var audioMode by mutableStateOf(StopAudioMode.WRITTEN)
    var narrationVoice by mutableStateOf(NarrationVoice.FEMALE)
    var recordedAudioUrl by mutableStateOf<String?>(null)
    var latitude by mutableStateOf("")
    var longitude by mutableStateOf("")
    var trialType by mutableStateOf(TrialType.ACERTIJO)
    var question by mutableStateOf("")
    var hint by mutableStateOf("")
    var answer by mutableStateOf("")
    val wrongAnswers = mutableStateListOf("")
    var puzzleImageUrl by mutableStateOf("")
    var puzzleGridSize by mutableStateOf(3)
    var word by mutableStateOf("")
    var statement by mutableStateOf("")
    var sentence by mutableStateOf("")
    var missingWord by mutableStateOf("")
    /** Parada cargada para editar; sus traducciones a otros idiomas se conservan al guardar. */
    var base: RouteStop? = null

    fun validate(strings: StopEditorStrings): String? {
        val lat = latitude.toDoubleOrNull()
        val lng = longitude.toDoubleOrNull()
        val common = when {
            title.isBlank() -> strings.stopNameRequired
            location.isBlank() -> strings.stopLocationRequired
            lat == null || lat !in -90.0..90.0 -> strings.latitudeRange
            lng == null || lng !in -180.0..180.0 -> strings.longitudeRange
            audioMode == StopAudioMode.TTS && story.isBlank() -> strings.storyRequiredForTts
            audioMode == StopAudioMode.RECORDED && recordedAudioUrl == null -> strings.recordingRequired
            else -> null
        }
        if (common != null) return common
        return when (trialType) {
            TrialType.ACERTIJO -> when {
                question.isBlank() -> strings.riddleRequired
                answer.isBlank() || wrongAnswers.any { it.isBlank() } -> strings.answersIncomplete
                (listOf(answer) + wrongAnswers).map { it.trim() }.distinct().size != wrongAnswers.size + 1 ->
                    strings.answersMustDiffer
                else -> null
            }
            TrialType.PUZLE_IMAGEN -> when {
                puzzleImageUrl.isBlank() -> strings.puzzleImageRequired
                else -> null
            }
            TrialType.ORDENAR_PALABRA -> {
                val cleanWord = word.trim()
                when {
                    statement.isBlank() -> strings.wordStatementRequired
                    cleanWord.length !in 4..12 || !cleanWord.all { it.isLetter() } -> strings.wordLengthInvalid
                    cleanWord.toSet().size < 2 -> strings.wordNeedsTwoLetters
                    else -> null
                }
            }
            TrialType.COMPLETAR_FRASE -> {
                val cleanSentence = sentence.trim()
                val cleanWord = missingWord.trim()
                when {
                    cleanSentence.isBlank() -> strings.sentenceRequired
                    cleanWord.isBlank() -> strings.missingWordRequired
                    !Regex("(?iu)(?<!\\p{L})${Regex.escape(cleanWord)}(?!\\p{L})").containsMatchIn(cleanSentence) ->
                        strings.missingWordNotInSentence
                    else -> null
                }
            }
            else -> null
        }
    }

    fun toDraft(): StopDraft = StopDraft(
        title = title.trim(),
        location = location.trim(),
        story = story.trim(),
        latitude = latitude.toDouble(),
        longitude = longitude.toDouble(),
        imageUrl = imageUrl.trim(),
        audioMode = audioMode,
        narrationVoice = narrationVoice,
        recordedAudioUrl = recordedAudioUrl,
        trialType = trialType,
        question = question.trim(),
        hint = hint.trim(),
        answer = answer.trim(),
        wrongAnswers = wrongAnswers.map(String::trim),
        puzzleImageUrl = puzzleImageUrl.trim(),
        puzzleGridSize = puzzleGridSize,
        word = word.trim(),
        statement = statement.trim(),
        sentence = sentence.trim(),
        missingWord = missingWord.trim(),
        base = base
    )

    fun loadFrom(draft: StopDraft) {
        base = draft.source ?: draft.base
        title = draft.title
        location = draft.location
        story = draft.story
        imageUrl = draft.imageUrl
        audioMode = draft.audioMode
        narrationVoice = draft.narrationVoice
        recordedAudioUrl = draft.recordedAudioUrl
        latitude = draft.latitude.toString()
        longitude = draft.longitude.toString()
        trialType = draft.trialType
        question = draft.question
        hint = draft.hint
        answer = draft.answer
        wrongAnswers.clear()
        wrongAnswers += draft.wrongAnswers.ifEmpty { listOf("") }
        puzzleImageUrl = draft.puzzleImageUrl
        puzzleGridSize = draft.puzzleGridSize
        word = draft.word
        statement = draft.statement
        sentence = draft.sentence
        missingWord = draft.missingWord
    }

    fun reset() {
        base = null
        title = ""
        location = ""
        story = ""
        imageUrl = ""
        audioMode = StopAudioMode.WRITTEN
        narrationVoice = NarrationVoice.FEMALE
        recordedAudioUrl = null
        latitude = ""
        longitude = ""
        trialType = TrialType.ACERTIJO
        question = ""
        hint = ""
        answer = ""
        wrongAnswers.clear()
        wrongAnswers += ""
        puzzleImageUrl = ""
        puzzleGridSize = 3
        word = ""
        statement = ""
        sentence = ""
        missingWord = ""
    }
}

/** Reordena las letras garantizando que no quede igual a la palabra original. */
internal fun scrambleLetters(word: String): List<String> {
    val letters = word.map(Char::toString)
    repeat(30) {
        val shuffled = letters.shuffled()
        if (shuffled.joinToString("") != word) return shuffled
    }
    return letters.reversed()
}

/**
 * Convierte el borrador en parada. Los textos se guardan en [language]; las traducciones
 * existentes a otros idiomas (de [base] o [source]) se conservan.
 */
internal fun StopDraft.toRouteStop(
    index: Int,
    routeId: String,
    strings: StopEditorStrings,
    language: AppLanguage
): RouteStop {
    val mapX = (20 + index * 15).coerceAtMost(85).toFloat()
    val mapY = (30 + index * 12).coerceAtMost(85).toFloat()
    val existing = source
    if (existing != null) {
        // Las paradas existentes conservan su prueba original (también tipos no editables aquí),
        // pero la narración del idioma actual sí se actualiza y el resto de idiomas se conserva.
        return existing.copy(
            order = index + 1,
            mapPositionX = mapX,
            mapPositionY = mapY,
            narrations = existing.narrations + (
                language to StopNarration(mode = audioMode, voice = narrationVoice, recordedAudioUrl = recordedAudioUrl)
            )
        )
    }
    val previous = base
    val previousTrial = previous?.trial
    val previousOptions = previousTrial?.options.orEmpty()
    val trial = when (trialType) {
        TrialType.ACERTIJO -> StopTrial(
            type = TrialType.ACERTIJO,
            title = previousTrial?.title.updatedIn(language, strings.enigmaTitle(title)),
            loreContext = previousTrial?.loreContext.updatedIn(language, story),
            question = previousTrial?.question.updatedIn(language, question),
            options = (listOf(answer) + wrongAnswers).mapIndexed { index, text ->
                previousOptions.getOrNull(index).updatedIn(language, text)
            },
            correctOptionIndex = 0,
            generalHint = previousTrial?.generalHint.updatedIn(language, hint),
            solutionExplanation = previousTrial?.solutionExplanation.updatedIn(language, answer),
            magicalReward = previousTrial?.magicalReward.updatedIn(language, strings.magicalReward)
        )
        TrialType.PUZLE_IMAGEN -> StopTrial(
            type = TrialType.PUZLE_IMAGEN,
            title = previousTrial?.title.updatedIn(language, strings.puzzleTitle(title)),
            loreContext = previousTrial?.loreContext.updatedIn(language, story),
            question = previousTrial?.question.updatedIn(language, strings.puzzleQuestion),
            imageUrl = puzzleImageUrl,
            puzzleGridSize = puzzleGridSize,
            generalHint = LocalizedText.EMPTY,
            solutionExplanation = previousTrial?.solutionExplanation.updatedIn(language, strings.puzzleSolutionNote),
            magicalReward = previousTrial?.magicalReward.updatedIn(language, strings.magicalReward)
        )
        TrialType.ORDENAR_PALABRA -> StopTrial(
            type = TrialType.ORDENAR_PALABRA,
            title = previousTrial?.title.updatedIn(language, strings.wordTitle(title)),
            loreContext = previousTrial?.loreContext.updatedIn(language, story),
            question = previousTrial?.question.updatedIn(language, statement.ifBlank { strings.wordQuestion }),
            cipherWord = previousTrial?.cipherWord.updatedIn(language, word),
            cipherClue = previousTrial?.cipherClue.updatedIn(language, hint),
            generalHint = previousTrial?.generalHint.updatedIn(language, hint),
            solutionExplanation = previousTrial?.solutionExplanation.updatedIn(language, word),
            magicalReward = previousTrial?.magicalReward.updatedIn(language, strings.magicalReward)
        )
        TrialType.COMPLETAR_FRASE -> StopTrial(
            type = TrialType.COMPLETAR_FRASE,
            title = previousTrial?.title.updatedIn(language, strings.phraseTitle(title)),
            loreContext = previousTrial?.loreContext.updatedIn(language, story),
            question = previousTrial?.question.updatedIn(language, strings.phraseQuestion),
            sentence = previousTrial?.sentence.updatedIn(language, sentence),
            missingWord = previousTrial?.missingWord.updatedIn(language, missingWord),
            generalHint = previousTrial?.generalHint.updatedIn(language, hint),
            solutionExplanation = previousTrial?.solutionExplanation.updatedIn(language, missingWord),
            magicalReward = previousTrial?.magicalReward.updatedIn(language, strings.magicalReward)
        )
        else -> error("Tipo de prueba no editable: $trialType")
    }
    val answerText = when (trialType) {
        TrialType.ORDENAR_PALABRA -> word
        TrialType.COMPLETAR_FRASE -> missingWord
        else -> answer
    }
    return RouteStop(
        id = "$routeId-stop-${index + 1}",
        order = index + 1,
        title = previous?.title.updatedIn(language, title),
        subtitle = previous?.subtitle.updatedIn(language, location),
        locationName = previous?.locationName.updatedIn(language, location),
        story = previous?.story.updatedIn(language, story),
        historicalNote = previous?.historicalNote ?: LocalizedText.EMPTY,
        enigma = FieldEnigma(
            question = trial.question,
            hint = if (trialType == TrialType.PUZLE_IMAGEN) {
                LocalizedText.EMPTY
            } else {
                previous?.enigma?.hint.updatedIn(language, hint)
            },
            answer = previous?.enigma?.answer.updatedIn(language, answerText)
        ),
        trial = trial,
        audioDuration = strings.readingDuration,
        audioNarration = previous?.audioNarration.updatedIn(language, story),
        latitude = latitude,
        longitude = longitude,
        mapPositionX = mapX,
        mapPositionY = mapY,
        imageUrl = imageUrl,
        narrations = previous?.narrations.orEmpty() + (
            language to StopNarration(mode = audioMode, voice = narrationVoice, recordedAudioUrl = recordedAudioUrl)
        )
    )
}
