package dev.chroma.smoke

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

internal enum class Glyph(val data:String) {
    Pages("M3 5H14V19H3Z M18 5H21V19H18"),
    Photo("M21 12V20H3V4H12 M3 17L9 11L14 16L17 13L21 17 M18 2V10 M14 6H22"),
    Album("M3 7H18V21H3Z M7 3H22V17 M3 18L9 12L13 16L15 14L18 17"),
    Type("M4 8V4H20V8 M12 4V20 M8 20H16"),
    More("M4 12H5 M11.5 12H12.5 M19 12H20"),
    Done("M3 12L9 18L21 5"),
    Crop("M6 2V18H22 M2 6H18V22"),
    Adjust("M3 6H8 M12 6H21 M8 4H12V8H8Z M3 17H13 M17 17H21 M13 15H17V19H13Z"),
    Swap("M3 8H21L16 3 M21 16H3L8 21"),
    Mask("M3 3H21V21H3Z M12 6A6 6 0 1 0 12 18A6 6 0 1 0 12 6Z"),
    Move("M12 2V22 M2 12H22 M8 6L12 2L16 6 M8 18L12 22L16 18 M6 8L2 12L6 16 M18 8L22 12L18 16"),
    Rotate("M4 9A9 9 0 1 1 5 18 M4 3V9H10 M9 10H15V16H9Z"),
    Trash("M3 6H21 M9 6V3H15V6 M6 6L7 21H17L18 6 M10 10V17 M14 10V17"),
    Copy("M3 3H15V7 M3 3V15H7 M8 8H21V21H8Z M11 14H18 M14.5 11V17"),
    Color("M12 2Q5 11 5 15A7 7 0 0 0 19 15Q19 11 12 2Z M9 15Q9 18 12 18"),
    Plus("M4 12H20 M12 4V20"), Minus("M4 12H20"),
    Center("M12 3A9 9 0 1 0 12 21A9 9 0 1 0 12 3 M8 12H16 M12 8V16"),
    Unlock("M6 10H19V21H6Z M9 10V6A4 4 0 0 1 17 6 M12 14V17"),
    Shapes("M3 3H14V14H3Z M16 10A6 6 0 1 0 16 22A6 6 0 1 0 16 10"),
    Sticker("M12 2C-1 2 -1 22 12 22H14L22 14V12Q22 2 12 2Z M14 22V14H22 M7 10H8 M13 10H14"),
    Vector("M12 2L21 14L16 21H8L3 14Z M12 2V12 M12 12A2 2 0 1 0 12 16A2 2 0 1 0 12 12"),
    Texture("M3 3H21V21H3Z M3 10L10 3 M3 17L17 3 M7 21L21 7 M14 21L21 14"),
    Undo("M9 14L4 9L9 4 M4 9H14A6 6 0 0 1 14 21H11"),
    Redo("M15 14L20 9L15 4 M20 9H10A6 6 0 0 0 10 21H13"),
    Menu("M4 6H20 M4 12H20 M4 18H20"),
    Folder("M3 5H9L11 8H21V19H3Z"),
    Eye("M2 12Q12 2 22 12Q12 22 2 12Z M12 9A3 3 0 1 0 12 15A3 3 0 1 0 12 9"),
    Video("M2 9H15V20H2Z M15 13L22 10V19L15 16 M8 1V7 M5 4H11"),
    Previous("M15 5L8 12L15 19"), Next("M9 5L16 12L9 19"),
    AddPage("M13 21H4V3H16V11 M18 14V22 M14 18H22"),
    Grid("M3 3H21V21H3Z M9 3V21 M15 3V21 M3 9H21 M3 15H21"),
    Fit("M3 8V3H8 M16 3H21V8 M21 16V21H16 M8 21H3V16"),
    Layers("M12 3L22 8L12 13L2 8Z M2 12.5L12 17.5L22 12.5 M2 17L12 22L22 17")
}

@Composable
internal fun Dock(content:@Composable RowScope.()->Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal=5.dp),verticalAlignment=Alignment.CenterVertically,content=content)
}

@Composable
internal fun GlyphIcon(icon:Glyph,ink:Color,size:Dp=23.dp) {
    val path=remember(icon) { PathParser().parsePathString(icon.data).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width/24f,pivot=androidx.compose.ui.geometry.Offset.Zero) {
            drawPath(path,ink,style=Stroke(if(icon==Glyph.More) 3.5f else 1.8f,
                cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
    }
}

// A button without text. Screen readers say its name.
@Composable
internal fun IconTool(icon:Glyph,name:String,enabled:Boolean=true,width:Dp=44.dp,action:()->Unit) {
    Box(Modifier.size(width,48.dp).clip(CircleShape).clickable(enabled,role=Role.Button,onClick=action)
        .semantics { contentDescription=name },contentAlignment=Alignment.Center) {
        GlyphIcon(icon,if(enabled) Color.White else Color.Gray,22.dp)
    }
}

@Composable
// "active" is for an open panel. "main" is for the action that finishes the task.
internal fun RowScope.DockItem(icon:Glyph,title:String,active:Boolean=false,main:Boolean=false,action:()->Unit) {
    val ink=when { active || main -> Lime; icon==Glyph.Trash -> Color(0xffff9696); else -> Color.White }
    Column(Modifier.weight(1f).heightIn(min=56.dp)
        .background(if(active) Lime.copy(alpha=.10f) else Color.Transparent,RoundedCornerShape(14.dp))
        .clickable(role=Role.Button,onClick=action).padding(vertical=6.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        GlyphIcon(icon,ink)
        // With large text a long label shrinks a little instead of being cut off.
        Text(title,color=ink,fontSize=11.sp,lineHeight=15.sp,maxLines=1,overflow=TextOverflow.Ellipsis,
            autoSize=TextAutoSize.StepBased(minFontSize=(8/androidx.compose.ui.platform.LocalDensity.current.fontScale).sp,maxFontSize=11.sp,stepSize=.5.sp))
    }
}
