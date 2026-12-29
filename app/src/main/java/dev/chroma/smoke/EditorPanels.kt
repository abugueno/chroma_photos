package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

class Pickers(val automatic:()->Unit,val photo:()->Unit,val vector:()->Unit)

@Composable
fun EditorPanels(editor:Editor,pick:Pickers) {
    with(editor) {
        Surface(color=Panel,shape=androidx.compose.foundation.shape.RoundedCornerShape(topStart=22.dp,topEnd=22.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(max=210.dp).verticalScroll(rememberScrollState()).padding(vertical=6.dp)) {
            if(panel!="" && panel!="more") {
                Row(Modifier.fillMaxWidth().padding(horizontal=15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(when(panel) {
                        "decor" -> "Recortes y stickers"; "format" -> "Formato"; "shape" -> "Formas"; "mask" -> "Máscaras"; "texture" -> "Texturas"
                        "strip" -> "Álbum"; "exchange" -> "Intercambiar"; "pages" -> "Páginas"; "align" -> "Alinear y distribuir"; "size" -> "Transformar"
                        "bg" -> "Fondo"; "auto" -> "Diseño automático"; "add" -> "Añadir"; else -> "Estudio"
                    },fontWeight=FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick={panel=""}){Text("Listo")}
                }
                ToolPanel(editor,pick)
            } else if(node!=null) SelectionTools(editor,node)
            else CreateTools(editor,pick)
        }
        }
    }
}

@Composable
private fun ToolPanel(editor:Editor,pick:Pickers) {
    with(editor) {
        when(panel) {
            "decor" -> Tools {
                listOf(Cut.TORN,Cut.TAPE,Cut.BURST,Cut.HEART,Cut.SPARK,Cut.STAR).forEach { shape ->
                    Tool(shape.title) {
                        val base=graphicNode(Kind.SHAPE,shape)
                        val paper=shape==Cut.TORN || shape==Cut.TAPE
                        val w=if(paper) .6f else .26f
                        val h=when(shape){Cut.TAPE->.13f;Cut.TORN->.27f;else->w}
                        add(base.copy(x=vm.page+.5f-w/2,y=(scene.format.height-h)/2,w=w,h=h,
                            ink=if(paper) 0xfff4e3bf.toInt() else base.ink,opacity=if(shape==Cut.TAPE) .72f else 1f,tilt=if(paper) -7f else 0f))
                    }
                }
            }
            "bg" -> Tools {
                Tool("Esta página",true){dialog="pageColor"}
                Tool("Todo el carrusel"){dialog="bg"}
                Tool("Textura"){panel="texture"}
            }
            "format" -> Tools { Format.entries.forEach { f -> Tool(f.label,scene.format==f,!fixed) { commit(scene.reframe(f)) } } }
            "shape","mask" -> Tools {
                if(panel=="mask" && node?.kind==Kind.PHOTO && ids.size==1) {
                    Tool("Dibujar",true){dialog="draw"}
                    if(node.contour.isNotEmpty()) Tool("Quitar máscara"){change(node.copy(contour=emptyList()))}
                }
                Cut.entries.forEach { cut ->
                Tool(cut.title,panel=="mask" && node?.cut==cut && node.contour.isEmpty()) {
                    if(panel=="shape") add(graphicNode(Kind.SHAPE,cut)) else edit { it.copy(cut=cut,contour=emptyList()) }
                }
            } }
            "texture" -> Tools { listOf("Papel","Rayado","Arañazos").forEachIndexed { i,name ->
                Tool(name){add(graphicNode(Kind.PAPER).copy(font=i))}
            } }
            "strip" -> AlbumStrip(album,{placePhoto(it)},{photo,pos ->
                if(stripDrag==null) tick()
                stripDrag=photo to pos
            }) { dropped ->
                val current=stripDrag
                stripDrag=null
                if(dropped && current!=null) {
                    val p=current.second-canvasOrigin
                    val f=frame()
                    val at=Offset(f.worldX(p.x),f.worldY(p.y))
                    if(p.x in 0f..f.w && p.y in 0f..f.h && at.x in 0f..scene.pages.toFloat() && at.y in 0f..ratio) {
                        vm.page=f.page(p.x)
                        placePhoto(current.first,at)
                        tick()
                    }
                }
            }
            "exchange" -> Text("Arrastra sobre otra foto o tócala para intercambiar. Se conservan los marcos.",
                Modifier.padding(horizontal=16.dp),fontSize=13.sp,lineHeight=17.sp)
            "pages" -> Tools {
                Tool("Duplicar",enabled=scene.pages<12 && !fixed) {
                    val order=(0 until scene.pages).toMutableList()
                    val dest=vm.page+1
                    order.add(dest,vm.page)
                    commit(scene.sequence(order));jump(dest);panel="pages"
                }
                Tool("Añadir al final",enabled=scene.pages<12) {
                    appendPage()
                }
                Tool("Eliminar actual",enabled=scene.pages>1 && !fixed) {dialog="remove"}
                if(scene.mode!=ProjectMode.STORY) Tool("Formato",enabled=!fixed){panel="format"}
            }
            "align" -> Tools {
                listOf("Izquierda","Centro X","Derecha","Arriba","Centro Y","Abajo","Distribuir X","Distribuir Y").forEach { mode ->
                    Tool(mode,enabled=!mode.startsWith("Distribuir") || ids.size>2) {
                        vm.save();vm.draft=draft.copy(scene=scene.arrange(ids,mode,vm.page))
                    }
                }
            }
            "size" -> if(node!=null) {
                Tools {
                    Tool("−5°"){edit { it.copy(tilt=it.tilt-5f) }}
                    Tool("+5°"){edit { it.copy(tilt=it.tilt+5f) }}
                    Tool("Más ancho"){edit { it.resized((it.w*1.1f).coerceAtMost(12f)) }}
                    Tool("Menos ancho"){edit { it.resized((it.w/1.1f).coerceAtLeast(.03f)) }}
                    Tool("Más alto"){edit { it.copy(h=(it.h*1.1f).coerceAtMost(4f)) }}
                    Tool("Menos alto"){edit { it.copy(h=(it.h/1.1f).coerceAtLeast(.03f)) }}
                }
                var alpha by remember(index,node.opacity){mutableFloatStateOf(node.opacity)}
                Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("Opacidad  ${(alpha*100).toInt()} %",fontSize=13.sp)
                    Slider(alpha,{alpha=it},Modifier.weight(1f),onValueChangeFinished={edit { it.copy(opacity=alpha) }})
                }
            }
            "auto" -> {
                Text(if(fixed) "Desbloquea las capas para recomponer." else if(album.photos.isEmpty()) "Añade una foto al lienzo."
                    else "Recompone las fotos del proyecto. Sustituye el diseño y los gráficos. Puedes deshacerlo.",
                    Modifier.padding(horizontal=16.dp),fontSize=12.sp,lineHeight=16.sp)
                Tools {
                    Tool("Dirección artística",true,canGenerate){dialog="direction"}
                    Tool("Otra versión",enabled=if(fixed) !scene.free && scene.nodes.count { !it.locked }>1 else canGenerate){
                        val choices=Editorial.entries.filter { it.available(album.photos.size) }
                        val nextStyle=if(fixed) draft.style else choices[(choices.indexOfFirst { it.code==draft.style }+1)%choices.size].code
                        clear();work { vm.compose(scene.pages,nextStyle,draft.round+1) }
                    }
                    listOf("Retícula","Collage","Tira").forEachIndexed { i,name ->
                        Tool(name,enabled=canGenerate && album.photos.size>i) {
                            clear();work { vm.compose(scene.pages,0,draft.round,i>0,i==2) }
                        }
                    }
                    listOf("Papel","Tinta","Croma").forEachIndexed { i,name ->
                        Tool(name,enabled=canGenerate){clear();work { vm.compose(scene.pages,i,draft.round) }}
                    }
                    Tool("Nuevo automático"){pick.automatic()}
                }
            }
        }
    }
}

@Composable
private fun SelectionTools(editor:Editor,node:Node) {
    with(editor) {
        var effects by rememberSaveable(vm.project,index){mutableStateOf(false)}
        if(effects) EffectEditor(scene,index,vm.page,album,{effects=false}){change(it);effects=false}
        val singlePhoto=editable && (ids.size==1 || node.isPhotoSlot) && node.kind==Kind.PHOTO
        val canSwap=singlePhoto && scene.nodes.count { it.kind==Kind.PHOTO && !it.hidden && !it.locked }>1
        Dock {
            DockItem(Glyph.Done,if(crop) "Hecho" else "Listo",true){if(crop) cropTarget=-1 else clear()}
            if(crop) {
                DockItem(Glyph.Plus,"Acercar"){change(node.copy(zoom=(node.zoom+.25f).coerceAtMost(4f)));cropTarget=index}
                DockItem(Glyph.Minus,"Alejar"){change(node.copy(zoom=(node.zoom-.25f).coerceAtLeast(1f)));cropTarget=index}
                DockItem(Glyph.Center,"Centrar"){change(node.copy(panX=0f,panY=0f));cropTarget=index}
            } else {
                if(editable && node.isPhotoSlot && !multi) {
                    DockItem(Glyph.Photo,if(singlePhoto) "Cambiar foto" else "Poner foto"){dialog="slot"}
                    if(singlePhoto) DockItem(Glyph.Crop,"Recortar"){cropTarget=index;panel=""}
                } else if(singlePhoto) {
                    DockItem(Glyph.Crop,"Recortar"){cropTarget=index;panel=""}
                    DockItem(Glyph.Adjust,"Efectos"){effects=true}
                    if(canSwap) DockItem(Glyph.Swap,"Cambiar"){panel="exchange"}
                    else DockItem(Glyph.Rotate,"Girar"){change(node.copy(turns=(node.turns+1)%4))}
                } else if(editable) {
                    if(ids.size==1) {
                        if(node.kind==Kind.TEXT) DockItem(Glyph.Type,"Editar"){dialog="edit"}
                        DockItem(Glyph.Color,"Color"){dialog="ink"}
                    }
                    DockItem(Glyph.Move,"Ajustes"){panel="size"}
                } else DockItem(Glyph.Unlock,"Desbloquear"){
                    commit(scene.copy(nodes=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=false) else n }),index)
                }
                DockItem(Glyph.More,if(panel=="more") "Menos" else "Más",panel=="more"){
                    panel=if(panel=="more") "" else "more"
                }
            }
        }
        if(panel=="more" && !crop) {
        if(editable) Dock {
            if(singlePhoto) {
                if(canSwap && !node.isPhotoSlot) DockItem(Glyph.Rotate,"Girar"){change(node.copy(turns=(node.turns+1)%4))}
                DockItem(Glyph.Mask,"Máscara"){panel="mask"}
                DockItem(Glyph.Move,"Ajustes"){panel="size"}
            }
            DockItem(Glyph.Copy,"Duplicar"){paste(scene.nodes.filterIndexed { i,_ -> i in ids },album,true)}
            DockItem(Glyph.Trash,"Eliminar"){commit(scene.copy(free=true,nodes=scene.nodes.filterIndexed { i,_ -> i !in ids }))}
        }
        FlowRow(Modifier.padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            Tool(if(multi) "Selección · ${ids.size}" else "Selección",multi){multi=!multi;extras=emptySet()}
            if(ids.size>1 && editable) {
                val grouped=node.group!=0 && ids.all { scene.nodes[it].group==node.group }
                Tool(if(grouped) "Desagrupar" else "Agrupar") {
                    val group=if(grouped) 0 else (scene.nodes.maxOfOrNull { it.group } ?: 0)+1
                    edit { it.copy(group=group) }
                    multi=false; extras=emptySet()
                }
            }
            Tool(if(!editable) "Desbloquear" else "Bloquear"){
                val layers=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=editable) else n }
                commit(scene.copy(nodes=layers),index)
            }
            if(editable) {
                Tool(if(node.hidden) "Mostrar" else "Ocultar"){edit { it.copy(hidden=!it.hidden) }}
                Tool("Copiar"){vm.clipboard=scene.nodes.filterIndexed { i,_ -> i in ids } to album;message("Copiado en CHROMA")}
            }
        }
        if(editable) FlowRow(Modifier.padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            if((ids.size==1 || node.isPhotoSlot && !multi) && node.kind==Kind.PHOTO) {
                Tool("Punto focal"){dialog="focus"}
                Tool("Intercambiar",enabled=scene.nodes.count { it.kind==Kind.PHOTO && !it.locked }>1){dialog="swap"}
            } else if(ids.size==1 && !node.isPhotoSlot) {
                Tool("Color"){dialog="ink"}
                if(node.kind==Kind.SHAPE) Tool("Forma"){panel="mask"}
            }
            Tool("Alinear"){panel="align"}
            Tool("Al frente",enabled=!fixed){commit(scene.copy(nodes=scene.nodes.filterIndexed { i,_ -> i !in ids }+scene.nodes.filterIndexed { i,_ -> i in ids }))}
            Tool("Al fondo",enabled=!fixed){commit(scene.copy(nodes=scene.nodes.filterIndexed { i,_ -> i in ids }+scene.nodes.filterIndexed { i,_ -> i !in ids }))}
        }
        }
    }
}

@Composable
private fun CreateTools(editor:Editor,pick:Pickers) {
    with(editor) {
        Dock {
            DockItem(Glyph.Photo,"Foto",true){
                if(album.images.size>=24) message("Límite de 24 imágenes por proyecto")
                else pick.photo()
            }
            if(album.images.isNotEmpty()) DockItem(Glyph.Album,"Álbum"){panel="strip"}
            DockItem(Glyph.Type,"Texto"){dialog="text"}
            DockItem(Glyph.Pages,"Páginas"){panel="pages"}
            DockItem(Glyph.More,if(panel=="more") "Menos" else "Más",panel=="more"){
                panel=if(panel=="more") "" else "more"
            }
        }
        if(panel=="more") {
            Dock {
                DockItem(Glyph.Sticker,"Stickers"){panel="decor"}
                DockItem(Glyph.Shapes,"Forma"){panel="shape"}
                DockItem(Glyph.Color,"Fondo"){panel="bg"}
                DockItem(Glyph.Texture,"Textura"){panel="texture"}
                DockItem(Glyph.Vector,"SVG"){
                    if(album.images.size>=24) message("Límite de 24 imágenes por proyecto")
                    else pick.vector()
                }
            }
            Tools {
                Tool("Diseño editorial"){panel="auto"}
                vm.clipboard?.let { clip -> Tool("Pegar"){paste(clip.first,clip.second,false)} }
            }
        }
    }
}
