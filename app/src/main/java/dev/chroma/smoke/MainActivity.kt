package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.PointerEventPass
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.compose.ui.res.pluralStringResource
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.activity.viewModels
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*

import kotlin.math.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.*

class MainActivity : ComponentActivity() {
    private val studio by viewModels<Studio>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ImportedFonts.init(applicationContext)
        // Before the interface: a picker result left over from a closed process would otherwise get ahead of it.
        studio.start()
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(primary=Lime,onPrimary=Color.Black,background=CanvasBg,surface=Panel,secondaryContainer=Color(0xff41492f),onSecondaryContainer=Lime)) {
                Surface(Modifier.fillMaxSize()) { Workspace(studio) }
            }
        }
    }
}

@Composable
fun Workspace(vm: Studio) {
    val host=androidx.compose.ui.platform.LocalView.current
    fun tick() { host.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    var library by rememberSaveable { mutableStateOf(false) }
    var create by rememberSaveable { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(PickMultipleVisualMedia(12)) { files ->
        if (files.size > 12) vm.message(R.string.import_count_invalid)
        // On the start screen there is no project to keep, so there is nothing to confirm.
        else if(vm.ready && vm.draft==null) { if(files.isNotEmpty()) vm.import(files) }
        else vm.pending = files
    }
    if (vm.pending.isNotEmpty()) ImportDialog(vm)
    vm.exported?.let { ExportedDialog(vm,it) }
    var exportProject by rememberSaveable { mutableLongStateOf(-1L) }
    var exportPage by rememberSaveable { mutableStateOf<Int?>(null) }
    val tree = rememberLauncherForActivityResult(OpenDocumentTree()) { folder ->
        if(folder!=null && exportProject==vm.project) vm.export(folder,exportPage)
    }
    val backup = rememberLauncherForActivityResult(CreateDocument("application/zip")) { if (it != null) vm.backup(it) }
    val restore = rememberLauncherForActivityResult(OpenDocument()) { if (it != null) vm.restore(it) }
    val draft = vm.draft
    val album = vm.album
    if(library) ProjectGallery(vm.store,vm.project,
        busy=vm.busy,revision=vm.batchRevision,notice=vm.batchNotice,manage=vm::manage,
        close={library=false},
        choose={entry ->
            library=false
            if(entry.post || vm.project!=entry.id) vm.choose(entry)
        },
        delete=vm::delete,
        archive={vm.store.archive(requireNotNull(vm.album),requireNotNull(vm.draft),false)},
        backup={library=false;backup.launch("CHROMA-${vm.project}.zip")},
        restore={library=false;restore.launch(arrayOf("application/zip","application/x-zip-compressed"))},
        duplicate={
            library=false
            vm.activate(vm.store.newDraft(),Triple(requireNotNull(album),requireNotNull(draft),vm.page))
            vm.message(R.string.copy_created)
        })
    vm.opening?.let { title ->
        androidx.activity.compose.BackHandler { }
        Column(Modifier.fillMaxSize().background(CanvasBg),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.Center) {
            CircularProgressIndicator(color=Lime)
            Text(stringResource(R.string.opening_project),Modifier.padding(16.dp),fontWeight=FontWeight.Bold)
            Text(title,color=Lime)
        }
        return
    }
    if(create) NewStudio({create=false}) { format,pages,mode ->
        create=false
        vm.create(Album(emptyList(),emptyList()),Scene(pages,0xfffffcf4.toInt(),emptyList(),0,format,free=true,mode=mode))
    }
    if(draft==null || album==null) {
        Scaffold(snackbarHost={SnackbarHost(snackbar)},containerColor=CanvasBg) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                if(vm.busy || !vm.ready) CircularProgressIndicator(color=Lime)
                else {
                    Text("CHROMA",fontWeight=FontWeight.Black,color=Lime,letterSpacing=2.sp)
                    Text(stringResource(R.string.what_to_create),style=MaterialTheme.typography.headlineSmall,
                        modifier=Modifier.padding(vertical=20.dp))
                    Button(onClick={picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))}) { Text(stringResource(R.string.choose_photos)) }
                    Text(stringResource(R.string.choose_photos_note),modifier=Modifier.padding(bottom=20.dp),
                        fontSize=13.sp,textAlign=TextAlign.Center)
                    OutlinedButton(onClick={create=true}) { Text(stringResource(R.string.blank_canvas)) }
                    TextButton(onClick=vm::example) { Text(stringResource(R.string.see_example)) }
                    TextButton(onClick={library=true}) { Text(stringResource(R.string.projects_and_trash)) }
                }
            }
        }
        return
    }
    key(vm.project) {
        val panel=rememberSaveable { mutableStateOf("") }
        val dialog=rememberSaveable { mutableStateOf("") }
        val grid=rememberSaveable { mutableIntStateOf(0) }
        val ui=remember { EditorUi(panel,dialog,grid) }
        val format=draft.scene.format
        val camera=remember(format) {
            mutableStateOf(CarouselCamera(vm.page+.5f,format.height/2,if(draft.scene.pages==1) 1f else .68f))
        }
        val editor=Editor(vm,ui,draft,album,camera,::tick)
        LaunchedEffect(vm.page) { ui.guide=null }
        // A whole drag is saved once, when the finger is lifted.
        if(!ui.transforming) LaunchedEffect(draft,vm.page,album) { vm.autosave() }
        EditorScreen(editor,snackbar,
            automatic={picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))},
            create={create=true},
            library={vm.work { vm.autosave();library=true }},
            export={ page ->
                if(Build.VERSION.SDK_INT>=29) vm.export(null,page) else {
                    exportProject=vm.project
                    exportPage=page
                    tree.launch(null)
                }
            })
    }
}

@Composable
private fun ExportedDialog(vm:Studio,result:Exported) {
    val context=LocalContext.current
    fun open(intent:Intent) {
        try { context.startActivity(intent);vm.exported=null }
        catch(_:ActivityNotFoundException) { vm.exported=null;vm.message(R.string.no_app_for_files) }
    }
    AlertDialog(onDismissRequest={vm.exported=null},title={Text(stringResource(R.string.export_done))},
        text={Text(result.message(LocalResources.current))},
        confirmButton={Button(onClick={
            val send=if(result.files.size==1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM,result.files.single())
                else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM,ArrayList(result.files))
            // The chooser only passes read access to the chosen app through the clip data.
            send.clipData=ClipData.newRawUri(null,result.files.first()).apply {
                result.files.drop(1).forEach { addItem(ClipData.Item(it)) }
            }
            open(Intent.createChooser(send.setType(result.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),null))
        }) { Text(stringResource(R.string.share)) }},
        dismissButton={
            TextButton(onClick={vm.exported=null}) { Text(stringResource(R.string.close)) }
            TextButton(onClick={
                val first=result.files.first()
                open(Intent(Intent.ACTION_VIEW).setDataAndType(first,context.contentResolver.getType(first))
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }) { Text(stringResource(R.string.view)) }
        })
}

@Composable
private fun ImportDialog(vm:Studio) {
    val files = vm.pending
    AlertDialog(
        onDismissRequest = { vm.pending = emptyList() },
        title = { Text(pluralStringResource(R.plurals.import_question,files.size,files.size)) },
        text = { Text(stringResource(R.string.import_note)) },
        confirmButton = { Button(onClick = { vm.pending = emptyList(); vm.import(files) }) { Text(stringResource(R.string.import_photos)) } },
        dismissButton = { TextButton(onClick = { vm.pending = emptyList() }) { Text(stringResource(R.string.back_to_editor)) } }
    )
}

private const val NO_GAPS=-2
private const val ALL_PAGES=-1

@Composable
private fun EditorScreen(editor:Editor,snackbar:SnackbarHostState,automatic:()->Unit,create:()->Unit,library:()->Unit,export:(Int?)->Unit) {
    with(editor) {
        val stories=scene.mode==ProjectMode.STORY
        var showExport by rememberSaveable { mutableStateOf(false) }
        var gapsPage by rememberSaveable { mutableIntStateOf(NO_GAPS) }
        // Blank pages and unfilled windows are easy to miss, so they are confirmed first.
        fun request(page:Int?) {
            if(scene.exportGaps(page).any) gapsPage=page ?: ALL_PAGES else export(page)
        }
        if(gapsPage!=NO_GAPS) {
            val page=gapsPage.takeIf { it>=0 }
            AlertDialog(onDismissRequest={gapsPage=NO_GAPS},title={Text(stringResource(R.string.missing_content))},
                text={Text(scene.exportGaps(page).message(LocalResources.current))},
                confirmButton={TextButton(onClick={gapsPage=NO_GAPS;export(page)}) { Text(stringResource(R.string.export_anyway)) }},
                dismissButton={TextButton(onClick={gapsPage=NO_GAPS}) { Text(stringResource(R.string.back_to_editor)) }})
        }
        if(showExport && stories) AlertDialog(
            onDismissRequest={showExport=false},title={Text(stringResource(R.string.export_stories))},
            text={Text(stringResource(R.string.export_stories_note))},
            confirmButton={TextButton(onClick={showExport=false;request(null)}) { Text(stringResource(R.string.all_pages)) }},
            dismissButton={
                TextButton(onClick={showExport=false}) { Text(stringResource(R.string.cancel)) }
                TextButton(onClick={showExport=false;request(vm.page)}) { Text(stringResource(R.string.only_this_page)) }
            })
        val insert=rememberLauncherForActivityResult(PickVisualMedia()) { insertResource(it,false) }
        val vectorPicker=rememberLauncherForActivityResult(OpenDocument()) { insertResource(it,true) }
        val chooseReference=editorDialogs(editor)
        BackHandler(enabled=panel!="" || node!=null) {
            if(panel!="") panel="" else if(crop) cropTarget=-1 else clear()
        }
        DisposableEffect(panel) { onDispose { stripDrag=null } }
        val visible=frame()
        val preview=previewImages(album,scene,visible.first,visible.last-visible.first+1,index,visible.unit>visible.w || crop)
        LaunchedEffect(vm.page,scene.pages) {
            val f=frame()
            if(vm.page !in f.first..f.last) camera=camera.copy(x=vm.page+.5f)
        }
        Scaffold(containerColor=CanvasBg) { padding ->
            Column(Modifier.padding(padding).fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    // Only this part scrolls, so Exportar stays on screen with narrow phones or large text.
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick={menu=true},contentPadding=PaddingValues(horizontal=6.dp)) { Text("CHROMA ▾",color=Lime,fontWeight=FontWeight.Black,letterSpacing=1.sp) }
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                            DropdownMenuItem(text={Text(stringResource(R.string.library))},onClick={menu=false;dialog="templates"})
                            DropdownMenuItem(text={Text(stringResource(R.string.from_reference))},onClick={menu=false;chooseReference()})
                            DropdownMenuItem(text={Text(stringResource(R.string.editor_gestures))},onClick={menu=false;dialog="gestures"})
                            if(!stories) DropdownMenuItem(text={Text(stringResource(R.string.format_value,scene.format.label))},enabled=!fixed,onClick={menu=false;clear();panel="format"})
                            DropdownMenuItem(text={Text(stringResource(R.string.automatic_design))},onClick={menu=false;clear();panel="auto"})
                            DropdownMenuItem(text={Text(stringResource(R.string.new_canvas))},onClick={menu=false;create()})
                            DropdownMenuItem(text={Text(stringResource(R.string.new_automatic_project))},onClick={
                                menu=false; automatic()
                            })
                            if(!scene.free) DropdownMenuItem(text={Text(stringResource(R.string.edit_in_free_studio))},onClick={menu=false;commit(scene.copy(free=true))})
                            DropdownMenuItem(text={Text(stringResource(R.string.privacy_and_licenses))},onClick={menu=false;dialog="about"})
                        }
                    }

                    IconButton(modifier=Modifier.described(R.string.undo),enabled=vm.history.isNotEmpty() && !busy,onClick={
                        travel(false)
                    }){Text("↶",fontSize=26.sp)}
                    IconButton(modifier=Modifier.described(R.string.redo),enabled=vm.redo.isNotEmpty() && !busy,onClick={
                        travel(true)
                    }){Text("↷",fontSize=26.sp)}
                    TextButton(enabled=!busy,onClick=library,contentPadding=PaddingValues(horizontal=6.dp)) { Text(stringResource(R.string.projects),color=Color.White) }
                    }
                    Button(enabled=!busy,onClick={if(stories && scene.pages>1) showExport=true else request(null)},
                        contentPadding=PaddingValues(horizontal=12.dp)) {Text(stringResource(R.string.export),softWrap=false)}
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=8.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={dialog="video"}) { Text(if(vm.page in scene.videos) stringResource(R.string.edit_video) else stringResource(R.string.add_video_short)) }
                    TextButton(onClick={dialog="photos"}) { Text(stringResource(R.string.photos_count,album.images.size),color=Lime) }
                    TextButton(onClick={dialog="preview"}) { Text(stringResource(R.string.preview)) }
                    if(stories) TextButton(onClick={ui.storyGuides=!ui.storyGuides}) {
                        Text(if(ui.storyGuides) stringResource(R.string.hide_guides) else stringResource(R.string.show_guides))
                    }
                    TextButton(enabled=scene.pages<12,onClick={appendPage()}) { Text(stringResource(R.string.add_page_short)) }
                }
                if(crop) Text(stringResource(R.string.crop_hint),color=Lime,fontSize=13.sp)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xff191a1d)).clipToBounds()
                    .padding(horizontal=10.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
                    CarouselCanvas(editor,preview)
                    // Over the canvas, so that messages never cover the tools.
                    SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(stories && scene.pages==1) Text(stringResource(R.string.stories),color=Lime,modifier=Modifier.padding(end=8.dp))
                    if(scene.pages==1 && !stories) TextButton(enabled=!fixed,onClick={clear();panel="format"}) {Text(scene.format.label,color=Lime)}
                    if(scene.pages>1) {
                    TextButton(enabled=vm.page>0,onClick={jump(vm.page-1)},modifier=Modifier.width(44.dp),contentPadding=PaddingValues(0.dp)) { Text("‹",fontSize=24.sp) }
                    Text("${vm.page+1} / ${scene.pages}",fontSize=13.sp)
                    TextButton(enabled=vm.page+1<scene.pages,onClick={jump(vm.page+1)},modifier=Modifier.width(44.dp),contentPadding=PaddingValues(0.dp)) { Text("›",fontSize=24.sp) }
                    }
                    // Tight padding keeps every action on one line on 360 dp phones.
                    val compact=PaddingValues(horizontal=6.dp)
                    // Takes the space left by the others and shrinks its label if that is not enough.
                    Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) {
                        TextButton(onClick={grid=when(grid){0->3;3->4;else->0}},contentPadding=compact) {
                            Text(if(grid==0) stringResource(R.string.guides) else "${grid}×$grid",maxLines=1,softWrap=false,
                                autoSize=TextAutoSize.StepBased(minFontSize=9.sp,maxFontSize=14.sp,stepSize=.5.sp))
                        }
                    }
                    TextButton(onClick={camera=CarouselCamera(scene.pages/2f,ratio/2,1f/scene.pages)},contentPadding=compact){Text(stringResource(R.string.fit),softWrap=false)}
                    TextButton(onClick={dialog="layers"},contentPadding=compact){Text(stringResource(R.string.layers),softWrap=false)}
                }
                if(panel=="pages") CarouselStrip(scene,album,vm.page,!fixed,{vm.page=it;camera=camera.copy(x=it+.5f)}) { from,to ->
                    val order=(0 until scene.pages).toMutableList()
                    order.add(to,order.removeAt(from))
                    commit(scene.sequence(order));jump(to);panel="pages"
                }
                EditorPanels(editor,Pickers(automatic,
                    photo={insert.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))},
                    vector={vectorPicker.launch(arrayOf("image/svg+xml","application/xml","text/xml"))}))
            }
            if(busy) Box(Modifier.fillMaxSize().clickable { },contentAlignment=Alignment.Center) {
                Column(horizontalAlignment=Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    if(vm.exporting) Button(onClick=vm::cancelExport) { Text(stringResource(R.string.cancel_export)) }
                }
            }
        }
    }
}

@Composable
private fun CarouselStrip(scene:Scene,album:Album,current:Int,enabled:Boolean,select:(Int)->Unit,move:(Int,Int)->Unit) {
    var target by remember(scene) { mutableIntStateOf(-1) }
    Column(horizontalAlignment=Alignment.CenterHorizontally) {
        Text(if(enabled) stringResource(R.string.reorder_hint) else stringResource(R.string.reorder_locked),fontSize=12.sp)
        Row(Modifier.padding(8.dp).fillMaxWidth().pointerInput(scene,enabled) {
            if(!enabled) return@pointerInput
            var from=-1
            fun page(x:Float)=(x*scene.pages/size.width).toInt().coerceIn(0,scene.pages-1)
            detectDragGesturesAfterLongPress(onDragStart={from=page(it.x);target=from},
                onDragCancel={target=-1},onDragEnd={
                    if(from>=0 && target>=0 && from!=target) move(from,target)
                    target=-1
                }) { change,_ -> change.consume();target=page(change.position.x) }
        }) {
            repeat(scene.pages) { index ->
                Column(Modifier.weight(1f).clickable { select(index) },horizontalAlignment=Alignment.CenterHorizontally) {
                    Canvas(Modifier.heightIn(max=76.dp).aspectRatio(1f/scene.format.height)) {
                        renderer.draw(drawContext.canvas.nativeCanvas,size.width,scene,index,album.images::get)
                    }
                    Text("${index+1}",color=if(target==index) Color.Magenta else if(current==index) Lime else Color.White,fontSize=12.sp)
                }
            }
        }
    }
}
