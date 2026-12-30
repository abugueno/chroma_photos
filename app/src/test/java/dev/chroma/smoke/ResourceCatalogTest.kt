package dev.chroma.smoke

import org.junit.Assert.*
import org.junit.Test

class ResourceCatalogTest {
    @Test fun catalogHasStableUniqueIdsAndExpectedResources() {
        val all = ResourceCatalog.entries
        assertEquals(27, all.size)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertEquals(Preset.values().toList(), all.mapNotNull { it.preset })
        assertEquals(listOf(2,3,4,9,3), all.filter { it.preset == null && it.collection==null }.map { it.slots.size })
        assertEquals("roll.vertical.v1", all.last { it.collection==null }.id)
    }
    @Test fun slotsAreOrderedAndInsidePagesInEveryFormat() {
        ResourceCatalog.entries.forEach { item ->
            assertTrue(item.formats.isNotEmpty())
            assertTrue(item.pages > 0)
            assertEquals(item.category==ResourceCategory.STICKER,item.requiredSources==0)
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

    @Test fun winterTemplatesAreEmptyAndRerouteOnlyTheWindowTheUserFills() {
        val templates=WinterCollection.entries.filter { it.category==ResourceCategory.TEMPLATE }
        assertEquals(listOf("Eco","Mirador","Desnivel","Prueba de luz"),templates.map { it.title })
        templates.forEach { template ->
            for(format in template.formats) {
                val mode=if(format==Format.STORY) ProjectMode.STORY else ProjectMode.CAROUSEL
                val initial=template.newTemplate(format,mode)
                assertEquals(mode,initial.mode)
                assertEquals(template.pages,initial.pages)
                assertEquals(template.requiredSources,initial.nodes.count { it.kind==Kind.SLOT })
                assertTrue(initial.nodes.none { it.kind==Kind.PHOTO })
                val filled=initial.fillSlot(1,Photo(0,1.3f,0))
                assertEquals(initial.nodes.filterIndexed { i,_ -> i!=1 },filled.nodes.filterIndexed { i,_ -> i!=1 })
                assertEquals(Kind.PHOTO,filled.nodes[1].kind)
                assertTrue(filled.nodes[1].isPhotoSlot)
                assertEquals(1,filled.forOutput().nodes.count { it.kind==Kind.PHOTO })
            }
        }
        assertEquals(2,WinterCollection.entries.count { it.category==ResourceCategory.FRAME })
        assertEquals(6,WinterCollection.entries.count { it.category==ResourceCategory.STICKER })
    }

    @Test fun omittingEmptyWindowsPreservesTheVideoLayerBoundary() {
        val template=WinterCollection.entries.first()
        val scene=template.newTemplate(Format.STORY,ProjectMode.STORY)
            .fillSlot(1,Photo(0,1f,0)).copy(videos=mapOf(0 to VideoClip("file:///sample",2000,1f,false,layer=2)))
        assertEquals(1,scene.forOutput().videos.getValue(0).layer)
        assertEquals(Kind.PHOTO,scene.forOutput().nodes.first().kind)
        assertEquals(2,scene.nodes.count { it.kind==Kind.SLOT })
    }

    @Test fun exportResultTellsWhereTheFilesAre() {
        val file=android.net.Uri.EMPTY
        assertEquals("1 archivo guardado en Pictures/CHROMA.",Exported(listOf(file),0,false,null).message())
        val mixed=Exported(listOf(file,file),1,false,true)
        assertEquals("*/*",mixed.mime)
        assertEquals("2 archivos guardados en Pictures/CHROMA y Movies/CHROMA.\n\nHay una copia editable en Mis posts.",mixed.message())
        assertEquals("video/mp4",mixed.copy(videos=2).mime)
        assertTrue(mixed.copy(chosenFolder=true,copy=false).message().startsWith("2 archivos guardados en la carpeta elegida.\n\nNo se pudo"))
    }

    @Test fun exportGapsReportBlankPagesAndUnfilledWindows() {
        val photo=Node(Photo(0,1f,0),.1f,.1f,.5f,.5f)
        val slot=photo.copy(x=1.1f,kind=Kind.SLOT)
        val scene=Scene(4,0,listOf(photo,slot,photo.copy(x=2.1f,hidden=true)),0,Format.STORY,mode=ProjectMode.STORY,
            videos=mapOf(3 to VideoClip("file:///sample",2000,1f,false,layer=0)))
        assertEquals(ExportGaps(listOf(2,3),1),scene.exportGaps(null))
        assertEquals("Páginas vacías: 2, 3.\n\nHay 1 espacio sin foto y no aparecerá en la exportación.",
            scene.exportGaps(null).message())
        assertFalse(scene.exportGaps(0).any)
        assertEquals(ExportGaps(listOf(2),1),scene.exportGaps(1))
        assertFalse(scene.exportGaps(3).any)
        // A photo crossing the seam fills both pages; a hidden window was left out on purpose.
        assertFalse(Scene(2,0,listOf(photo.copy(x=.7f),slot.copy(hidden=true)),0,Format.PORTRAIT).exportGaps(null).any)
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
    @Test fun changingLayersKeepsEachVideoBetweenTheIntendedNodes() {
        val below=Node(graphic,0f,.1f,.8f,.3f,kind=Kind.SHAPE,text="below")
        val above=below.copy(text="above")
        val other=below.copy(x=1f,text="other page")
        val clip=VideoClip("file:///sample",2000,1f,false,layer=2)
        val scene=Scene(2,0,listOf(below,other,above),0,Format.SQUARE,videos=mapOf(0 to clip))
        assertEquals(1,scene.withoutLayers(setOf(0)).videos.getValue(0).layer)
        assertEquals(1,scene.withoutLayers(setOf(1)).videos.getValue(0).layer)
        val front=scene.moveLayers(setOf(0),toFront=true)
        assertEquals(listOf(other),front.nodes.take(front.videos.getValue(0).layer))
        val back=scene.moveLayers(setOf(2),toFront=false)
        assertEquals(listOf(above,below,other),back.nodes.take(back.videos.getValue(0).layer))
        val reordered=scene.sequence(listOf(0))
        assertEquals(listOf("below"),reordered.nodes.take(reordered.videos.getValue(0).layer).map { it.text })
    }

    @Test fun hdrDetectionRejectsHlgPqAndDolbyVisionButAllowsSdrHevc() {
        assertTrue(isHdrTrack("video/hevc",android.media.MediaFormat.COLOR_TRANSFER_HLG))
        assertTrue(isHdrTrack("video/hevc",android.media.MediaFormat.COLOR_TRANSFER_ST2084))
        assertTrue(isHdrTrack("video/dolby-vision",0))
        assertFalse(isHdrTrack("video/hevc",android.media.MediaFormat.COLOR_TRANSFER_SDR_VIDEO))
    }
}
