package dev.chroma.smoke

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
        title={Text(if(licenses) "Licencias" else "CHROMA $version")},
        text={
            if(licenses) Licenses() else Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Política de privacidad",color=Lime)
                Text("CHROMA trabaja en tu dispositivo. No tiene acceso a Internet, cuentas, anuncios ni analítica.")
                Text("Las fotos que eliges se copian al almacenamiento privado de la app. La detección de caras se hace en el teléfono, no identifica a nadie y no guarda su posición.")
                Text("La papelera permite recuperar trabajos durante 30 días. Al vencer el plazo, la siguiente limpieza borra los trabajos y las fotos privadas sin uso. Puedes eliminarlos definitivamente antes. Al desinstalar la app se borra todo, menos lo que hayas exportado o respaldado.")
                TextButton(onClick={failed=runCatching { links.openUri(PRIVACY_URL) }.isFailure}) { Text("Leer la política completa") }
                if(failed) Text(PRIVACY_URL,fontSize=12.sp)
                TextButton(onClick={licenses=true}) { Text("Licencias de terceros") }
            }
        },
        confirmButton={TextButton(onClick={if(licenses) licenses=false else close()}) { Text(if(licenses) "Volver" else "Listo") }})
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
