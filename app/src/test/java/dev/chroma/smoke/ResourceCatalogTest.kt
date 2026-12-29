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
    @Test fun fillingAndReplacingARollWindowLeavesItsNeighborsAndGeometryIntact() {
        val roll=ResourceCatalog.entries.single { it.id=="roll.vertical.v1" }
        val scene=Scene(2,0,emptyList(),0,Format.STORY).insertResource(roll,1)
        val filled=scene.fillSlot(1,Photo(0,1f,0))
        val replaced=filled.fillSlot(1,Photo(1,2f,0))
        assertEquals(filled.nodes[0],replaced.nodes[0])
        assertEquals(filled.nodes[2],replaced.nodes[2])
        assertEquals(filled.nodes[1].copy(photo=replaced.nodes[1].photo),replaced.nodes[1])
        assertEquals(1,replaced.nodes[1].photo.id)
        val locked=replaced.copy(nodes=replaced.nodes.mapIndexed { i,n -> n.copy(locked=i==0) })
        assertSame(locked,locked.fillSlot(1,Photo(2,1f,0)))
        val moved=replaced.transformSelection(setOf(0,1,2),1,replaced.nodes[1].copy(x=1f,tilt=90f))
        assertEquals(listOf(90f,90f,90f),moved.nodes.map { it.tilt })
    }

    @Test fun gridAddsAPageWithinTheLimitWithoutChangingExistingLayers() {
        val grid=ResourceCatalog.entries.first { it.category==ResourceCategory.GRID }
        val existing=Node(Photo(0,1f,0),.8f,.2f,.4f,.3f)
        val scene=Scene(11,0,listOf(existing),0,Format.PORTRAIT)
        val expanded=scene.insertResource(grid,0)
        assertEquals(12,expanded.pages)
        assertEquals(existing,expanded.nodes.first())
        assertTrue(expanded.nodes.drop(1).all { it.kind==Kind.SLOT && it.x>=11 })
        assertSame(expanded,expanded.insertResource(grid,0))
    }
}
