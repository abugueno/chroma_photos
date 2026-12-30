package dev.chroma.smoke

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Names a control for screen readers when its visible content is only a symbol. */
@Composable
fun Modifier.described(@StringRes id:Int,vararg args:Any):Modifier {
    val text=stringResource(id,*args)
    return semantics { contentDescription=text }
}
