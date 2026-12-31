# Probar en Android

La compilación de pruebas se llama «CHROMA prueba» (`dev.chroma.photos.debug`) y se instala junto a la publicada, sin tocar sus proyectos.

## Qué probar

Todo cambio de código pasa `bash tests/check.sh`. Además, todas las filas que correspondan:

| Si el PR cambia… | Prueba también |
|---|---|
| Solo documentos | Nada: basta la comprobación de GitHub |
| Código que no cambia lo que se ve ni cómo se usa | Nada |
| Algo que se ve o se usa distinto: textos, colores, pantallas, botones | Dos pasadas en el emulador a 360 dp, solo por lo que cambia: en español, modo claro y texto al 130 %; y en inglés, modo oscuro y texto normal |
| Dibujo, geometría o plantillas | `bash tools/compare-render.sh`, como explica [motor.md](motor.md), y mirar una exportación |
| Exportación | Exportar en el emulador y abrir el resultado |
| Proyectos guardados | Guardar uno con la versión de `main`, instalar encima la del PR sin borrar datos y abrirlo |
| Bibliotecas o ProGuard | `:app:assembleRelease`, firmar ese APK con la clave de depuración (`apksigner`, `~/.android/debug.keystore`), instalarlo en el emulador y usar lo que dependa de ellas |
| Barras del sistema, guardar o abrir archivos del teléfono, o código distinto según la versión de Android | Esa parte en un emulador con una versión anterior afectada |
| Códecs de video, gestos nuevos o cambiados, o velocidad y memoria con fotos grandes | Una prueba corta en un teléfono, solo de esa parte |

- **Una vez por PR**, cuando el cambio está terminado. Mientras trabajas, ejecuta solo las pruebas afectadas: `source ./android-env.sh && ./gradlew :app:testDebugUnitTest --tests '*NombreTest'`.
- **Después de una corrección**, repite solo lo que esa corrección pudo romper. GitHub repite las pruebas, lint y la compilación en cada push.
- **No repitas** lo que ya se comprobó en la misma versión del código, si consta en el PR.
- **Si falta una prueba de la tabla**, dilo en el PR. No se integra hasta hacerla o hasta que una persona decida seguir sin ella.
- **Cada versión publicada se prueba en un teléfono**, con el paso 5 de [PUBLICAR.md](../docs/PUBLICAR.md#publicar-una-versión).

## Emulador

Con `-read-only -no-snapshot` se descarta todo al cerrar. Comprueba con `adb devices` que el puerto 5580 está libre; si no, usa otro número par.

```sh
bash tests/check.sh :app:assembleDebug
source ./android-env.sh
emulator -avd NOMBRE -port 5580 -read-only -no-snapshot -no-window -no-audio -gpu host &
export ANDROID_SERIAL=emulator-5580                  # el mismo puerto de arriba
adb wait-for-device
until [ "$(adb shell getprop sys.boot_completed)" = 1 ]; do sleep 1; done
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell pm clear dev.chroma.photos.debug           # empezar sin proyectos, solo en el emulador
adb shell wm density 480                             # 360 dp en una pantalla de 1080 px
adb shell settings put system font_scale 1.3         # texto grande
adb shell cmd uimode night no                        # modo claro
adb shell cmd locale set-app-locales dev.chroma.photos.debug --locales es-ES
adb shell am start -n dev.chroma.photos.debug/dev.chroma.smoke.MainActivity
```

Para la segunda pasada:

```sh
adb shell settings put system font_scale 1.0
adb shell cmd uimode night yes
adb shell cmd locale set-app-locales dev.chroma.photos.debug --locales en-US
```

Si `-gpu host` falla, quítalo: funciona igual, pero la primera pantalla tarda unos diez segundos.

## Recorrer pantallas

`tools/ui.py` toca por el texto y no por la posición. Necesita `ANDROID_SERIAL`, para no tocar otro dispositivo por error.

```sh
python3 tools/ui.py list
python3 tools/ui.py tap "Ver un ejemplo" "Bandeja"   # toca y espera a ver el segundo texto
python3 tools/ui.py shot pantalla.png
```

- Empieza los gestos lejos del borde: desde el borde, Android entiende «Atrás».
- Para probar que Android cierra la app, comprueba que el número de proceso cambia. `am kill` no siempre la cierra.
- Los rótulos cambian de tamaño según el texto: mira también una captura, no solo la lista.

## Teléfono de una persona

- Solo con su permiso y solo con la compilación de pruebas. No desinstales ni borres los datos de la publicada.
- Mira antes si la compilación de pruebas ya estaba: `adb shell pm list packages --user 0 dev.chroma`. Si estaba, puede tener proyectos: actualízala y no la desinstales ni borres sus datos. Solo si la instalaste tú, quítala al terminar con `adb uninstall --user 0 dev.chroma.photos.debug`.
- Instala con `adb install --user 0 -r`, para no tocar el perfil de trabajo.
- No captures el selector de fotos, la hoja de compartir ni otras apps: muestran datos personales.
- No cambies los ajustes del teléfono. El idioma de la app de pruebas sí se puede cambiar.
- Antes de exportar, mira si existen `Pictures/CHROMA` y `Movies/CHROMA`. Al terminar borra solo lo que creaste.
