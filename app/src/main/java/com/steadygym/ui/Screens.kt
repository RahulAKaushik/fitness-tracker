package com.steadygym.ui

import androidx.compose.runtime.saveable.listSaver

/**
 * A full-screen page opened above the four tabs. [GymApp] keeps them in a back stack: the last entry is the page on
 * screen, an empty stack means the tabs (and their bottom bar) are showing. Opening a page pushes, Back pops.
 *
 * Pages hold only ids, so the stack survives rotation and process death (see [ScreenStackSaver]) and always
 * shows current data from the view model rather than a copy.
 */
sealed interface Screen {
    /**
     * An exercise of a weekday's workout. While that day is being trained, its session snapshot is shown.
     * [variant] is an alternative of that exercise to start on, for example the one that was just added.
     */
    data class ExercisePage(val day: String, val exerciseId: String, val variant: String? = null) : Screen
    /** Choosing a library exercise to offer as an alternative to [exerciseId]; opened from its [ExercisePage]. */
    data class AlternativePage(val day: String, val exerciseId: String) : Screen
    /** A library entry. */
    data class CatalogPage(val itemId: String) : Screen
    /** One saved record of a library entry, opened from [CatalogPage]. */
    data class SavedEntryPage(val itemId: String, val entryId: String) : Screen
    /** A past or running workout in the history. */
    data class SessionPage(val sessionId: String) : Screen
    /**
     * The day editor. [sessionId] is set when only that session is edited; [seed] is an exercise (as JSON) that
     * the editor offers to add straight away, which is how the library adds an exercise to a day.
     */
    data class EditorPage(val day: String, val sessionId: String? = null, val seed: String? = null) : Screen

    /** Pages with their own top bar and Back handling cover the generic one. */
    val hasOwnTopBar: Boolean get() = this is EditorPage
}

private const val SEPARATOR = '\u001F'

/** One line of text per page. Absent values are empty strings; none of the stored values can be empty. */
internal fun Screen.encode(): String = when (this) {
    is Screen.ExercisePage -> listOf("exercise", day, exerciseId, variant.orEmpty())
    is Screen.AlternativePage -> listOf("alternative", day, exerciseId)
    is Screen.CatalogPage -> listOf("catalog", itemId)
    is Screen.SavedEntryPage -> listOf("entry", itemId, entryId)
    is Screen.SessionPage -> listOf("session", sessionId)
    is Screen.EditorPage -> listOf("editor", day, sessionId.orEmpty(), seed.orEmpty())
}.joinToString(SEPARATOR.toString())

/** The page [encode] wrote, or null for text that is not one (a stack saved by a different version is dropped). */
internal fun decodeScreen(text: String): Screen? {
    val part = text.split(SEPARATOR)
    fun at(i: Int) = part.getOrNull(i)?.takeIf { it.isNotEmpty() }
    return when (part.firstOrNull()) {
        "exercise" -> Screen.ExercisePage(at(1) ?: return null, at(2) ?: return null, at(3))
        "alternative" -> Screen.AlternativePage(at(1) ?: return null, at(2) ?: return null)
        "catalog" -> Screen.CatalogPage(at(1) ?: return null)
        "entry" -> Screen.SavedEntryPage(at(1) ?: return null, at(2) ?: return null)
        "session" -> Screen.SessionPage(at(1) ?: return null)
        "editor" -> Screen.EditorPage(at(1) ?: return null, at(2), at(3))
        else -> null
    }
}

val ScreenStackSaver = listSaver<List<Screen>, String>(
    save = { stack -> stack.map { it.encode() } },
    restore = { saved -> saved.mapNotNull(::decodeScreen) },
)
