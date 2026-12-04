package uz.ttpu.notes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import uz.ttpu.notes.data.Converters
import uz.ttpu.notes.data.Priority
import java.time.Instant

/** Q9: round trips. */
class ConvertersTest {
    private val c = Converters()

    private fun roundTrip(list: List<String>) = c.jsonToStrings(c.stringsToJson(list))

    @Test fun emptyList() = assertEquals(emptyList<String>(), roundTrip(emptyList()))

    @Test fun tagWithComma() {
        val tags = listOf("a,b", "c")
        assertEquals(tags, roundTrip(tags))     // comma-joining would give [a, b, c]
        println("stored as: ${c.stringsToJson(tags)}")
    }

    @Test fun tagWithQuote() {
        val tags = listOf("say \"hi\"", "it's")
        assertEquals(tags, roundTrip(tags))
        println("stored as: ${c.stringsToJson(tags)}")
    }

    @Test fun cyrillicTag() = assertEquals(listOf("Привет"), roundTrip(listOf("Привет")))

    @Test fun nullInstant() {
        assertNull(c.instantToMillis(null))
        assertNull(c.millisToInstant(null))
    }

    @Test fun instant() {
        val now = Instant.ofEpochMilli(1_764_806_400_000)
        assertEquals(now, c.millisToInstant(c.instantToMillis(now)))
    }

    @Test fun priorityByName() {
        Priority.entries.forEach { assertEquals(it, c.nameToPriority(c.priorityToName(it))) }
        assertEquals("HIGH", c.priorityToName(Priority.HIGH))
    }
}
