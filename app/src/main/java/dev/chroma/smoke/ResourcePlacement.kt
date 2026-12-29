package dev.chroma.smoke

internal val Node.isPhotoSlot get() = typeKey == "chroma.photo-slot"

internal fun Scene.insertResource(resource:CreativeResource,page:Int):Scene {
    if (format !in resource.formats || resource.slots.isEmpty() || page !in 0 until pages) return this
    val grid = resource.category == ResourceCategory.GRID
    if (grid && pages >= 12) return this
    val destination = if (grid) pages else page
    val group = (nodes.maxOfOrNull { it.group } ?: 0) + 1
    val slots = resource.slots.map { slot ->
        Node(graphic,destination+slot.x,slot.y*format.height,slot.width,slot.height*format.height,
            kind=Kind.SLOT,group=group,typeKey="chroma.photo-slot",
            frame=if(resource.decoration=="film") Frame.FILM else Frame.NONE,number=slot.order+1)
    }
    return copy(nodes=nodes+slots,pages=pages+if(grid) 1 else 0,free=true)
}

internal fun Scene.fillSlot(index:Int,photo:Photo):Scene {
    val window = nodes.getOrNull(index) ?: return this
    if (!window.isPhotoSlot || window.locked ||
        (window.group!=0 && nodes.any { it.group==window.group && it.locked })) return this
    if (window.kind==Kind.PHOTO && window.photo.id==photo.id) return this
    val updated = window.copy(photo=photo,kind=Kind.PHOTO,zoom=1f,turns=0,panX=0f,panY=0f,manual=null)
    return copy(nodes=nodes.mapIndexed { i,node -> if(i==index) updated else node })
}
