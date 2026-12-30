package dev.facet.keyboard

import dev.facet.keyboard.domain.*
import org.junit.Assert.*
import org.junit.Test

class DomainTest {
    private val engine = WordEngine(listOf("the", "hello", "help", "world", "i"))

    @Test fun `corrects typos but leaves known words`() {
        assertEquals("Hello", engine.correct("Helo", Learned()))
        assertEquals("the", engine.correct("teh", Learned()))
        assertNull(engine.correct("help", Learned()))
        assertNull(engine.correct("helo", Learned(mapOf("helo" to 3))))
    }

    @Test fun `completes a prefix`() = assertTrue("help" in engine.suggest("hel", "", Learned()))

    @Test fun `splits the last two words`() = assertEquals("wor" to "hello", lastWords("oh, hello wor"))

    @Test fun `corner flick types the hint`() {
        val q = DefaultLayouts.qwerty.layers[0].rows[0].keys[0]
        assertEquals("1", KeyGesture(q, 18f).resolve(30f, -30f).label)
    }

    @Test fun `shift applies once`() {
        val start = KeyboardState(shift = Shift.ONCE)
        val (state, effects) = reduce(start, KeyAction.Text("a"), 0, 0)
        assertEquals(Shift.OFF, state.shift)
        assertEquals(listOf<Effect>(Effect.Commit("A")), effects)
    }

    @Test fun `snippets match whole words only`() {
        val list = listOf(Snippet("1", "omw", "On my way"))
        assertNotNull(findSnippet("ok omw", list))
        assertNull(findSnippet("homw", list))
    }
}
