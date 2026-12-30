package dev.chroma.smoke

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import android.view.Window
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowInsetsControllerCompat

// Drawn over photos, so it is the same in both modes.
internal val Mark=Color(0xffff7a45)

/** Every color of the interface. The picture itself never depends on them. */
internal class Skin(
    val dark:Boolean,
    val bg:Color,
    val panel:Color,
    val ink:Color,
    // Buttons and other small surfaces over a panel.
    val soft:Color,
    val off:Color,
    val line:Color,
    // Around the canvas. A plain gray, so that it does not tint how photos look.
    val work:Color,
    // Text and icons in the accent color.
    val accent:Color,
    val picked:Color,
    val onPicked:Color,
    val danger:Color
) {
    val main=Mark
    val onMain=Color(0xff101113)
}

internal val DarkSkin=Skin(true,bg=Color(0xff101113),panel=Color(0xff202123),ink=Color.White,soft=Color(0xff36373c),
    off=Color(0xff8c8c90),line=Color(0xff55565c),work=Color(0xff3b3b3b),accent=Mark,picked=Color.White,onPicked=Color(0xff101113),
    danger=Color(0xffff929d))
internal val LightSkin=Skin(false,bg=Color(0xfff6f6f5),panel=Color.White,ink=Color(0xff17181a),soft=Color(0xffe9e9e7),
    off=Color(0xff88888c),line=Color(0xffc9c9c7),work=Color(0xffc3c3c3),accent=Color(0xffb03a12),picked=Color(0xff17181a),onPicked=Color.White,
    danger=Color(0xffac243b))

private val LocalSkin=staticCompositionLocalOf { DarkSkin }

internal val skin:Skin @Composable @ReadOnlyComposable get()=LocalSkin.current

internal class ToolColors(val back:Color,val text:Color)

// "on" alone marks the main action. With "selected" it is an option.
internal fun Skin.tool(on:Boolean,option:Boolean,enabled:Boolean)=when {
    on && option -> ToolColors(picked,onPicked)
    !enabled -> ToolColors(soft,off)
    on -> ToolColors(main,onMain)
    else -> ToolColors(soft,ink)
}

// The names are saved in the phone.
internal enum class Appearance(val label:Int) {
    AUTO(R.string.appearance_auto), LIGHT(R.string.light), DARK(R.string.dark);

    companion object {
        var current by mutableStateOf(AUTO)
            private set
        private fun saved(context:Context)=context.getSharedPreferences("look-v1",Context.MODE_PRIVATE)

        fun init(context:Context) {
            val name=saved(context).getString("appearance",null)
            current=entries.find { it.name==name } ?: AUTO
            // Android does not know the choice yet if the phone was updated from Android 11.
            if(current!=AUTO) tellAndroid(context)
        }

        fun choose(context:Context,mode:Appearance) {
            current=mode
            saved(context).edit().putString("appearance",mode.name).apply()
            tellAndroid(context)
        }

        // Android 12 and later also use it for the launch screen.
        private fun tellAndroid(context:Context) {
            if(Build.VERSION.SDK_INT>=31) context.getSystemService(UiModeManager::class.java).setApplicationNightMode(when(current) {
                AUTO -> UiModeManager.MODE_NIGHT_AUTO
                LIGHT -> UiModeManager.MODE_NIGHT_NO
                DARK -> UiModeManager.MODE_NIGHT_YES
            })
        }
    }
}

@Composable
internal fun ChromaTheme(content:@Composable ()->Unit) {
    val dark=when(Appearance.current) {
        Appearance.AUTO -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val skin=if(dark) DarkSkin else LightSkin
    val window=LocalActivity.current?.window
    if(window!=null) SideEffect {
        window.setBackgroundDrawable(skin.bg.toArgb().toDrawable())
        window.bars(dark)
        // From Android 15 the app draws behind the bars and these do nothing.
        @Suppress("DEPRECATION")
        if(Build.VERSION.SDK_INT<35) {
            window.statusBarColor=skin.bg.toArgb()
            window.navigationBarColor=skin.panel.toArgb()
        }
    }
    SkinTheme(skin,content)
}

private fun Window.bars(dark:Boolean) {
    WindowInsetsControllerCompat(this,decorView).apply {
        isAppearanceLightStatusBars=!dark
        isAppearanceLightNavigationBars=!dark
    }
}

/** Fixes one of the two skins, for a screen that is always dark. */
@Composable
internal fun SkinTheme(skin:Skin,content:@Composable ()->Unit) {
    val dark=skin.dark
    val base=if(dark) darkColorScheme() else lightColorScheme()
    val scheme=remember(skin) {
        base.copy(primary=skin.accent,onPrimary=if(dark) skin.onMain else Color.White,
            background=skin.bg,onBackground=skin.ink,surface=skin.panel,onSurface=skin.ink,
            surfaceVariant=skin.soft,onSurfaceVariant=skin.ink.copy(alpha=.78f),surfaceTint=Color.Transparent,
            surfaceContainerLowest=skin.panel,surfaceContainerLow=skin.panel,surfaceContainer=skin.panel,
            surfaceContainerHigh=skin.panel,surfaceContainerHighest=skin.panel,
            // Also the empty part of sliders and progress bars.
            secondaryContainer=skin.line,onSecondaryContainer=skin.ink,
            outline=skin.off,outlineVariant=skin.line,error=skin.danger,
            inverseSurface=skin.ink,inverseOnSurface=skin.bg,inversePrimary=skin.main)
    }
    CompositionLocalProvider(LocalSkin provides skin) { MaterialTheme(colorScheme=scheme,content=content) }
}

/** A dialog that fills the screen, also behind the system bars. Otherwise Android shows their icons in white. */
@Composable
internal fun FullScreen(close:()->Unit,content:@Composable ()->Unit) {
    Dialog(close,DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        val window=(LocalView.current.parent as? DialogWindowProvider)?.window
        val dark=skin.dark
        if(window!=null) SideEffect {
            window.setDimAmount(0f)
            window.bars(dark)
            // Before Android 15 a dialog only draws behind the bars if it asks to.
            @Suppress("DEPRECATION")
            if(Build.VERSION.SDK_INT<35) {
                window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
                window.statusBarColor=android.graphics.Color.TRANSPARENT
                window.navigationBarColor=android.graphics.Color.TRANSPARENT
            }
        }
        Box(Modifier.fillMaxSize().background(skin.bg).safeDrawingPadding()) { content() }
    }
}

/** The one filled button of each screen. */
@Composable
internal fun MainButton(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,
    contentPadding:PaddingValues=ButtonDefaults.ContentPadding,content:@Composable RowScope.()->Unit) {
    Button(onClick,modifier,enabled,contentPadding=contentPadding,
        colors=ButtonDefaults.buttonColors(containerColor=skin.main,contentColor=skin.onMain),content=content)
}

@Composable
internal fun chipColors()=FilterChipDefaults.filterChipColors(selectedContainerColor=skin.picked,selectedLabelColor=skin.onPicked)
