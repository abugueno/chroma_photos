package dev.chroma.smoke

import org.junit.Assert.*
import org.junit.Test

class ResourceCatalogTest {
    @Test fun catalogHasStableUniqueIdsAndExpectedResources() {
        val all = ResourceCatalog.entries
        assertEquals(15, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(Preset.values().toList(), all.mapNotNull { it.preset })
        assertEquals(listOf(2,3,4,9,3), all.filter { it.preset == null }.map { it.slots.size })
        assertEquals("roll.vertical.v1", all.last().id)
    }
    @Test fun slotsAreOrderedAndInsidePagesInEveryFormat() {
        ResourceCatalog.entries.forEach { item ->
            assertEquals(Format.values().toSet(), item.formats)
            assertTrue(item.pages > 0)
            assertTrue(item.requiredSources > 0)
            assertEquals(item.slots.indices.toList(), item.slots.map { it.order })
            item.slots.forEach { slot ->
                assertTrue(slot.page in 0 until item.pages)
                assertTrue(slot.x >= 0f && slot.y >= 0f && slot.width > 0f && slot.height > 0f)
                assertTrue(slot.x + slot.width <= 1.00001f && slot.y + slot.height <= 1.00001f)
                assertTrue(slot.source.isNotBlank())
                item.formats.forEach { format -> assertTrue((slot.y + slot.height) * format.height <= format.height + .00001f) }
            }
        }
    }
}
