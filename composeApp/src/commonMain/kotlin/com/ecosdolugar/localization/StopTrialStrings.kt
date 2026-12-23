package com.ecosdolugar.localization

data class StopTrialStrings(
    val untitledTrial: String,
    val puzzleQuestion: String,
    val wordQuestion: String,
    val phraseQuestion: String,
    val noImageConfigured: String,
    val imageLoadError: String,
    val notCorrectYet: String,
    val notCorrectYetWithHint: String,

    val hintIconDescription: String,
    val hintDialogTitle: String,
    val hintDialogMessage: String,
    val useHint: String,
    val cancel: String,
    val challengeCompleted: String,
    val completedTitle: String,
    val finishRoute: String,
    val finishChallenge: String,
    val yourAnswer: String,
    val check: String,
    val missingWordLabel: String,
    val tapLettersInOrder: String,
    val clear: String,
    val completionMessages: List<String>
)

fun stopTrialStrings(language: AppLanguage): StopTrialStrings =
    when (language) {
        AppLanguage.SPANISH -> StopTrialStrings(
            untitledTrial = "Prueba",
            puzzleQuestion = "Reconstruye la imagen uniendo las piezas.",
            wordQuestion = "Ordena las letras para formar la palabra.",
            phraseQuestion = "Escribe la palabra que falta en la frase.",
            noImageConfigured = "Esta prueba no tiene imagen configurada.",
            imageLoadError = "No se pudo cargar la imagen",
            notCorrectYet = "Todavía no es correcto. Puedes volver a intentarlo.",
            notCorrectYetWithHint = "Todavía no es correcto. Puedes volver a intentarlo o usar una pista si lo necesitas.",

            hintIconDescription = "Pista",
            hintDialogTitle = "¿Quieres usar una pista?",
            hintDialogMessage = "Usar una pista puede afectar a tu puntuación.",
            useHint = "Usar pista",
            cancel = "Cancelar",
            challengeCompleted = "Prueba completada",
            completedTitle = "¡Reto superado!",
            finishRoute = "Finalizar ruta",
            finishChallenge = "Finalizar prueba",
            yourAnswer = "Tu respuesta",
            check = "Comprobar",
            missingWordLabel = "Palabra que falta",
            tapLettersInOrder = "Toca las letras en orden",
            clear = "Borrar",
            completionMessages = listOf(
                "¡Muy bien! Has descubierto un secreto de esta parada.",
                "Excelente trabajo, explorador. El camino sigue.",
                "Lo has conseguido. Sigue así.",
                "¡Brillante! Los antiguos estarían orgullosos.",
                "Has resuelto el reto. Aún quedan más sorpresas."
            )
        )
        AppLanguage.GALICIAN -> StopTrialStrings(
            untitledTrial = "Proba",
            puzzleQuestion = "Reconstrúe a imaxe unindo as pezas.",
            wordQuestion = "Ordena as letras para formar a palabra.",
            phraseQuestion = "Escribe a palabra que falta na frase.",
            noImageConfigured = "Esta proba non ten imaxe configurada.",
            imageLoadError = "Non se puido cargar a imaxe",
            notCorrectYet = "Aínda non é correcto. Podes volver intentalo.",
            notCorrectYetWithHint = "Aínda non é correcto. Podes volver intentalo ou usar unha pista se o necesitas.",

            hintIconDescription = "Pista",
            hintDialogTitle = "Queres usar unha pista?",
            hintDialogMessage = "Usar unha pista pode afectar á túa puntuación.",
            useHint = "Usar pista",
            cancel = "Cancelar",
            challengeCompleted = "Proba completada",
            completedTitle = "¡Reto superado!",
            finishRoute = "Finalizar ruta",
            finishChallenge = "Finalizar proba",
            yourAnswer = "A túa resposta",
            check = "Comprobar",
            missingWordLabel = "Palabra que falta",
            tapLettersInOrder = "Toca as letras en orde",
            clear = "Borrar",
            completionMessages = listOf(
                "¡Moi ben! Descubriches un segredo desta parada.",
                "Excelente traballo, explorador. O camiño segue.",
                "Conseguícheno. Segue así.",
                "¡Brillante! Os antigos estarían orgullosos.",
                "Resolveches o reto. Aínda quedan máis sorpresas."
            )
        )
        AppLanguage.ENGLISH -> StopTrialStrings(
            untitledTrial = "Challenge",
            puzzleQuestion = "Rebuild the image by joining the pieces.",
            wordQuestion = "Unscramble the letters to form the word.",
            phraseQuestion = "Write the word missing from the sentence.",
            noImageConfigured = "This challenge has no image configured.",
            imageLoadError = "The image could not be loaded",
            notCorrectYet = "Not correct yet. You can try again.",
            notCorrectYetWithHint = "Not correct yet. You can try again or use a hint if you need it.",

            hintIconDescription = "Hint",
            hintDialogTitle = "Do you want to use a hint?",
            hintDialogMessage = "Using a hint may affect your score.",
            useHint = "Use hint",
            cancel = "Cancel",
            challengeCompleted = "Challenge completed",
            completedTitle = "Challenge solved!",
            finishRoute = "Finish route",
            finishChallenge = "Finish challenge",
            yourAnswer = "Your answer",
            check = "Check",
            missingWordLabel = "Missing word",
            tapLettersInOrder = "Tap the letters in order",
            clear = "Clear",
            completionMessages = listOf(
                "Well done! You have discovered a secret of this stop.",
                "Excellent work, explorer. The path goes on.",
                "You did it. Keep it up.",
                "Brilliant! The ancients would be proud.",
                "You have solved the challenge. More surprises still await."
            )
        )
    }
