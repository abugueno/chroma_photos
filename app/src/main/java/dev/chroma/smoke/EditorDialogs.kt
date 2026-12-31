package dev.chroma.smoke

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

// Shows whichever dialog is open.
@Composable
fun EditorDialogs(editor:Editor):Unit = with<Editor,Unit>(editor) {
    val context=LocalContext.current.applicationContext
    val addPhotos=rememberLauncherForActivityResult(PickMultipleVisualMedia(24)) { files ->
        if(files.size+album.images.size>24) message(R.string.photos_remaining,24-album.images.size)
        else if(files.isNotEmpty()) vm.work(true) {
            val imported=withContext(Dispatchers.IO) { store.importAlbum(files) }
            val photos=imported.photos.mapIndexed { i,photo -> photo.copy(id=album.photos.size+i) }
            vm.save()
            vm.album=Album(album.images+imported.images,album.sources()+imported.uris,album.photos+photos)
            dialog="photos"
        }
    }
    fun fillWindow(photo:Photo,resources:Album=album,slot:Int=index) {
        val updated=scene.fillSlot(slot,photo)
        if(updated===scene) return
        vm.save(album)
        vm.album=resources
        vm.draft=draft.copy(scene=updated)
        close()
    }
    // Saved, because the phone can be turned while the picker is open.
    var slotProject by rememberSaveable { mutableLongStateOf(-1L) }
    var slotIndex by rememberSaveable { mutableIntStateOf(-1) }
    val slotPicker=rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        val slot=slotIndex
        slotIndex=-1
        if(uri!=null && slotProject==vm.project && scene.nodes.getOrNull(slot)?.let { it.isPhotoSlot && !it.locked }==true &&
            album.images.size<24) vm.work(true) {
            val imported=withContext(Dispatchers.IO) { store.importAlbum(listOf(uri)) }
            if(vm.draft===draft && vm.album===album) {
                val photo=imported.photos.first().copy(id=album.photos.size)
                fillWindow(photo,Album(album.images+imported.images,album.sources()+imported.uris,album.photos+photo),slot)
            }
        }
    }
    var videoPage by rememberSaveable { mutableIntStateOf(-1) }
    var videoProject by rememberSaveable { mutableLongStateOf(-1L) }
    val videoPicker=rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if(uri!=null && videoProject==vm.project && videoPage in 0 until scene.pages) vm.work(true) {
            val clip=try {
                withContext(Dispatchers.IO) { store.importVideo(uri) }
            } catch(error:UnsupportedHdrVideo) {
                close()
                throw error
            }
            val previous=scene.videos[videoPage]
            vm.incoming=videoPage to if(previous==null) clip.copy(layer=scene.nodes.size) else clip.copy(layer=previous.layer,muted=previous.muted)
        }
    }
    fun pickVideo() {
        videoPage=vm.page
        videoProject=vm.project
        videoPicker.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly))
    }
    var pendingTemplate by rememberSaveable { mutableStateOf<String?>(null) }
    suspend fun createTemplate(preset:Preset,resources:Album) {
        vm.create(resources,preset.build(resources.photos,scene.format).copy(mode=scene.mode))
        message(R.string.new_project_named,vm.text(preset.title))
    }
    val templatePhotos=rememberLauncherForActivityResult(PickMultipleVisualMedia(24)) { files ->
        val preset=pendingTemplate
        pendingTemplate=null
        if(files.isNotEmpty() && preset!=null) vm.work(true) {
            val resources=withContext(Dispatchers.IO) { store.importAlbum(files.take(24)) }
            if(preset.startsWith("custom:")) {
                val design=store.layout(preset.removePrefix("custom:"),resources.photos)
                vm.create(resources,design)
            } else createTemplate(Preset.valueOf(preset),resources)
        }
    }
    val referencePicker=rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if(uri!=null) vm.work(true) {
            vm.reference=withContext(Dispatchers.IO) {
                val bitmap=context.decode(uri,1200)
                bitmap to bitmap.reference()
            }
        }
    }
    vm.reference?.let { (bitmap,analysis) ->
        ReferencePicker(bitmap,analysis,album,scene.format,scene.pages,{vm.reference=null}) { design ->
            // Closed first: it would cover the message if the open project cannot be saved.
            vm.reference=null
            vm.work(true) {
                vm.create(album,design.copy(mode=scene.mode))
                message(R.string.project_from_reference)
            }
        }
    }
    // After a process restart the selection is gone but the open dialog is restored.
    val active=if(node==null && dialog in setOf("edit","swap","draw","effects","focus","ink","slot")) "" else dialog
    when(if(vm.incoming!=null) "video" else active) {
        "video" -> {
            val page=vm.incoming?.first ?: vm.page
            val existing=scene.videos[page]
            val incoming=vm.incoming?.second
            val clip=incoming ?: existing
            val stops=listOf(0)+scene.nodes.indices.filter { scene.nodes[it].visible(page) }.map { it+1 }
            if(clip!=null && page in 0 until scene.pages) ClipEditor(clip,stops,incoming==null,
                {vm.incoming=null;close()},::pickVideo,{
                    commit(scene.copy(videos=scene.videos-page))
                    close()
                }) {
                    commit(scene.copy(videos=scene.videos+(page to it),free=true))
                    vm.incoming=null
                    close()
                }
            else AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.add_video))},
                text={Text(stringResource(R.string.add_video_note))},
                confirmButton={MainButton(onClick=::pickVideo) { Text(stringResource(R.string.choose_video)) }},
                dismissButton={TextButton(onClick=::close) { Text(stringResource(R.string.cancel)) }})
        }
        "preview" -> {
            val preview=remember(scene) { scene.forOutput() }
            if(scene.mode==ProjectMode.STORY) StoryPreview(preview,album,vm.page,::close)
            else PostPreview(preview,album,::close,vm.page)
        }
        "gestures" -> AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.editor_gestures))},
            text={Text(stringResource(R.string.gestures_help))},
            confirmButton={TextButton(onClick=::close){Text(stringResource(R.string.done))}})
        "reference" -> AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.from_reference))},
            text={Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.reference_note))
                if(album.images.isEmpty()) Text(stringResource(R.string.add_photos_first),color=skin.accent)
            }},
            confirmButton={MainButton(onClick={
                if(album.images.isEmpty()) dialog="photos"
                else { close();referencePicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) }
            }){Text(stringResource(if(album.images.isEmpty()) R.string.project_photos else R.string.choose_reference))}},
            dismissButton={TextButton(onClick=::close){Text(stringResource(R.string.cancel))}})
        "about" -> AboutDialog(::close)
        "templates" -> TemplatePicker(album,draft,store,::close,{ resource ->
            if(resource.category==ResourceCategory.TEMPLATE) {
                close()
                vm.work {
                    vm.create(album,resource.newTemplate(scene.format,scene.mode))
                    message(R.string.new_project_named,vm.text(resource.title))
                }
            } else {
                val inserted=scene.insertResource(resource,vm.page)
                if(inserted!==scene) {
                    commit(inserted,scene.nodes.size)
                    if(inserted.pages>scene.pages) {
                        jump(inserted.pages-1)
                        select(scene.nodes.size)
                    }
                    close()
                }
            }
        }) { preset ->
            close()
            if(album.images.isEmpty()) {
                pendingTemplate=preset
                templatePhotos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            } else vm.work {
                if(preset.startsWith("custom:")) vm.create(album,store.layout(preset.removePrefix("custom:"),album.photos))
                else createTemplate(Preset.valueOf(preset),album)
            }
        }
        "slot" -> if(node!=null && node.isPhotoSlot && editable) {
            ProjectPhotos(album,scene,vm.page,::close,{
                slotProject=vm.project
                slotIndex=index
                slotPicker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            },{ fillWindow(it) },window=true)
        }
        "photos" -> ProjectPhotos(album,scene,vm.page,::close,{
            close();addPhotos.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
        },{placePhoto(it);close()}) { id ->
            val (resources,updated)=album.without(setOf(id),scene)
            vm.save()
            vm.album=resources
            vm.draft=draft.copy(scene=updated)
            clear()
        }
        "draw" -> if(node!=null) MaskStudio(node,album.images[node.photo.id],::close) { path ->
            change(node.copy(cut=Cut.RECT,contour=path))
            close()
        }
        "layers","swap" -> LayerPicker(scene,album,if(dialog=="swap") index else null,::close) { i ->
            if(dialog=="swap") commit(scene.swap(index,i),index)
            else {
                select(i)
                if(!scene.nodes[i].visible(vm.page)) vm.page=(0 until scene.pages).firstOrNull { scene.nodes[i].visible(it) } ?: 0
            }
            close()
        }
        "effects" -> if(node!=null) EffectEditor(scene,index,vm.page,album,::close) { change(it); close() }
        "focus" -> if(node!=null) FocusPicker(node,album,::close) { value ->
            change(if(value.manual!=null) value else node.photo.foci.firstOrNull()?.let { value.focusAt(it).copy(manual=null) } ?: value)
            close()
        }
        "text","edit" -> TextInput(if(dialog=="edit") node else null,::close) { text,font,scale,typeKey ->
            val base=if(dialog=="edit" && node!=null) node else graphicNode(Kind.TEXT,text=text)
            val updated=base.resized(base.w*scale,base.h*scale).copy(text=text,font=font,typeKey=typeKey,
                x=base.x+base.w*(1-scale)/2,y=base.y+base.h*(1-scale)/2).move(0f,0f,scene.pages,scene.format)
            if(dialog=="edit") change(updated)
            else add(updated.copy(ink=scene.inkOver(updated,vm.page,album.images::get)))
            close()
        }
        "bg","pageColor","ink" -> Colors(when(dialog) {
                "bg" -> scene.background
                "pageColor" -> scene.backgrounds[vm.page] ?: scene.background
                else -> node?.ink ?: -1
            },
            if(dialog=="bg") stringResource(R.string.carousel_background) else if(dialog=="pageColor") stringResource(R.string.page_background) else stringResource(R.string.color),::close) {
            when(dialog) {
                "bg" -> commit(scene.copy(background=it,backgrounds=emptyMap()))
                "pageColor" -> commit(scene.copy(backgrounds=scene.backgrounds+(vm.page to it)))
                else -> edit { n -> n.copy(ink=it) }
            }
            close()
        }
        "direction" -> DirectionPicker(album,draft,::close) { chosen ->
            vm.save(); clear(); vm.page=0; vm.draft=chosen; close()
        }
        "remove" -> AlertDialog(onDismissRequest=::close,title={Text(stringResource(R.string.delete_page_title,vm.page+1))},
            text={Text(stringResource(R.string.delete_page_note))},
            confirmButton={TextButton(onClick={commit(scene.sequence((0 until scene.pages).filterNot { it==vm.page }));close()}){Text(stringResource(R.string.delete))}},
            dismissButton={TextButton(onClick=::close){Text(stringResource(R.string.cancel))}})
    }
}
