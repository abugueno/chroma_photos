package dev.chroma.smoke

import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.focus.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.*

val Lime=Color(0xffd5fa74)
val Panel=Color(0xff202123)
val CanvasBg=Color(0xff101113)

@Composable
fun Tools(content: @Composable RowScope.()->Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal=10.dp),
        horizontalArrangement=Arrangement.spacedBy(4.dp),verticalAlignment=Alignment.CenterVertically,content=content)
}

@Composable
// "on" only highlights it. "selected" also tells screen readers, for options that can be on or off.
fun Tool(label:String,on:Boolean=false,enabled:Boolean=true,selected:Boolean?=null,spoken:String?=null,action:()->Unit) {
    Surface(onClick=action,enabled=enabled,shape=RoundedCornerShape(12.dp),
        color=if(on) Lime else Color(0xff303135),modifier=Modifier.padding(vertical=4.dp).height(42.dp)
            .semantics { if(selected!=null) this.selected=selected; if(spoken!=null) contentDescription=spoken }) {
        Box(Modifier.padding(horizontal=13.dp),contentAlignment=Alignment.Center) {
            Text(label,color=if(!enabled) Color.Gray else if(on) Color.Black else Color.White,
                fontSize=13.sp,fontWeight=FontWeight.Medium,maxLines=1)
        }
    }
}

@Composable
fun Colors(initial:Int,title:String,close:()->Unit,accept:(Int)->Unit) {
    var hex by rememberSaveable { mutableStateOf("%06X".format(initial and 0xffffff)) }
    val color=hex.takeIf { it.length==6 }?.toIntOrNull(16)?.or(0xff000000.toInt())
    AlertDialog(onDismissRequest=close,title={Text(title)},text={
        Column {
            listOf("FFFCF4","E9DFCA","C99977","A54F39","151619","FFFFFF","E5FA79","A7C6A1","226C60","152F38",
                "F7B9C9","FC613F","FFBE45","819DF1","68419B").chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                    row.forEach { value ->
                        Box(Modifier.padding(4.dp).size(36.dp).background(Color(value.toLong(16) or 0xff000000L),CircleShape)
                            .border(if(hex==value) 3.dp else 1.dp,Color.Gray,CircleShape)
                            .clickable { hex=value }.described(R.string.color_value,value).semantics { selected=hex==value })
                    }
                }
            }
            OutlinedTextField(hex,{hex=it.filter { c -> c.isDigit() || c.uppercaseChar() in 'A'..'F' }.take(6).uppercase()},
                label={Text(stringResource(R.string.hex_color))},leadingIcon={Text("#")},singleLine=true)
        }
    },confirmButton={TextButton(enabled=color!=null,onClick={color?.let(accept)}){Text(stringResource(R.string.apply))}},
        dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}

@Composable
fun TextInput(initial:Node?,close:()->Unit,accept:(String,Int,Float,String)->Unit) {
    var text by rememberSaveable { mutableStateOf(initial?.text.orEmpty()) }
    var font by rememberSaveable { mutableIntStateOf(initial?.font ?: 0) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    val focus=remember { FocusRequester() }
    val context=androidx.compose.ui.platform.LocalContext.current
    val scope=rememberCoroutineScope()
    var typeKey by rememberSaveable { mutableStateOf(initial?.typeKey.orEmpty()) }
    var keys by remember { mutableStateOf(ImportedFonts.keys) }
    var invalid by remember { mutableStateOf(false) }
    val picker=androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            try {
                typeKey=withContext(Dispatchers.IO) {
                    requireNotNull(context.contentResolver.openInputStream(uri)).use { ImportedFonts.install(it) }
                }
                keys=ImportedFonts.keys
                invalid=false
            } catch(e:Exception) { if(e is CancellationException) throw e;invalid=true }
        }
    }
    androidx.compose.ui.window.Dialog(close,androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=CanvasBg) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal=16.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick=close){Text(stringResource(R.string.cancel))}
                    Spacer(Modifier.weight(1f))
                    Button(enabled=text.isNotBlank(),onClick={accept(text,font,scale,typeKey)}){Text(stringResource(R.string.apply))}
                }
                OutlinedTextField(text,{text=it.take(500)},Modifier.fillMaxWidth().focusRequester(focus),
                    textStyle=MaterialTheme.typography.bodyLarge.copy(fontSize=(23*scale).sp,lineHeight=(28*scale).sp,
                        fontFamily=ImportedFonts[typeKey]?.let { FontFamily(it) } ?: Lettering.entries[font].compose),maxLines=3,placeholder={Text(stringResource(R.string.write_title))})
                LaunchedEffect(Unit) { if(initial==null) focus.requestFocus() }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.size_value,(scale*100).toInt()),fontSize=13.sp)
                    Slider(scale,{scale=it},Modifier.weight(1f).padding(start=12.dp),valueRange=.5f..2f)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(if(typeKey.isEmpty()) stringResource(Lettering.entries[font].title) else stringResource(R.string.imported),Modifier.weight(1f),color=Lime)
                    TextButton(onClick={picker.launch(arrayOf("*/*"))}){Text("+ TTF / OTF")}
                }
                if(invalid) Text(stringResource(R.string.invalid_font))
                val manager=androidx.compose.ui.platform.LocalFocusManager.current
                LazyVerticalGrid(GridCells.Fixed(2),Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(8.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp),contentPadding=PaddingValues(bottom=16.dp)) {
                    items(Lettering.entries.size+keys.size) { pos ->
                        val key=keys.getOrNull(pos).orEmpty()
                        val i=(pos-keys.size).coerceAtLeast(0)
                        val face=Lettering.entries[i]
                        val selected=typeKey==key && (key.isNotEmpty() || font==i)
                        Surface(onClick={typeKey=key;font=i;manager.clearFocus()},modifier=Modifier.semantics { this.selected=selected },color=if(selected) Lime else Panel,
                            contentColor=if(selected) Color.Black else Color.White,shape=RoundedCornerShape(14.dp)) {
                            Column(Modifier.padding(12.dp)) {
                                Text(text.trim().ifBlank { "Aa  Abc" },fontFamily=ImportedFonts[key]?.let { FontFamily(it) } ?: face.compose,fontSize=22.sp,
                                    maxLines=1,overflow=TextOverflow.Ellipsis)
                                Text(if(key.isEmpty()) stringResource(face.title) else stringResource(R.string.imported_number,pos+1),fontSize=12.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NewStudio(close:()->Unit,create:(Format,Int,ProjectMode)->Unit) {
    var format by rememberSaveable { mutableStateOf(Format.PORTRAIT) }
    var pages by rememberSaveable { mutableIntStateOf(1) }
    var mode by rememberSaveable { mutableStateOf(ProjectMode.CAROUSEL) }
    AlertDialog(onDismissRequest=close,title={Text(stringResource(R.string.new_canvas))},text={
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Tool(stringResource(R.string.carousel),mode==ProjectMode.CAROUSEL,selected=mode==ProjectMode.CAROUSEL) { mode=ProjectMode.CAROUSEL }
                Tool(stringResource(R.string.story),mode==ProjectMode.STORY,selected=mode==ProjectMode.STORY) { mode=ProjectMode.STORY }
            }
            if(mode==ProjectMode.CAROUSEL) Text(stringResource(R.string.canvas_format))
            if(mode==ProjectMode.CAROUSEL) Format.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    row.forEach { f -> Tool(f.label,format==f,selected=format==f) { format=f } }
                }
            }
            val target=if(mode==ProjectMode.STORY) Format.STORY else format
            Text("${target.widthPx} × ${target.heightPx} px",Modifier.padding(vertical=10.dp))
            if(mode==ProjectMode.CAROUSEL) Row(verticalAlignment=Alignment.CenterVertically) {
                Tool("−",enabled=pages>1){pages--}
                Text(" "+pluralStringResource(R.plurals.page_count,pages,pages)+" ",Modifier.padding(horizontal=6.dp))
                Tool("+",enabled=pages<12){pages++}
            }
        }
    },confirmButton={Button(onClick={if(mode==ProjectMode.STORY) create(Format.STORY,1,mode) else create(format,pages,mode)}){Text(stringResource(R.string.create_canvas))}},
        dismissButton={TextButton(onClick=close){Text(stringResource(R.string.cancel))}})
}
