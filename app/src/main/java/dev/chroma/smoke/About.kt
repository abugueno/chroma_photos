package dev.chroma.smoke

import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val PRIVACY_URL = "https://github.com/abugueno/chroma_photos/blob/main/docs/PRIVACIDAD.md"

/** Google Play exige que la política de privacidad se pueda consultar dentro de la app. */
@Composable
fun AboutDialog(close:()->Unit) {
    val context=LocalContext.current
    val links=LocalUriHandler.current
    var licenses by rememberSaveable { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val version=remember { context.packageManager.getPackageInfo(context.packageName,0).versionName }
    AlertDialog(onDismissRequest=close,
        title={Text(if(licenses) stringResource(R.string.licenses) else stringResource(R.string.about_version,version.orEmpty()))},
        text={
            if(licenses) Licenses() else Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.privacy_policy),color=Lime)
                Text(stringResource(R.string.privacy_local))
                Text(stringResource(R.string.privacy_photos))
                Text(stringResource(R.string.privacy_trash))
                TextButton(onClick={failed=runCatching { links.openUri(PRIVACY_URL) }.isFailure}) { Text(stringResource(R.string.read_full_policy)) }
                if(failed) Text(PRIVACY_URL,fontSize=12.sp)
                TextButton(onClick={licenses=true}) { Text(stringResource(R.string.third_party_licenses)) }
            }
        },
        confirmButton={TextButton(onClick={if(licenses) licenses=false else close()}) { Text(if(licenses) stringResource(R.string.back) else stringResource(R.string.done)) }})
}

@Composable
private fun Licenses() {
    val context=LocalContext.current
    // Son miles de líneas: se dibujan solo las visibles.
    val lines by produceState(emptyList<String>()) {
        value=withContext(Dispatchers.IO) { context.assets.open("licencias.txt").bufferedReader().readLines() }
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max=480.dp)) {
        items(lines) { Text(it,fontSize=11.sp,lineHeight=14.sp) }
    }
}
