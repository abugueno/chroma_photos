package dev.chroma.smoke

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*

class Pickers(val automatic:()->Unit,val photo:()->Unit,val vector:()->Unit)

@Composable
fun EditorPanels(editor:Editor,pick:Pickers) {
    with(editor) {
        Surface(color=skin.panel,shape=androidx.compose.foundation.shape.RoundedCornerShape(topStart=22.dp,topEnd=22.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(max=210.dp).verticalScroll(rememberScrollState()).padding(vertical=6.dp)) {
            if(panel!="" && panel!="more") {
                Row(Modifier.fillMaxWidth().padding(horizontal=15.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(when(panel) {
                        "decor" -> stringResource(R.string.cutouts_and_stickers); "format" -> stringResource(R.string.format); "shape" -> stringResource(R.string.shapes); "mask" -> stringResource(R.string.masks); "texture" -> stringResource(R.string.textures)
                        "strip" -> stringResource(R.string.album); "exchange" -> stringResource(R.string.exchange); "pages" -> stringResource(R.string.pages); "align" -> stringResource(R.string.align_and_distribute); "size" -> stringResource(R.string.transform)
                        "bg" -> stringResource(R.string.background); "auto" -> stringResource(R.string.automatic_design); "add" -> stringResource(R.string.add); else -> stringResource(R.string.studio)
                    },fontWeight=FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    if(panel=="strip") TextButton(onClick={dialog="photos"}){Text(stringResource(R.string.photos_count,album.images.size),color=skin.ink)}
                    TextButton(onClick={panel=""}){Text(stringResource(R.string.done))}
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
                    Tool(stringResource(shape.title)) {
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
                Tool(stringResource(R.string.this_page),true){dialog="pageColor"}
                Tool(stringResource(R.string.whole_carousel)){dialog="bg"}
                Tool(stringResource(R.string.texture)){panel="texture"}
            }
            "format" -> Tools { Format.entries.forEach { f -> Tool(f.label,scene.format==f,!fixed,scene.format==f) { commit(scene.reframe(f)) } } }
            "shape","mask" -> Tools {
                if(panel=="mask" && node?.kind==Kind.PHOTO && ids.size==1) {
                    val drawn=node.contour.isNotEmpty()
                    Tool(stringResource(R.string.draw),drawn,selected=drawn){dialog="draw"}
                    if(node.contour.isNotEmpty()) Tool(stringResource(R.string.remove_mask)){change(node.copy(contour=emptyList()))}
                }
                Cut.entries.forEach { cut ->
                val used=panel=="mask" && node?.cut==cut && node.contour.isEmpty()
                Tool(stringResource(cut.title),used,selected=if(panel=="mask") used else null) {
                    if(panel=="shape") add(graphicNode(Kind.SHAPE,cut)) else edit { it.copy(cut=cut,contour=emptyList()) }
                }
            } }
            "texture" -> Tools { listOf(stringResource(R.string.paper),stringResource(R.string.lines),stringResource(R.string.scratches)).forEachIndexed { i,name ->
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
                    if(p.x in 0f..f.w && p.y in 0f..viewport.height.toFloat() && at.x in 0f..scene.pages.toFloat() && at.y in 0f..ratio) {
                        vm.page=f.page(p.x)
                        placePhoto(current.first,at)
                        tick()
                    }
                }
            }
            "exchange" -> {
                Text(stringResource(R.string.exchange_hint),
                    Modifier.padding(horizontal=16.dp),fontSize=13.sp,lineHeight=17.sp)
                // Also reaches photos on other pages and hidden ones.
                Tools { Tool(stringResource(R.string.choose_from_list),enabled=node?.kind==Kind.PHOTO && !node.locked){dialog="swap"} }
            }
            "pages" -> Tools {
                Tool(stringResource(R.string.duplicate),enabled=scene.pages<12 && !fixed) {
                    val order=(0 until scene.pages).toMutableList()
                    val dest=vm.page+1
                    order.add(dest,vm.page)
                    commit(scene.sequence(order));jump(dest);panel="pages"
                }
                Tool(stringResource(R.string.add_at_end),enabled=scene.pages<12) {
                    appendPage()
                }
                Tool(stringResource(R.string.delete_current),enabled=scene.pages>1 && !fixed) {dialog="remove"}
                if(scene.mode!=ProjectMode.STORY) Tool(stringResource(R.string.format),enabled=!fixed){panel="format"}
            }
            "align" -> Tools {
                Arrange.entries.forEach { mode ->
                    Tool(stringResource(mode.title),enabled=!mode.spreads || ids.size>2) {
                        vm.save();vm.draft=draft.copy(scene=scene.arrange(ids,mode,vm.page))
                    }
                }
            }
            "size" -> if(node!=null) {
                Tools {
                    Tool("−5°"){edit { it.copy(tilt=it.tilt-5f) }}
                    Tool("+5°"){edit { it.copy(tilt=it.tilt+5f) }}
                    Tool(stringResource(R.string.wider)){edit { it.resized((it.w*1.1f).coerceAtMost(12f)) }}
                    Tool(stringResource(R.string.narrower)){edit { it.resized((it.w/1.1f).coerceAtLeast(.03f)) }}
                    Tool(stringResource(R.string.taller)){edit { it.copy(h=(it.h*1.1f).coerceAtMost(4f)) }}
                    Tool(stringResource(R.string.shorter)){edit { it.copy(h=(it.h/1.1f).coerceAtLeast(.03f)) }}
                }
                var alpha by remember(index,node.opacity){mutableFloatStateOf(node.opacity)}
                Row(Modifier.padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(stringResource(R.string.opacity_value,(alpha*100).toInt()),fontSize=13.sp)
                    Slider(alpha,{alpha=it},Modifier.weight(1f),onValueChangeFinished={edit { it.copy(opacity=alpha) }})
                }
            }
            "auto" -> {
                Text(if(fixed) stringResource(R.string.recompose_locked) else if(album.photos.isEmpty()) stringResource(R.string.recompose_empty)
                    else stringResource(R.string.recompose_note),
                    Modifier.padding(horizontal=16.dp),fontSize=12.sp,lineHeight=16.sp)
                Tools {
                    Tool(stringResource(R.string.art_direction),true,canGenerate){dialog="direction"}
                    Tool(stringResource(R.string.another_version),enabled=if(fixed) !scene.free && scene.nodes.count { !it.locked }>1 else canGenerate){
                        val choices=Editorial.entries.filter { it.available(album.photos.size) }
                        val nextStyle=if(fixed) draft.style else choices[(choices.indexOfFirst { it.code==draft.style }+1)%choices.size].code
                        clear();work { vm.compose(scene.pages,nextStyle,draft.round+1) }
                    }
                    listOf(stringResource(R.string.style_grid),stringResource(R.string.style_collage),stringResource(R.string.style_strip)).forEachIndexed { i,name ->
                        Tool(name,enabled=canGenerate && album.photos.size>i) {
                            clear();work { vm.compose(scene.pages,0,draft.round,i>0,i==2) }
                        }
                    }
                    listOf(stringResource(R.string.paper),stringResource(R.string.style_ink),stringResource(R.string.style_chroma)).forEachIndexed { i,name ->
                        Tool(name,enabled=canGenerate){clear();work { vm.compose(scene.pages,i,draft.round) }}
                    }
                    Tool(stringResource(R.string.new_automatic)){pick.automatic()}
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
        val canSwap=singlePhoto && scene.nodes.count { it.kind==Kind.PHOTO && !it.locked }>1
        Dock {
            DockItem(Glyph.Done,if(crop) stringResource(R.string.finished) else stringResource(R.string.done),main=true){if(crop) cropTarget=-1 else clear()}
            if(crop) {
                DockItem(Glyph.Plus,stringResource(R.string.zoom_in)){change(node.copy(zoom=(node.zoom+.25f).coerceAtMost(4f)));cropTarget=index}
                DockItem(Glyph.Minus,stringResource(R.string.zoom_out)){change(node.copy(zoom=(node.zoom-.25f).coerceAtLeast(1f)));cropTarget=index}
                DockItem(Glyph.Center,stringResource(R.string.center)){change(node.copy(panX=0f,panY=0f));cropTarget=index}
            } else {
                if(editable && node.isPhotoSlot && !multi) {
                    DockItem(Glyph.Photo,if(singlePhoto) stringResource(R.string.change_photo) else stringResource(R.string.place_photo)){dialog="slot"}
                    if(singlePhoto) DockItem(Glyph.Crop,stringResource(R.string.crop)){cropTarget=index;panel=""}
                    if(canSwap) DockItem(Glyph.Swap,stringResource(R.string.exchange)){panel="exchange"}
                } else if(singlePhoto) {
                    DockItem(Glyph.Crop,stringResource(R.string.crop)){cropTarget=index;panel=""}
                    DockItem(Glyph.Adjust,stringResource(R.string.effects)){effects=true}
                    if(canSwap) DockItem(Glyph.Swap,stringResource(R.string.exchange)){panel="exchange"}
                    else DockItem(Glyph.Rotate,stringResource(R.string.rotate)){change(node.copy(turns=(node.turns+1)%4))}
                } else if(editable) {
                    if(ids.size==1) {
                        if(node.kind==Kind.TEXT) DockItem(Glyph.Type,stringResource(R.string.edit)){dialog="edit"}
                        DockItem(Glyph.Color,stringResource(R.string.color)){dialog="ink"}
                    }
                    DockItem(Glyph.Move,stringResource(R.string.transform)){panel="size"}
                } else DockItem(Glyph.Unlock,stringResource(R.string.unlock)){
                    commit(scene.copy(nodes=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=false) else n }),index)
                }
                DockItem(Glyph.More,if(panel=="more") stringResource(R.string.less) else stringResource(R.string.more),panel=="more"){
                    panel=if(panel=="more") "" else "more"
                }
            }
        }
        if(panel=="more" && !crop) {
        if(editable) Dock {
            if(singlePhoto) {
                if(canSwap && !node.isPhotoSlot) DockItem(Glyph.Rotate,stringResource(R.string.rotate)){change(node.copy(turns=(node.turns+1)%4))}
                DockItem(Glyph.Mask,stringResource(R.string.mask)){panel="mask"}
                DockItem(Glyph.Move,stringResource(R.string.transform)){panel="size"}
            }
            DockItem(Glyph.Copy,stringResource(R.string.duplicate)){paste(scene.nodes.filterIndexed { i,_ -> i in ids },album,true)}
            DockItem(Glyph.Trash,stringResource(R.string.delete)){commit(scene.withoutLayers(ids).copy(free=true))}
        }
        FlowRow(Modifier.padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            Tool(if(multi) stringResource(R.string.selection_count,ids.size) else stringResource(R.string.selection),multi,selected=multi){multi=!multi;extras=emptySet()}
            if(ids.size>1 && editable) {
                val grouped=node.group!=0 && ids.all { scene.nodes[it].group==node.group }
                Tool(if(grouped) stringResource(R.string.ungroup) else stringResource(R.string.group)) {
                    val group=if(grouped) 0 else (scene.nodes.maxOfOrNull { it.group } ?: 0)+1
                    edit { it.copy(group=group) }
                    multi=false; extras=emptySet()
                }
            }
            SafeArea(editor)
            Tool(if(!editable) stringResource(R.string.unlock) else stringResource(R.string.lock)){
                val layers=scene.nodes.mapIndexed { i,n -> if(i in ids) n.copy(locked=editable) else n }
                commit(scene.copy(nodes=layers),index)
            }
            if(editable) {
                Tool(if(node.hidden) stringResource(R.string.show) else stringResource(R.string.hide)){edit { it.copy(hidden=!it.hidden) }}
                Tool(stringResource(R.string.copy)){vm.clipboard=scene.nodes.filterIndexed { i,_ -> i in ids } to album;message(R.string.copied)}
            }
        }
        if(editable) FlowRow(Modifier.padding(horizontal=8.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            if((ids.size==1 || node.isPhotoSlot && !multi) && node.kind==Kind.PHOTO) {
                Tool(stringResource(R.string.focal_point)){dialog="focus"}
            } else if(ids.size==1 && !node.isPhotoSlot) {
                Tool(stringResource(R.string.color)){dialog="ink"}
                if(node.kind==Kind.SHAPE) Tool(stringResource(R.string.shape)){panel="mask"}
            }
            Tool(stringResource(R.string.align)){panel="align"}
            Tool(stringResource(R.string.to_front),enabled=!fixed){commit(scene.moveLayers(ids,toFront=true))}
            Tool(stringResource(R.string.to_back),enabled=!fixed){commit(scene.moveLayers(ids,toFront=false))}
        }
        }
    }
}

// Stories only. Also offered with a layer selected, which is when it helps to place it.
@Composable
private fun SafeArea(editor:Editor) {
    if(editor.scene.mode==ProjectMode.STORY) Tool(stringResource(if(editor.ui.storyGuides) R.string.hide_guides else R.string.show_guides)) {
        editor.ui.storyGuides=!editor.ui.storyGuides
    }
}

@Composable
private fun CreateTools(editor:Editor,pick:Pickers) {
    with(editor) {
        Dock {
            DockItem(Glyph.Photo,stringResource(R.string.add_photo)){
                if(album.images.size>=24) message(R.string.image_limit)
                else pick.photo()
            }
            DockItem(Glyph.Video,if(vm.page in scene.videos) stringResource(R.string.edit_video) else stringResource(R.string.add_video_short)){dialog="video"}
            DockItem(Glyph.Type,stringResource(R.string.text)){dialog="text"}
            DockItem(Glyph.Album,stringResource(R.string.album)){if(album.images.isEmpty()) dialog="photos" else panel="strip"}
            DockItem(Glyph.More,if(panel=="more") stringResource(R.string.less) else stringResource(R.string.more),panel=="more"){
                panel=if(panel=="more") "" else "more"
            }
        }
        if(panel=="more") {
            Dock {
                DockItem(Glyph.Sticker,stringResource(R.string.stickers)){panel="decor"}
                DockItem(Glyph.Shapes,stringResource(R.string.shape)){panel="shape"}
                DockItem(Glyph.Color,stringResource(R.string.background)){panel="bg"}
                DockItem(Glyph.Texture,stringResource(R.string.texture)){panel="texture"}
                DockItem(Glyph.Vector,"SVG"){
                    if(album.images.size>=24) message(R.string.image_limit)
                    else pick.vector()
                }
            }
            Tools {
                Tool(stringResource(R.string.automatic_design)){panel="auto"}
                SafeArea(editor)
                vm.clipboard?.let { clip -> Tool(stringResource(R.string.paste)){paste(clip.first,clip.second,false)} }
            }
        }
    }
}
