package dev.chroma.smoke

import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.*

// Transient editor state. The first three survive rotation, the rest belongs to a gesture or selection.
class EditorUi(panel:MutableState<String>,dialog:MutableState<String>,grid:MutableIntState) {
    var panel by panel
    var dialog by dialog
    var grid by grid
    var storyGuides by mutableStateOf(false)
    var guide by mutableStateOf<SnapResult?>(null)
    var cropTarget by mutableIntStateOf(-1)
    var multi by mutableStateOf(false)
    var extras by mutableStateOf(emptySet<Int>())
    var transforming by mutableStateOf(false)
    var stripDrag by mutableStateOf<Pair<Photo,Offset>?>(null)
    var canvasOrigin by mutableStateOf(Offset.Zero)
    var viewport by mutableStateOf(IntSize(1,1))
    // Height kept free under the design for the floating buttons, in pixels.
    var inset by mutableIntStateOf(0)
}

// The scene as of one recomposition, with the operations that the canvas, panels and dialogs share.
class Editor(val vm:Studio,val ui:EditorUi,val draft:Draft,val album:Album,view:MutableState<CarouselCamera>,val tick:()->Unit) {
    val scene=draft.scene
    val index=vm.selected
    val node=scene.nodes.getOrNull(index)
    val fixed=scene.nodes.any { it.locked }
    val ratio=scene.format.height
    val store get()=vm.store
    val busy get()=vm.busy
    var camera by view
    var panel by ui::panel
    var dialog by ui::dialog
    var grid by ui::grid
    var guide by ui::guide
    var cropTarget by ui::cropTarget
    var multi by ui::multi
    var extras by ui::extras
    var transforming by ui::transforming
    var stripDrag by ui::stripDrag
    var canvasOrigin by ui::canvasOrigin
    var viewport by ui::viewport
    val crop=index>=0 && cropTarget==index
    val ids=(collection(index)+extras).filter { it in scene.nodes.indices }.toSet()
    val editable=ids.none { scene.nodes[it].locked }
    val canGenerate=album.photos.isNotEmpty() && !fixed

    fun message(@StringRes id:Int,vararg args:Any)=vm.message(id,*args)
    fun work(action:suspend ()->Unit)=vm.work(action=action)
    fun close() { dialog="" }
    fun frame()=camera.frame(viewport.width.toFloat(),(viewport.height-ui.inset).toFloat(),scene.pages,ratio)
    fun jump(page:Int) {
        clear()
        vm.page=page
        camera=CarouselCamera(page+.5f,ratio/2,maxOf(.68f,camera.scale))
    }
    fun appendPage() {
        commit(scene.copy(free=true,pages=scene.pages+1))
        jump(scene.pages)
    }
    fun collection(i:Int):Set<Int> {
        val n=scene.nodes.getOrNull(i) ?: return emptySet()
        return if(n.group==0) setOf(i) else scene.nodes.indices.filter { scene.nodes[it].group==n.group }.toSet()
    }
    fun clear() { vm.selected=-1; extras=emptySet(); multi=false; panel=""; cropTarget=-1 }
    fun travel(redo:Boolean) {
        val from=if(redo) vm.redo else vm.history
        if(from.isEmpty() || busy) return
        val to=if(redo) vm.history else vm.redo
        to.add(vm.draft!! to vm.album!!)
        val (design,resources)=from.removeAt(from.lastIndex)
        vm.draft=design;vm.album=resources;clear()
        vm.page=minOf(vm.page,design.scene.pages-1)
    }
    fun select(i:Int) {
        if(i!=index) cropTarget=-1
        if (multi && i>=0) {
            val group=collection(i)
            val chosen=if(i in ids) ids-group else ids+group
            vm.selected=chosen.lastOrNull() ?: -1
            extras=chosen-vm.selected
        } else {
            extras=emptySet()
            vm.selected=i
            panel=""
        }
    }
    fun removeUnused(previous:Scene, next:Scene):Scene {
        val lost=previous.nodes.filter { it.kind==Kind.PHOTO }.map { it.photo.id }.toSet() -
            next.nodes.map { it.photo.id }.toSet()
        if(lost.isEmpty()) return next
        val (resources,updated)=vm.album!!.without(lost,next)
        vm.album=resources
        return updated
    }
    fun commit(next:Scene,selected:Int=-1) {
        vm.save(album)
        vm.draft=draft.copy(scene=removeUnused(scene,next))
        clear()
        vm.selected=selected
        vm.page=vm.page.coerceAtMost(next.pages-1)
    }
    fun add(n:Node) { commit(scene.copy(free=true,nodes=scene.nodes+n),scene.nodes.size) }
    fun change(n:Node) {
        val list=scene.nodes.toMutableList()
        list[index]=n
        commit(scene.copy(nodes=list),index)
    }
    fun edit(block:(Node)->Node) {
        if(!editable) return
        val list=scene.nodes.mapIndexed { i,n -> if (i in ids) block(n) else n }
        vm.save()
        vm.draft=draft.copy(scene=scene.copy(nodes=list))
    }
    fun graphicNode(kind:Kind,cut:Cut=Cut.RECT,text:String=""):Node {
        val h=scene.format.height
        val width=when(kind) { Kind.TEXT -> .8f; Kind.PAPER -> 1f; else -> minOf(.48f,h*.65f) }
        val height=when(kind) { Kind.TEXT -> h*.22f; Kind.PAPER -> h; else -> width }
        return Node(graphic,vm.page+(1-width)/2,(h-height)/2,width,height,kind=kind,text=text,cut=cut,
            ink=if(kind==Kind.SHAPE) 0xfffc613f.toInt() else readableInk(scene.backgrounds[vm.page] ?: scene.background),
            opacity=if(kind==Kind.PAPER) .28f else 1f)
    }
    fun paste(items:List<Node>,source:Album,duplicate:Boolean) {
        if(items.isEmpty()) return
        val images=album.images.toMutableList()
        val files=album.sources().toMutableList()
        val photos=album.photos.toMutableList()
        val left=items.minOf { it.x }
        val top=items.minOf { it.y }
        val group=if(items.size>1) (scene.nodes.maxOfOrNull { it.group } ?: 0)+1 else 0
        val copies=items.map { n ->
            val photo=if(n.kind!=Kind.PHOTO) graphic else {
                val uri=source.sources()[n.photo.id]
                if(uri !in files) {
                    photos+=n.photo.copy(id=files.size)
                    files+=uri
                    images+=source.images[n.photo.id]
                }
                photos[files.indexOf(uri)]
            }
            n.copy(photo=photo,roll=0,group=group,locked=false,hidden=false)
                .move(if(duplicate) .04f else vm.page+.08f-left,if(duplicate) .04f else .08f-top,scene.pages,scene.format)
        }
        if(files.size>24) { message(R.string.image_limit); return }
        vm.album=Album(images,files,photos)
        commit(scene.copy(free=true,nodes=scene.nodes+copies),scene.nodes.size)
    }
    fun insertResource(uri: Uri?,vector:Boolean) {
        if(uri!=null) vm.work(true) {
            val incoming=try { withContext(Dispatchers.IO) { store.importAlbum(listOf(uri),vector) } }
            catch(e:Exception) {
                if(!vector || e is CancellationException) throw e
                message(R.string.svg_unsupported)
                return@work
            }
            val photo=incoming.photos.first().copy(id=album.photos.size)
            val width=minOf(.77f,.76f*scene.format.height*photo.aspect)
            val h=width/photo.aspect
            vm.album=Album(album.images+incoming.images,album.sources()+incoming.uris,album.photos+photo)
            add(Node(photo,vm.page+(1-width)/2,(scene.format.height-h)/2,width,h))
        }
    }
    fun placePhoto(photo:Photo,point:Offset?=null) {
        val w=minOf(.77f,.76f*scene.format.height*photo.aspect)
        val h=w/photo.aspect
        val at=point ?: Offset(vm.page+.5f,scene.format.height/2)
        add(Node(photo,at.x-w/2,at.y-h/2,w,h).move(0f,0f,scene.pages,scene.format))
    }
}
