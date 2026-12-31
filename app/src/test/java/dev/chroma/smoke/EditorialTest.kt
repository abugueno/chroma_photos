package dev.chroma.smoke

import org.junit.Assert.*
import org.junit.Test

class EditorialTest {
    private fun photos(count:Int)=List(count) { Photo(it,.5f+it%5*.35f,it*123456) }

    @Test fun everyDirectionFillsTheFirstPage() {
        for(count in listOf(1,2,3,4,8,16,24)) {
            val photos=photos(count)
            for(style in Editorial.entries.filter { it.available(count) }) for(pages in 1..12)
                for(format in Format.entries) for(round in 0..5) {
                    val case="$style, $count photos, $pages pages, $format, round $round"
                    val scene=try { editorial(photos,pages,format,style,round) }
                        catch(e:Exception) { throw AssertionError(case,e) }
                    assertTrue(case,scene.nodes.any { it.visible(0) })
                    assertEquals(case,photos.indices.toList(),scene.nodes.map { it.photo.id }.sorted())
                    assertTrue(case,scene.nodes.all { it.x>=0 && it.y>=0 && it.x+it.w<=pages+1e-4f && it.y+it.h<=format.height+1e-4f })
                }
        }
    }

    @Test fun aBlankFirstPageIsTheWorstOption() {
        val node=Node(photos(1).single(),0f,0f,1f,1f)
        fun cost(x:Float)=editorialCost(Scene(3,0,listOf(node.copy(x=x)),0,Format.SQUARE))
        assertTrue(cost(0f).isFinite())
        assertTrue(cost(1f)>cost(0f))
    }
}
