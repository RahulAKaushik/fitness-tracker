package com.steadygym

import androidx.compose.runtime.saveable.SaverScope
import com.steadygym.ui.Screen
import com.steadygym.ui.ScreenStackSaver
import com.steadygym.ui.decodeScreen
import com.steadygym.ui.encode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenStackTest {
    private val everyKind = listOf(
        Screen.ExercisePage("monday", "machine_chest_press"),
        Screen.ExercisePage("monday", "machine_chest_press", variant = "goblet_squat"),
        Screen.AlternativePage("monday", "machine_chest_press"),
        Screen.CatalogPage("barbell_curl"),
        Screen.SavedEntryPage("barbell_curl", "my_curl"),
        Screen.SessionPage("0b6f3c1e-6f0e-4d0b-9a55-1f5e3a0c9b11"),
        Screen.EditorPage("tuesday"),
        Screen.EditorPage("tuesday", sessionId = "abc"),
        // Seeds are JSON text, which escapes line breaks and every other control character.
        Screen.EditorPage("tuesday", seed = """{"id":"x","name":"Line one\nLine two","cues":"a · b"}"""),
        Screen.EditorPage("tuesday", sessionId = "abc", seed = "{}"),
    )

    @Test fun everyPageSurvivesBeingWrittenAndRead() {
        everyKind.forEach { assertEquals(it, decodeScreen(it.encode())) }
    }

    @Test fun theSavedStackKeepsItsOrder() {
        val saved = with(ScreenStackSaver) { SaverScope { true }.save(everyKind) }!!
        assertEquals(everyKind, ScreenStackSaver.restore(saved))
    }

    @Test fun textThatIsNotAPageIsDroppedInsteadOfCrashing() {
        listOf("", "nonsense", "exercise", "exercise\u001Fmonday", "entry\u001Fonly-one", "editor\u001F").forEach { assertNull(it, decodeScreen(it)) }
        val saved = listOf("catalog\u001Fa", "future-page\u001Fx", "session\u001Fb")
        assertEquals(listOf(Screen.CatalogPage("a"), Screen.SessionPage("b")), ScreenStackSaver.restore(saved))
    }

    @Test fun anExercisePageSavedWithoutAVariantStillReads() {
        assertEquals(Screen.ExercisePage("monday", "x"), decodeScreen("exercise\u001Fmonday\u001Fx"))
    }

    @Test fun onlyTheEditorBringsItsOwnTopBar() {
        assertTrue(Screen.EditorPage("monday").hasOwnTopBar)
        assertFalse(Screen.ExercisePage("monday", "x").hasOwnTopBar)
        assertFalse(Screen.AlternativePage("monday", "x").hasOwnTopBar)
        assertFalse(Screen.CatalogPage("x").hasOwnTopBar)
        assertFalse(Screen.SavedEntryPage("x", "y").hasOwnTopBar)
        assertFalse(Screen.SessionPage("x").hasOwnTopBar)
    }
}
