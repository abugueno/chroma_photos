package dev.chroma.smoke

import android.graphics.Bitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
        Appearance.init(applicationContext)
        // Before the interface: a picker result left over from a closed process would otherwise get ahead of it.
        studio.start()
        setContent {
            ChromaTheme {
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
        if(folder!=null) vm.export(folder,exportPage,exportProject)
    }
    val backup = rememberLauncherForActivityResult(CreateDocument("application/zip")) { if (it != null) vm.backup(it) }
    val backupAll = rememberLauncherForActivityResult(OpenDocumentTree()) { if (it != null) vm.backupAll(it) }
    val restore = rememberLauncherForActivityResult(OpenMultipleDocuments()) { if (it.isNotEmpty()) vm.restore(it) }
    vm.bulkReport?.let { (title,text) ->
        AlertDialog(onDismissRequest={vm.bulkReport=null},title={Text(title)},
            text={Text(text,Modifier.verticalScroll(rememberScrollState()))},
            confirmButton={TextButton(onClick={vm.bulkReport=null}) { Text(stringResource(R.string.close)) }})
    }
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
        backupAll={library=false;backupAll.launch(null)},
        restore={library=false;restore.launch(arrayOf("application/zip","application/x-zip-compressed"))},
        duplicate={
            library=false
            vm.duplicate()
        })
    vm.opening?.let { title ->
        androidx.activity.compose.BackHandler { }
        Column(Modifier.fillMaxSize().background(skin.bg),horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.Center) {
            CircularProgressIndicator(color=skin.accent)
            Text(stringResource(R.string.opening_project),Modifier.padding(16.dp),fontWeight=FontWeight.Bold)
            Text(title,color=skin.accent)
        }
        return
    }
    if(create) NewStudio({create=false}) { format,pages,mode ->
        create=false
        vm.work(true) { vm.create(Album(emptyList(),emptyList()),Scene(pages,0xfffffcf4.toInt(),emptyList(),0,format,free=true,mode=mode)) }
    }
    if(draft==null || album==null) {
        Scaffold(snackbarHost={SnackbarHost(snackbar)},containerColor=skin.bg) { padding ->
            Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(20.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                val bulk=vm.bulk
                if(bulk!=null) {
                    LongWork()
                    BulkCard(vm,bulk)
                } else if(vm.busy || !vm.ready) CircularProgressIndicator(color=skin.accent)
                else {
                    Text("CHROMA",fontWeight=FontWeight.Black,color=skin.accent,letterSpacing=2.sp)
                    Text(stringResource(R.string.what_to_create),style=MaterialTheme.typography.headlineSmall,
                        modifier=Modifier.padding(vertical=20.dp))
                    MainButton(onClick={picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))}) { Text(stringResource(R.string.choose_photos)) }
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
        confirmButton={MainButton(onClick={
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
        confirmButton = { MainButton(onClick = { vm.pending = emptyList(); vm.import(files) }) { Text(stringResource(R.string.import_photos)) } },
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
        EditorDialogs(editor)
        // As newer Android versions do. On older ones Back closed the screen and cancelled the work.
        val activity=androidx.activity.compose.LocalActivity.current
        BackHandler(enabled=busy) { activity?.moveTaskToBack(true) }
        BackHandler(enabled=panel!="" || node!=null) {
            if(panel!="") panel="" else if(crop) cropTarget=-1 else clear()
        }
        // The progress card covers the editor, so Back has nothing to close there.
        if(vm.exportProgress!=null || vm.bulk!=null) LongWork()
        DisposableEffect(panel) { onDispose { stripDrag=null } }
        val visible=frame()
        val preview=previewImages(album,scene,visible.first,visible.last-visible.first+1,index,visible.unit>visible.w || crop)
        LaunchedEffect(vm.page,scene.pages) {
            val f=frame()
            if(vm.page !in f.first..f.last) camera=camera.copy(x=vm.page+.5f)
        }
        Scaffold(containerColor=skin.bg) { padding ->
            Column(Modifier.padding(padding).fillMaxSize(),horizontalAlignment=Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=8.dp)) {
                val slot=if(maxWidth>=390.dp) 48.dp else 44.dp
                // Exportar shrinks its text before it takes the room of the menu.
                val exportWidth=maxWidth-slot*5
                Row(verticalAlignment=Alignment.CenterVertically) {
                    var menu by remember { mutableStateOf(false) }
                    BoxWithConstraints(Modifier.weight(1f)) {
                        // The name only appears when it fits. Every button stays on screen with narrow phones or large text.
                        if(maxWidth>=88.dp*LocalDensity.current.fontScale) TextButton(onClick={menu=true},contentPadding=PaddingValues(horizontal=4.dp)) {
                            Text("CHROMA ▾",color=skin.ink,fontWeight=FontWeight.Black,letterSpacing=1.sp,softWrap=false)
                        } else IconTool(Glyph.Menu,stringResource(R.string.menu)){menu=true}
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                            DropdownMenuItem(text={Text(stringResource(R.string.library))},onClick={menu=false;dialog="templates"})
                            DropdownMenuItem(text={Text(stringResource(R.string.from_reference))},onClick={menu=false;dialog="reference"})
                            DropdownMenuItem(text={Text(stringResource(R.string.editor_gestures))},onClick={menu=false;dialog="gestures"})
                            if(!stories) DropdownMenuItem(text={Text(stringResource(R.string.format_value,scene.format.label))},enabled=!fixed,onClick={menu=false;clear();panel="format"})
                            DropdownMenuItem(text={Text(stringResource(R.string.automatic_design))},onClick={menu=false;clear();panel="auto"})
                            DropdownMenuItem(text={Text(stringResource(R.string.new_canvas))},onClick={menu=false;create()})
                            DropdownMenuItem(text={Text(stringResource(R.string.new_automatic_project))},onClick={
                                menu=false; automatic()
                            })
                            if(!scene.free) DropdownMenuItem(text={Text(stringResource(R.string.edit_in_free_studio))},onClick={menu=false;commit(scene.copy(free=true))})
                            AppearanceChoice()
                            DropdownMenuItem(text={Text(stringResource(R.string.privacy_and_licenses))},onClick={menu=false;dialog="about"})
                        }
                    }
                    IconTool(Glyph.Undo,stringResource(R.string.undo),vm.history.isNotEmpty() && !busy,slot){travel(false)}
                    IconTool(Glyph.Redo,stringResource(R.string.redo),vm.redo.isNotEmpty() && !busy,slot){travel(true)}
                    IconTool(Glyph.Folder,stringResource(R.string.projects),!busy,slot,library)
                    IconTool(Glyph.Eye,stringResource(R.string.preview),width=slot){dialog="preview"}
                    MainButton(modifier=Modifier.widthIn(max=exportWidth),enabled=!busy,
                        onClick={if(stories && scene.pages>1) showExport=true else request(null)},contentPadding=PaddingValues(horizontal=12.dp)) {
                        Text(stringResource(R.string.export),maxLines=1,softWrap=false,autoSize=smallText(14))
                    }
                }
                }
                if(crop) Text(stringResource(R.string.crop_hint),color=skin.accent,fontSize=13.sp)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().weight(1f).background(skin.work).clipToBounds()
                    .padding(horizontal=10.dp,vertical=8.dp),contentAlignment=Alignment.Center) {
                    CarouselCanvas(editor,preview)
                    // Out of the way while a layer moves, which also frees the place to drop it for deletion.
                    if(!transforming && stripDrag==null) CanvasButtons(editor,Modifier.align(Alignment.BottomCenter))
                    // Over the canvas, so that messages never cover the tools.
                    SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter).padding(bottom=56.dp))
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
                val progress=vm.exportProgress
                val bulk=vm.bulk
                if(bulk!=null) BulkCard(vm,bulk)
                else if(progress==null) CircularProgressIndicator()
                // With one page there is nothing to count, and an empty bar looks stopped.
                else ProgressCard(stringResource(R.string.export_progress_page,progress.page+1,progress.format),
                    if(progress.total==1) null else progress.completed.toFloat()/progress.total,
                    if(progress.total==1) null else stringResource(R.string.export_progress_count,progress.completed,progress.total),
                    stringResource(R.string.cancel_export),vm::cancelExport)
            }
        }
    }
}

@Composable
private fun ProgressCard(title:String,done:Float?,detail:String?,cancelLabel:String,cancel:()->Unit) {
    Surface(shape=androidx.compose.foundation.shape.RoundedCornerShape(20.dp),shadowElevation=3.dp) {
        Column(Modifier.widthIn(max=300.dp).padding(20.dp),
            horizontalAlignment=Alignment.CenterHorizontally,
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(title)
            if(done==null) LinearProgressIndicator(Modifier.fillMaxWidth())
            else LinearProgressIndicator(progress={done},Modifier.fillMaxWidth())
            if(detail!=null) Text(detail)
            MainButton(onClick=cancel) { Text(cancelLabel) }
        }
    }
}

@Composable
private fun BulkCard(vm:Studio,bulk:BulkProgress) = ProgressCard(
    stringResource(if(bulk.restoring) R.string.restoring_count else R.string.backing_up_count,bulk.current,bulk.total),
    // With one there is nothing to count, and an empty bar looks stopped.
    if(bulk.total==1) null else (bulk.current-1f)/bulk.total,null,stringResource(R.string.cancel),vm::cancelBulk)

/** Back leaves the app without stopping the work, and the screen stays on. */
@Composable
private fun LongWork() {
    val activity=androidx.activity.compose.LocalActivity.current
    BackHandler { activity?.moveTaskToBack(true) }
    activity?.window?.let { KeepScreenOn(it) }
}

// Once the screen turns off, Android may pause a long export. It is set on the window and not on a view, because
// leaving the app and coming back made the flag of a view stay forever.
@Composable
private fun KeepScreenOn(window:android.view.Window) {
    DisposableEffect(window) {
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable
private fun AppearanceChoice() {
    val context=LocalContext.current
    HorizontalDivider()
    Column(Modifier.padding(horizontal=12.dp,vertical=8.dp)) {
        Text(stringResource(R.string.appearance),style=MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Appearance.entries.forEach { mode ->
                val on=Appearance.current==mode
                Tool(stringResource(mode.label),on,selected=on) { Appearance.choose(context,mode) }
            }
        }
    }
    HorizontalDivider()
}

// Shrinks a label that does not fit. The minimum does not grow with the system's text size.
@Composable
private fun smallText(size:Int)=TextAutoSize.StepBased(minFontSize=(9/LocalDensity.current.fontScale).sp,maxFontSize=size.sp,stepSize=.5.sp)

// Pages on the left and view options on the right, floating over the canvas.
@Composable
private fun CanvasButtons(editor:Editor,modifier:Modifier) {
    with(editor) { BoxWithConstraints(modifier.fillMaxWidth()) {
        val pill=RoundedCornerShape(24.dp)
        val slot=if(maxWidth>=380.dp) 48.dp else 44.dp
        val arrow=slot-4.dp
        // Very narrow screens add pages from the Pages panel, to leave room for the counter.
        val narrow=maxWidth<320.dp
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Surface(Modifier.weight(1f,fill=false),shape=pill,color=skin.panel,shadowElevation=3.dp) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(scene.pages>1) IconTool(Glyph.Previous,stringResource(R.string.previous),vm.page>0,arrow){jump(vm.page-1)}
                    else Spacer(Modifier.width(6.dp))
                    val open=panel=="pages"
                    val count="${vm.page+1} / ${scene.pages}"
                    val name="${stringResource(R.string.pages)}, $count"
                    fun toggle() { clear();if(!open) panel="pages" }
                    Box(Modifier.weight(1f,fill=false).height(48.dp).widthIn(min=slot).clip(pill)
                        .clickable(role=Role.Button,onClick=::toggle)
                        .semantics {
                            contentDescription=name
                            if(open) collapse { toggle();true } else expand { toggle();true }
                        },contentAlignment=Alignment.Center) {
                        Box(Modifier.height(32.dp).background(if(open) skin.picked else skin.soft,CircleShape)
                            .padding(horizontal=if(slot>44.dp) 11.dp else 6.dp),contentAlignment=Alignment.Center) {
                            Text(count,Modifier.clearAndSetSemantics { },color=if(open) skin.onPicked else skin.ink,
                                lineHeight=1.2.em,maxLines=1,softWrap=false,autoSize=smallText(13))
                        }
                    }
                    if(scene.pages>1) IconTool(Glyph.Next,stringResource(R.string.next),vm.page+1<scene.pages,arrow){jump(vm.page+1)}
                    if(!narrow) IconTool(Glyph.AddPage,stringResource(R.string.add_page_short),scene.pages<12,slot){appendPage()}
                }
            }
            Spacer(Modifier.width(6.dp))
            Surface(shape=pill,color=skin.panel,shadowElevation=3.dp) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    val name=stringResource(R.string.guides)
                    Box(Modifier.size(slot,48.dp).clip(CircleShape).clickable(role=Role.Button) { grid=when(grid){0->3;3->4;else->0} }
                        .semantics { contentDescription=if(grid==0) name else "$name, ${grid}×$grid" },contentAlignment=Alignment.Center) {
                        if(grid==0) GlyphIcon(Glyph.Grid,skin.ink,22.dp)
                        else Text("${grid}×$grid",Modifier.clearAndSetSemantics { },color=skin.accent,fontWeight=FontWeight.Bold,
                            lineHeight=1.2.em,maxLines=1,softWrap=false,autoSize=smallText(14))
                    }
                    IconTool(Glyph.Fit,stringResource(R.string.fit),width=slot){camera=CarouselCamera(scene.pages/2f,ratio/2,1f/scene.pages)}
                    IconTool(Glyph.Layers,stringResource(R.string.layers),width=slot){dialog="layers"}
                }
            }
        }
    } }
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
                    Text("${index+1}",color=if(target==index) Color.Magenta else if(current==index) skin.accent else skin.ink,fontSize=12.sp)
                }
            }
        }
    }
}
