# CHROMA · Preparación de Android (prueba inicial 0.1)

> Registro histórico. Desde 0.12 la compilación de depuración se instala como `dev.chroma.photos.debug`. Para abrirla usa `adb shell am start -W -n dev.chroma.photos.debug/dev.chroma.smoke.MainActivity`. Los comandos con `dev.chroma.smoke` corresponden a las versiones anteriores.

Auditoría local del 15 de diciembre de 2026. El módulo `app` solo muestra «Prueba de Jetpack Compose». El identificador provisional `dev.chroma.smoke` permite distinguir la prueba de la futura aplicación. No solicita permisos ni incorpora funciones del producto.

## Inventario del Mac

| Componente | Resultado y método |
|---|---|
| Sistema | macOS 26.6.2 (25G83), Apple M4 arm64, 16 GiB de RAM. Comprobado con sw_vers, uname y sysctl. |
| Disco | df -h indicó 87 GiB libres al inicio y 85 GiB durante la compilación. |
| Android Studio | Instalado en /Applications. Info.plist indica 2026.2 y product-info.json identifica AndroidStudio2026.2.3, build AI-262.10968.63.2623.17128235. No se probó la interfaz gráfica. |
| SDK | ~/Library/Android/sdk, Android 17 API 37.0 revisión 2, fuentes e imagen Google Play ARM64 revisión 7. Build Tools 36.0.0. Verificado en source.properties. |
| Java | JBR de Android Studio, OpenJDK y javac 25.0.4.1 comprobados desde terminal. El código apunta a Java 17. |
| Gradle | Wrapper 9.4.1 del proyecto. Sin Gradle global. |
| Kotlin | Integrado en Android Gradle Plugin (AGP) 9.2.0. Plugin de Kotlin y compilador de Compose 2.2.10. Sin kotlinc global. |
| Interfaz | Compose BOM 2025.10.01, Material 3 y Activity Compose 1.11.0. |
| Git y Python | git --version devolvió 2.56.1 y python3 --version devolvió 3.15.3. Repositorio Git preexistente. Python no interviene en la compilación. |
| ADB | 1.0.41, Platform Tools 37.0.3. |
| Emulador | 37.3.10.0, AVD Medium_Phone_API_37.0. emulator -accel-check devolvió 0 con Hypervisor.Framework. |

## Configuración y compatibilidad

Se reutilizaron el SDK y el JDK instalados. El sistema no encontraba un Java registrado mediante java_home y faltaban adb y emulator en PATH. El archivo android-env.sh configura JAVA_HOME, ANDROID_HOME y PATH para la terminal actual. No cambia el perfil de shell. local.properties contiene la ruta del SDK de este Mac y se excluye de Git, al igual que las compilaciones y claves.

Se descargó el [Wrapper oficial](https://github.com/gradle/gradle/tree/v9.4.1) y se comprobó el SHA-256 del JAR antes de ejecutarlo. La suma de la distribución está fijada en gradle/wrapper/gradle-wrapper.properties. Gradle descarga las herramientas del proyecto y las dependencias en ~/.gradle. La firma de desarrollo utiliza el almacén local de depuración de Android. No compartas la clave.

[AGP 9.2](https://developer.android.com/build/releases/agp-9-2-0-release-notes) admite API 37.0 y especifica Gradle 9.4.1, Build Tools 36.0.0 y JDK mínimo 17. [Gradle admite Java 25 desde 9.1.0](https://docs.gradle.org/current/userguide/compatibility.html#java_runtime). No hace falta instalar Gradle, Kotlin ni otro JDK globalmente. No se detectó una actualización obligatoria para esta prueba. No se encontró sdkmanager en el SDK ni en PATH. Es opcional y se puede instalar desde Tools → SDK Manager → SDK Tools → Android SDK Command-line Tools (latest) → Apply.

## Repetir desde Terminal

En una terminal nueva del mismo Mac ejecuta lo siguiente.

```sh
cd "$HOME/Documents/ChatGPT/Desarrollo Android"
source ./android-env.sh
./gradlew :app:assembleDebug
"$ANDROID_HOME/build-tools/36.0.0/apksigner" verify --verbose app/build/outputs/apk/debug/app-debug.apk
```

La primera compilación requiere conexión a internet. Si cambias de Mac, adapta android-env.sh y deja que Android Studio regenere local.properties. El proyecto usa compileSdk y targetSdk 37. El mínimo provisional es API 26 (Android 8.0), sin pruebas en ese nivel.

## Abrir en Android Studio

1. Selecciona Open y elige la carpeta Desarrollo Android que contiene settings.gradle.kts.
2. Espera la sincronización de Gradle. Si pide un JDK, elige el incluido en Android Studio en Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK.
3. En Device Manager inicia Medium_Phone_API_37.0 y espera a que aparezca la pantalla de inicio.
4. Selecciona el módulo app y el emulador. Pulsa Run ▶. Debe aparecer «Prueba de Jetpack Compose».

Para instalar desde Terminal con un único emulador abierto, usa la misma sesión configurada arriba.

```sh
adb devices
adb -e install -r app/build/outputs/apk/debug/app-debug.apk
adb -e shell am start -W -n dev.chroma.smoke/.MainActivity
```

## Resultado de la prueba e incidencias

- La primera compilación terminó con BUILD SUCCESSFUL en 1 min 8 s, con 36 tareas ejecutadas, incluida compileDebugKotlin. Gradle no pudo retirar los símbolos de libandroidx.graphics.path.so y empaquetó la biblioteca intacta. No impidió la ejecución.
- apksigner confirmó una firma APK v2 con un firmante. JDK 25 mostró un aviso de acceso nativo de Conscrypt. La verificación terminó correctamente sin alterar las restricciones de Java.
- El emulador arrancó temporalmente con -read-only -no-window -no-audio -no-snapshot -port 5580. Durante el inicio apareció device offline. Al terminar el arranque, adb devices indicó device y sys.boot_completed devolvió 1. Si se repite, espera esa confirmación antes de instalar.
- En emulator-5580, adb install -r devolvió Success y am start -W devolvió Status: ok. El arranque en frío tardó 2203 ms. UI Automator encontró el texto exacto «Prueba de Jetpack Compose» en la interfaz. Al cerrar esta sesión temporal se descartan sus cambios.
- SHA-256 del APK probado: `e31869ef12f494c889a653529eae3bab5ba0a81772eda34c3de5889adacb82cf`. Puede cambiar al recompilar. Es un APK de depuración para pruebas locales. No se verificaron un teléfono físico ni una firma de publicación.

## Prueba por USB en un teléfono Android

Ejecuta estos comandos desde la raíz en macOS, con un único teléfono autorizado por USB y desbloqueado. El selector -d evita instalar en los emuladores.

```sh
source ./android-env.sh
./gradlew :app:assembleDebug
adb devices -l
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
adb -d shell am start -W -n dev.chroma.smoke/.MainActivity
```

Antes de instalar, espera a que el teléfono aparezca como device. Si aparece unauthorized, revisa el aviso en el teléfono y confirma solo un equipo de confianza. Si la firma no coincide, detén la instalación para evitar perder datos. Desactiva la depuración al finalizar. La versión de prueba usa almacenamiento privado local. La instalación no copia proyectos del emulador.

## Actualizaciones de prueba y evaluación de uso · 0.3

Mantener el identificador dev.chroma.smoke y el certificado original. Conservar una copia privada y segura de la clave de firma de desarrollo fuera del repositorio. Incrementar versionCode. Con la app cerrada y el proyecto guardado, identificar el dispositivo y actualizar en sitio.

```sh
source ./android-env.sh
./gradlew --offline :app:assembleDebug
adb devices -l
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

Sustituir SERIAL por el identificador del teléfono. Si falla la firma, detenerse y recuperar la clave original. No desinstalar ni borrar datos. La app tiene allowBackup desactivado. Antes de migrar formatos, respaldar juntos files/projects, files/posts, files/photos, files/fonts y shared_prefs en almacenamiento privado y comprobar la restauración en un dispositivo de prueba. Un JPEG exportado no conserva las capas.

Prueba automatizada en ChromaTest, de 0.2 (2) a 0.3 (3). Coincidieron los cinco SHA-256 del archivo de proyectos y los cuatro archivos de imágenes. Se reabrió el último de seis proyectos. Al seleccionar un SVG con máscara, Transformar quedaba fuera de pantalla. Se movió junto a Listo y se quitó Añadir, que también cerraba la selección. Al arrastrar el nuevo control de esquina, el ancho pasó de 0,77 a 0,571 del lienzo y el ángulo a −34,69°. Deshacer recuperó en un paso la geometría inicial.

Pendiente de validar con personas en pantalla táctil el giro con dos dedos, la facilidad para descubrir el control y la distinción entre zoom de vista y recorte. Próxima prueba propuesta con una sola fila contextual y acciones secundarias en Más. Medir pasos, errores y necesidad de ayuda para recortar, superponer y cambiar de página.

## 0.4 · Free Studio y copias portátiles

En Proyectos, elegir Respaldar proyecto actual y guardar el ZIP en una ubicación privada. Incluye la composición editable y los recursos locales del álbum, incluso fotos sin usar. Las muestras integradas se identifican por número. El archivo no está cifrado. Repetir por proyecto. Para recuperar, usar Proyectos → Restaurar como copia y seleccionar el ZIP intacto. Se asigna un identificador nuevo. La copia no incluye el historial de deshacer. Límites de lectura de la versión 1 del formato de proyecto en ZIP: 24 recursos, 1 GiB de recursos, 4 MiB de manifiesto y 2048 capas. El archivo TAR técnico obtenido con run-as es independiente y no se abre desde este selector.

Prueba en ChromaTest con SVG enmascarado. Guardar a través del selector de Android y abrir como copia conservó los atributos del proyecto y generó rutas independientes. Se repitió la restauración en la compilación final. Se comprobaron doble toque para encuadrar, pulsación larga para Más, arrastre a Eliminar, deshacer y navegación de página 2 a 1 sobre un área vacía. Falta validar con dedos reales la ergonomía del giro y pellizco simultáneos.

La actualización por USB del Samsung de 0.2 a 0.4 conservó los tres proyectos. Se compararon 20 sumas SHA-256, incluido el archivo de preferencias, contra la copia privada del Mac y después de instalar, antes de abrir. Arranque confirmado. Las copias personales quedan fuera de Git.

## 0.5 · Carrusel, álbum y galería

Una, Dos y Todas cambian cuántas páginas comparten el lienzo. Los rótulos permiten elegir el destino de las inserciones. Las líneas divisorias son ayudas del editor. Con + Página se añade una al final hasta el máximo de doce. Vista amplía una página. El editor de texto incluye cuatro fuentes y un control de tamaño relativo.

Fotos muestra hasta 24 recursos del proyecto. Añadir fotos incorpora una selección al álbum para las sugerencias. Tocar una miniatura la coloca en la página activa. Quitar elimina todas sus copias del proyecto con confirmación y respeta los bloqueos. Borrar la última capa que usa una foto la saca del álbum. Para proyectos anteriores, revisar las miniaturas sin usar y quitar las que no se quieran conservar. Los archivos originales del teléfono no se modifican. Las miniaturas se complementan con hasta tres previsualizaciones de mayor resolución o una de hasta 2560 píxeles al ampliar o encuadrar.

Pruebas con ChromaTest. Se arrastró una imagen de la página 1 a la 2, se quitó del álbum y se recuperó con Deshacer. Se aplicó texto en Serif. Al quitar una muestra de seis y regenerar tras desbloquear la capa restante, la composición conservó exactamente las cinco muestras esperadas. Motor probado con 8208 series y 2958 diseños editoriales. La exportación de tres páginas en Android creó 03, 02 y 01 en ese orden. MediaStore confirmó fechas descendentes de 01 a 03 con un segundo de separación. La presentación final depende del orden elegido en la galería.

Instalación 0.4 a 0.5 por USB sobre el Samsung. Copia privada previa verificada y comparación idéntica de 32 archivos antes de abrir. Arranque confirmado con cuatro proyectos. Pendiente evaluar en pantalla física el detalle de las fotos y el orden visual en Galería Samsung.

## 0.6 · Navegación continua y plantillas

Pellizcar con dos dedos acerca y aleja el carrusel alrededor del punto de contacto. Desplazar ambos dedos recorre la composición. Un dedo en el fondo libre también desplaza la vista. Un dedo sobre una capa la mueve y su control de esquina permite escalar y girar. En Recortar, pellizcar sobre la foto seleccionada modifica el encuadre. Ajustar muestra el carrusel completo. El zoom de navegación es temporal y no afecta a los JPG.

Plantillas crea un proyecto independiente con el formato y álbum actuales. Con el álbum vacío se muestran ejemplos y se solicita seleccionar fotos al elegir el diseño. Se repiten imágenes si hay menos que espacios. Las restantes se mantienen en Fotos. Las capas y textos se pueden editar. Las seis plantillas originales son Costa norte, Última sesión, Estudio 01, Postales, Ventanas y Edición doble.

Texto permite previsualizar doce estilos del sistema con el contenido escrito, cambiar el tamaño y confirmar con Aplicar. Las fuentes disponibles pueden variar entre dispositivos. Los cuatro estilos anteriores mantienen sus identificadores. Las versiones anteriores de CHROMA pueden rechazar respaldos que utilicen los nuevos estilos.

Ejecutar bash tests/check.sh para las comprobaciones del motor, incluidas las coordenadas del zoom en 1 a 12 páginas y 108 combinaciones de plantillas, álbumes y formatos. En ChromaTest se verificaron los gestos mediante eventos de dos punteros, la vista de plantillas, la creación de Costa norte y la aplicación del estilo Manuscrita. Pendiente probar la ergonomía en un dispositivo físico.

## Galería de proyectos de la versión 0.6

Proyectos → Borradores muestra las portadas de los trabajos locales, incluidos los de versiones anteriores. Proyectos → Mis posts conserva una instantánea editable después de cada exportación exitosa desde esta versión. Guardar versión actual permite archivar sin generar JPG. Deslizar en un post permite recorrer sus páginas. Editar copia crea un borrador nuevo. No se publica nada en redes ni se reconstruyen exportaciones antiguas a partir de JPG.

Las instantáneas locales comparten los originales privados del proyecto. No sustituyen a una copia externa. Para respaldar un post concreto usar Editar copia y, en Borradores, Respaldar actual. El ZIP corresponde a ese proyecto y no incluye toda la galería.

Prueba en ChromaTest con nueve proyectos previos. Se exportó un carrusel, se archivó manualmente otra versión, se navegó a la página 2 y se creó una copia editable. Se verificaron los doce registros y la igualdad de los nueve anteriores. Al reabrir el diseño con la fuente Manuscrita se exportaron tres JPG. Los gestos de zoom y desplazamiento no cambiaron los datos de las capas.

## 0.7 · Dirección artística, gestos y rendimiento

En CHROMA → Diseño editorial → Dirección artística, las propuestas se muestran a medida que se calculan. Se añaden Moda, Retícula suiza y Fanzine. La recomendación reconoce series con mayoría de retratos verticales con rostro y series cuadradas. Las familias se adaptan al número de imágenes y páginas. Los álbumes de 16 fotos en adelante evalúan diez candidatos por estilo en vez de dieciocho para reducir la espera. Esto limita la búsqueda de encuadres óptimos.

En el editor, Álbum permite mantener pulsada una miniatura y soltarla dentro del lienzo. Para intercambiar dos imágenes, seleccionar una foto, tocar Cambiar y arrastrar hasta otra foto o tocar el destino. Se conserva la geometría de los marcos. El control de esquina encaja cada 45° con un margen de 3°. Las guías rosas indican espacios iguales entre vecinos. Toque breve con dos dedos para deshacer y tres para rehacer, fuera del modo Recortar. La ayuda está en CHROMA → Gestos del editor. La respuesta háptica respeta la configuración del teléfono.

El cálculo de propuestas se realiza fuera del hilo de interfaz, las vistas previas recientes tienen una caché por álbum de 8 a 32 MiB y el autoguardado espera al final del gesto. Esa cifra limita la caché de previsualizaciones recientes, no la memoria total de la app.

Verificación local con bash tests/check.sh. Pasaron 8208 series y 4272 diseños editoriales, junto con pruebas de rotación, separación y las tres familias nuevas con 24 fotos en 1, 3 y 12 páginas. En ChromaTest se aplicó Fanzine, se añadió una capa desde Álbum y se intercambiaron dos fotos sin alterar las posiciones ni los tamaños. Tras interrumpirse una ejecución durante la reinstalación del auxiliar temporal, se repitió dos veces la instrumentación con el auxiliar ya instalado. Los estados de las capas coincidieron al deshacer, rehacer y navegar.

Microprueba en la JVM del Mac con los siete estilos comunes a 0.6 y 0.7, seis páginas 4:5 y 24 fichas simuladas con punto focal, alternando proporciones 0,72 y 1,65. Dos ejecuciones por versión, cinco rondas de calentamiento y once medidas por ejecución. Medianas por conjunto de siete propuestas de 21,35 y 26,62 ms en 0.6 y de 11,45 y 15,04 ms en 0.7. No incluye lectura de fotos, detección facial ni renderizado. Queda medir el rendimiento, la precisión de los gestos y la vibración en el Samsung con fotos reales.

## 0.8 · Referencias, plantillas y organización

### Crear desde una referencia

Con fotos en el álbum, tocar Referencia y elegir una captura. Recortar permite arrastrar de una esquina a la opuesta para excluir menús. El análisis local muestrea colores y busca bordes sostenidos, divisiones y un posible marco rectangular sobre el fondo. Reorganiza zonas demasiado estrechas según su área y orden de lectura, asigna fotos por proporción y aplica la protección de puntos focales. Elegir páginas y tocar Distribución, Galería invertida o Copias en papel. Se crea otro proyecto, sin añadir la captura al álbum.

Es una aproximación geométrica. No reconoce texto, perspectiva, todas las superposiciones ni límites de página de forma fiable. Las capturas con interfaz, marcos inclinados, degradados y fotos sin separadores pueden dar resultados distintos al original. Se repiten fotos cuando hay más espacios que imágenes.

### Plantillas y proyectos

Atlas de viaje, Nocturno, Herbario y Marea llevan la colección a diez plantillas. La estrella de la tarjeta guarda una favorita. Plantillas → Mías → Guardar diseño actual conserva la distribución y los textos para aplicar a otro álbum. En Proyectos, usar ••• para nombrar, marcar como favorito o eliminar con confirmación. El filtro ★ muestra los favoritos de la pestaña activa. La eliminación quita el registro local y conserva los archivos de imagen privados, que pueden ser compartidos. No elimina los JPG de la galería.

Páginas permite duplicar hasta un máximo de doce o mantener pulsada y arrastrar la miniatura. Los tramos consecutivos se mantienen unidos. Cuando se rompe la continuidad, una foto compartida puede convertirse en fragmentos editables con recortes independientes. Deshacer revierte la operación. Se requiere desbloquear las capas para reordenar.

### Acabado y tipografía

Efectos → Ajustes incluye exposición, contraste y calidez. Bordes controla sombra, grosor, esquinas y color. Deslizar las pestañas de Efectos hasta Mis estilos para guardar o aplicar un acabado. El botón Stickers añade capas de papel rasgado, cinta, sellos, corazones, destellos o estrellas. Texto → + TTF / OTF importa fuentes locales hasta 8 MB cada una. Los archivos usados se guardan por huella SHA-256 y viajan en el respaldo ZIP del proyecto. Usar fuentes con permiso para compartir si el ZIP se entrega a otra persona.

Los nuevos campos de capa son opcionales para leer proyectos previos. Los ZIP con fuentes o recortes nuevos requieren 0.8 o posterior. Los favoritos, nombres, estilos y colección personal se guardan en la biblioteca local, aparte del ZIP de cada proyecto. Para copias técnicas con ADB incluir shared_prefs/projects-v1.xml, shared_prefs/library-v1.xml, files/photos y files/fonts cuando existan.

### Pruebas

La compilación inicial se corrigió indicando el formato de dos escenas nuevas. Las pruebas detectaron un error de precisión en la selección de capas sobre un borde después de mover páginas. Se añadió una tolerancia de una millonésima del ancho de página. Se comprobaron los límites con secuencias de duplicación, movimiento y eliminación, tres áreas de color y un marco superpuesto sintéticos, seis formatos y diez plantillas. Pasaron 8208 series y 4272 diseños editoriales.

En ChromaTest se usaron cinco paisajes públicos de Unsplash solo como datos de prueba externos al repositorio. Se probaron la creación desde captura, el recorte, la duplicación y el arrastre de página, el guardado y la reutilización de una plantilla, la importación de Noto Serif TTF, el respaldo y la restauración en el mismo emulador con archivos de fotos independientes y datos de capas iguales. Se guardó el estilo Lino y se revisó la primera de cuatro páginas JPG exportadas con sombra, borde y esquinas. Queda probar una fuente OTF y el uso en el Samsung.

## 0.9 · Vista previa del carrusel

En Free Studio, pulsa **Vista previa** junto a **Fotos**. Desliza desde la portada y vuelve con **Editor** o Atrás. El tema, el corazón y el marcador son temporales. La simulación es local y no aplica la compresión de Instagram. Cada página usa el formato y el renderizador de exportación antes de la codificación JPEG. Si falla la lectura del original se indica la calidad reducida.

Compilación verificada con `source ./android-env.sh && ./gradlew --offline :app:assembleDebug --console=plain`. El AVD habitual estaba ocupado, por lo que se usó un AVD temporal independiente con API 37.0. Se instaló el APK de depuración y se probó el carrusel de ejemplo de tres páginas, el cambio de tema, el doble toque y el regreso al editor en la página 2. Falta validar en el teléfono con fotografías reales.

## 0.10 · Cambio de proyectos y herramientas contextuales

En Proyectos, el borde naranja identifica el borrador activo. Toca una portada, revisa las páginas y pulsa **Abrir proyecto**. En Mis posts, **Editar copia** conserva el post guardado. Al cambiar de borrador, el editor reinicia la selección, los paneles, el zoom y el historial de deshacer. Abrir un borrador existente solo actualiza el identificador activo hasta que se modifica su contenido o su página.

Toca una foto desbloqueada para recortarla o aplicar efectos. **Cambiar** permite arrastrarla a otra foto disponible. Con una sola foto aparece **Girar**. **Más** despliega máscara, ajustes, duplicar, eliminar y otras acciones. Desliza el panel hacia arriba para ver el resto.

Pruebas en el AVD temporal Preview API 37.0 con datos de muestra. Compilación con `source ./android-env.sh && ./gradlew --offline :app:assembleDebug --console=plain` e instalación con `adb -s emulator-5580 install -r app/build/outputs/apk/debug/app-debug.apk`. Duplicar el proyecto de tres páginas, añadir una cuarta a la copia, abrir el original, seleccionar una foto, abrir Más y regresar a la copia. Comprobar que se vuelve a 2/3 y 4/4 respectivamente. Al comparar projects-v1.xml, ambos JSON se conservaron completos y solo cambió last. La prueba `bash tests/check.sh` pasó con 8208 series y 4272 editoriales. Falta validar con proyectos reales de la 0.7 en el Samsung.

## 0.13 · Gestión múltiple de proyectos

En Proyectos, toca Seleccionar o mantén pulsada una portada distinta del borrador abierto. Seleccionar todos aplica el filtro de favoritos y la pestaña actual. El traslado a Papelera es recuperable durante 30 días. Solo el borrado desde Papelera es definitivo. Para borrar el borrador activo, abre antes otro o usa la acción individual existente.

Pruebas con datos sintéticos en Android API 37. En el primer prototipo se seleccionaron dos borradores, se marcaron favoritos y se borraron desde el filtro tras probar Cancelar. Se conservaron el borrador activo, los otros dos borradores y los cuatro posts. Al eliminar los cuatro posts, los tres borradores siguieron disponibles. Las pruebas de almacenamiento cubren fotos compartidas, nombres, favoritos, identificadores coincidentes entre post y borrador y rechazo de selecciones inválidas.

Compilación y pruebas con `bash tests/check.sh :app:assembleDebug :app:assembleRelease :app:bundleRelease`. Para instalar solo en el perfil personal usar `adb -s SERIAL install --user 0 -r ARCHIVO.apk` después de comprobar el usuario activo y la firma. Comprobar los paquetes del perfil personal y el laboral por separado. [Revisión de la interfaz](docs/AUDITORIA-UX-0.13.md).

### Papelera local de 30 días

El traslado renombra el JSON dentro del directorio de origen de forma atómica por elemento. Conserva el identificador, nombre, favoritos, capas y fotos. Cada plazo equivale a 30 × 24 horas desde el traslado y depende del reloj del dispositivo. No se programa trabajo en segundo plano. Los trabajos vencidos ya no se pueden restaurar y sus archivos se purgan en la siguiente limpieza local, por ejemplo al iniciar. Desinstalar o borrar datos también elimina la papelera.

Prueba en API 37 con dos borradores y dos posts de muestra con identificadores coincidentes entre secciones. Se movieron por lotes, se detuvo el proceso y, tras reabrir, se restauraron los cuatro juntos. Se verificaron las rutas, identificadores y sumas SHA-256 de los cuatro JSON contra la muestra inicial. Las pruebas automatizadas simulan el reloj justo antes del límite y al vencer, además de referencias compartidas, nombres, favoritos y selecciones caducadas.

## 0.14 · Biblioteca sin borradores automáticos

En Proyectos, Seleccionar todos incluye el borrador activo si está en la lista filtrada. Un aviso indica si la operación cerrará el editor. Tras confirmar, el editor espera el guardado pendiente y abre el siguiente borrador con capas. Al quitar el último, la pantalla de inicio permite elegir fotos, iniciar Free Studio o volver a la biblioteca y la papelera. No se eliminan automáticamente borradores vacíos anteriores. El valor cero del último proyecto distingue una biblioteca vaciada de una instalación nueva.

En el emulador API 37 se trasladaron todos los borradores a la papelera, se reinició el proceso y se recuperaron los tres juntos. Se verificó que el directorio de borradores quedó sin archivos JSON activos al reiniciar. En las pruebas de reinicio se usa el almacén del contexto de aplicación actual para evitar compartir la papelera de otra ejecución. Se probaron también el guardado de la última edición, la apertura del borrador restante y la conservación de Mis posts.
