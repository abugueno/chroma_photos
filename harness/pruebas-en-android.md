# Probar en Android

La compilación de pruebas se llama «CHROMA prueba» (`dev.chroma.photos.debug`) y se instala junto a la publicada, sin tocar sus proyectos.

## Emulador

Empieza siempre por aquí. Con `-read-only -no-snapshot` se descarta todo al cerrar.

```sh
source ./android-env.sh
emulator -avd NOMBRE -read-only -no-snapshot -no-window -no-audio
export ANDROID_SERIAL=emulator-5554
adb shell wm density 480                             # 360 dp en una pantalla de 1080 px
adb shell settings put system font_scale 1.3         # texto grande
adb shell cmd locale set-app-locales dev.chroma.photos.debug --locales es-ES
```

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
- No captures el selector de fotos, la hoja de compartir ni otras apps: muestran datos personales.
- No cambies los ajustes del teléfono. El idioma de la app de pruebas sí se puede cambiar.
- Antes de exportar, mira si existen `Pictures/CHROMA` y `Movies/CHROMA`. Al terminar borra solo lo que creaste y desinstala la compilación de pruebas.
