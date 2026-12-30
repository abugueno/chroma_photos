package dev.chroma.smoke

internal val Node.isPhotoSlot get() = typeKey == "chroma.photo-slot"

private fun CreativeResource.windows(format:Format,destination:Int,group:Int)=slots.map { slot ->
    Node(graphic,destination+slot.page+slot.x,slot.y*format.height,slot.width,slot.height*format.height,
        kind=Kind.SLOT,group=group,typeKey="chroma.photo-slot",
        frame=slot.frame ?: if(decoration=="film") Frame.FILM else Frame.NONE,number=slot.order+1)
}

internal fun CreativeResource.newTemplate(format:Format,mode:ProjectMode):Scene {
    require(category==ResourceCategory.TEMPLATE && preset==null && format in formats)
    val ratio=format.height
    val windows=windows(format,0,0).mapIndexed { i,node -> node.copy(group=slots[i].page+1) }
    return Scene(pages,WINTER_PAPER,windows+WinterCollection.decorations(id,ratio),0,format,free=true,mode=mode)
}

internal fun Scene.insertResource(resource:CreativeResource,page:Int):Scene {
    if(format !in resource.formats || page !in 0 until pages) return this
    if(resource.category==ResourceCategory.STICKER) {
        val sticker=WinterSticker.entries.firstOrNull { it.id==resource.id } ?: return this
        return copy(nodes=nodes+sticker.node(page+.37f,.42f*format.height,.26f,.16f*format.height),free=true)
    }
    if(resource.slots.isEmpty() || resource.category==ResourceCategory.TEMPLATE) return this
    val grid=resource.category==ResourceCategory.GRID
    if(grid && pages>=12) return this
    val destination=if(grid) pages else page
    val group=(nodes.maxOfOrNull { it.group } ?: 0)+1
    val windows=resource.windows(format,destination,group)
    return copy(nodes=nodes+windows,pages=pages+if(grid) 1 else 0,free=true)
}

internal fun Scene.forOutput():Scene {
    if(nodes.none { it.kind==Kind.SLOT }) return this
    return withRetainedLayers(nodes.withIndex().filterNot { it.value.kind==Kind.SLOT })
}

/** What an export would leave out: pages without content, numbered from 1, and windows without a photo. */
internal data class ExportGaps(val blank:List<Int>,val windows:Int) {
    val any get()=blank.isNotEmpty() || windows>0
    fun message()=listOfNotNull(
        when(blank.size) {
            0 -> null
            1 -> "La página ${blank.single()} está vacía."
            else -> "Páginas vacías: ${blank.joinToString(", ")}."
        },
        when(windows) {
            0 -> null
            1 -> "Hay 1 espacio sin foto y no aparecerá en la exportación."
            else -> "Hay $windows espacios sin foto y no aparecerán en la exportación."
        }).joinToString("\n\n")
}

internal fun Scene.exportGaps(pageIndex:Int?):ExportGaps {
    val exported=exportPages(pageIndex).sorted()
    val shown=nodes.filter { !it.hidden && it.opacity>0f }
    return ExportGaps(
        exported.filter { page -> page !in videos && shown.none { it.kind!=Kind.SLOT && it.visible(page) } }.map { it+1 },
        shown.count { node -> node.kind==Kind.SLOT && exported.any(node::visible) })
}

internal fun Scene.fillSlot(index:Int,photo:Photo):Scene {
    val window = nodes.getOrNull(index) ?: return this
    if (!window.isPhotoSlot || window.locked ||
        (window.group!=0 && nodes.any { it.group==window.group && it.locked })) return this
    if (window.kind==Kind.PHOTO && window.photo.id==photo.id) return this
    val updated = window.copy(photo=photo,kind=Kind.PHOTO,zoom=1f,turns=0,panX=0f,panY=0f,manual=null)
    return copy(nodes=nodes.mapIndexed { i,node -> if(i==index) updated else node })
}
