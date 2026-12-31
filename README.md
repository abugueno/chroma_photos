# CHROMA Photos

Editor local de carruseles fotográficos para Android. Desarrollado con Kotlin y Jetpack Compose. Consulta la [política de privacidad](docs/PRIVACIDAD.md).

La app está en español y en inglés: usa el español si el teléfono está en español y el inglés en los demás idiomas. Desde Android 13 se puede elegir otro en los ajustes de la app. Los textos están en `app/src/main/res/values` (inglés) y `values-es` (español). El texto que las plantillas colocan dentro del diseño sigue en español.

## Instalar

Descarga el APK de la [última versión](https://github.com/abugueno/chroma_photos/releases/latest) en un teléfono con Android 8 o posterior. Cada publicación incluye su suma SHA-256 y la huella del certificado. Al instalarla sobre una versión anterior de `dev.chroma.photos` se conservan los proyectos.

## Free Studio

Al abrir la app se recupera el último proyecto. Si no queda ninguna composición, puedes elegir fotos, empezar con un lienzo en blanco, ver un ejemplo o entrar en **Proyectos y papelera**. Los borradores se numeran hasta que les pones un nombre. Si tu selección muestra herramientas de capa, pulsa **Listo** para volver al menú de creación.

1. **CHROMA ▾ → Nuevo lienzo** crea un lienzo vacío. En pantallas estrechas o con texto grande, este menú aparece como **☰**. Elige uno de seis formatos y entre 1 y 12 páginas. **CHROMA ▾ → Nuevo proyecto automático** crea un diseño con hasta 12 fotos.
2. **+ Foto** añade una imagen del selector de Android al proyecto actual, incluidos PNG transparentes. **Bandeja** muestra las del proyecto para tocarlas o arrastrarlas al lienzo, y su botón **Fotos** permite añadir varias, colocarlas o quitarlas. El límite es de 24 imágenes distintas por proyecto.
3. **Texto** permite añadir títulos y párrafos con saltos manuales. Elige entre 37 estilos de letra en siete categorías: básicas, elegantes, modernas, de cartel, a mano, retro y góticas. Las básicas son las del teléfono y pueden variar entre modelos. Si importaste una fuente con una versión anterior, sigue en **Importadas**.
4. **Más** reúne **Adornos**, **Forma** (13 geometrías), **Fondo**, **Textura** y **SVG**. El fondo se aplica a una página o a todo el carrusel, con una muestra o un valor hexadecimal. Las texturas son papel, rayado y arañazos. Los SVG deben ser estáticos y de hasta 2 MB.
5. Toca una capa y arrástrala para moverla. La esquina la gira y la escala. **Transformar** cambia ancho, alto, inclinación y opacidad. **Más → Máscara** recorta la foto con una forma o un trazo libre sin cambiar el original.
6. Usa dos dedos para recorrer o ampliar el lienzo y **Ajustar** (el marco de cuatro esquinas) para ver el carrusel completo. Un toque breve con dos dedos deshace y con tres rehace. **CHROMA ▾ → Gestos del editor** los resume.
7. Mantén pulsada una capa para abrir **Más**. Activa **Selección** y toca otras capas para agruparlas, alinearlas o moverlas juntas. También puedes duplicar, copiar, bloquear, ocultar, reordenar o eliminar. **Alinear** incluye distribución para tres o más elementos. **Copiar** y **Pegar** funcionan entre proyectos durante la misma sesión, sin usar el portapapeles del sistema.
8. Toca el contador de páginas, por ejemplo **1 / 3**, para duplicar, añadir al final o eliminar la página actual. Mantén pulsada una miniatura y arrástrala para cambiar el orden. **CHROMA ▾ → Formato** conserva la posición relativa de los elementos.
9. **Vista previa** (el ojo) simula la publicación sin subir nada. **Exportar** guarda un JPG por página en Pictures/CHROMA desde Android 10 y una copia editable en **Mis posts**. Si hay páginas vacías o espacios sin foto, CHROMA avisa antes de exportar. Al terminar puedes **ver** o **compartir** los archivos. En versiones anteriores de Android se solicita una carpeta. Las guías y el zoom de la vista no afectan a la salida.

El historial de deshacer y rehacer conserva hasta 40 estados durante la sesión. Los cambios se guardan automáticamente.

## Plantillas y referencias

**CHROMA ▾ → Biblioteca** reúne plantillas, cuadrículas, marcos, stickers, favoritos y tus diseños guardados. En **Costa de invierno**, abre una plantilla y rellena cada espacio con una foto propia. Las plantillas completas y las propuestas de **CHROMA ▾ → Desde una referencia** crean un proyecto nuevo. Las cuadrículas añaden una página, y los marcos y los stickers se insertan en la página activa.

## Aspecto claro y oscuro

Con un proyecto abierto, en **CHROMA ▾ → Aspecto** elige **Claro**, **Oscuro** o **Automático**, que sigue el ajuste del teléfono. Solo cambia la interfaz: tus proyectos y lo que exportas quedan igual.

## Diseño automático

Abre **CHROMA ▾ → Diseño automático** para recomponer las fotos del proyecto. Sustituye el diseño y los gráficos. Usa Deshacer para recuperarlos o duplica antes de experimentar.

- **Dirección artística** compara propuestas de hasta diez estilos y recomienda uno según las fotos.
- **Otra versión** pasa al siguiente estilo. En un diseño automático con capas bloqueadas, solo redistribuye las fotos libres.
- **Retícula** separa las fotos. **Collage** usa fotos de fondo a sangre y coloca encima instantáneas y negativos según la cantidad de imágenes. **Tira** genera negativos numerados.
- **Papel**, **Tinta** y **Croma** cambian el fondo y los márgenes, y regeneran la composición.

En una foto, **Recortar** mueve o amplía la imagen dentro del marco entre 100 y 400 %. Si no hay margen para moverla, amplía primero. **Girar** avanza en pasos de 90°. **Intercambiar** hace que dos fotos cambien de sitio.

## Tira de película

Con tres o más fotos, elige **Diseño automático → Tira** para generar negativos numerados sobre un fondo continuo. Desde cuatro fotos se añade una instantánea inclinada. Arrastra un fotograma para mover toda su tira y usa **Recortar** para ajustar únicamente la imagen seleccionada. La tira se mantiene dentro del lienzo. Las capas sueltas se inclinan en pasos de 5° con **Transformar** o arrastrando la esquina. Los proyectos anteriores conservan su composición hasta que cambies de modo o generes otra versión.

## Efectos por fotografía

Toca una foto y abre **Efectos**. El panel muestra la página actual. **Aplicar** guarda el conjunto como una operación que puedes deshacer. **Cancelar** descarta la prueba.

- **Filtros** ofrece Original, Cálido, Frío, Cine, Lavado y B/N. La intensidad mezcla cada tratamiento con el color original. Son interpretaciones propias sin calibración de películas comerciales.
- **Texturas** permite combinar grano, viñeta y fuga de luz con intensidad independiente. El grano se genera con semilla fija.
- **Marcos** incluye TV CRT con carcasa, pantalla redondeada, reflejo y líneas de barrido, y VHS con indicador de reproducción, contador decorativo y ruido de seguimiento. Los fotogramas de una tira conservan su marco compartido.

Al regenerar, cada foto mantiene filtro, texturas y giro. Los marcos y el recorte siguen el diseño nuevo. El análisis cromático usa el original. Los efectos se guardan como parámetros y se dibujan en la vista previa y la exportación sin alterar los archivos de origen.

## Dirección artística

Las nuevas importaciones reciben un estilo inicial. En **Dirección artística** puedes consultar la paleta, el motivo de la recomendación y las vistas continuas de cada alternativa. Desliza la lista para ver todos los estilos. **Generar otras propuestas** cambia la semilla. Cerrar mantiene el proyecto actual. Tocar una propuesta recompone todo el carrusel y permite deshacer.

Diario de viaje requiere dos fotos y Archivo analógico tres. Los otros ocho estilos están disponibles desde una. El editor conserva filtros y texturas al cambiar la composición. Para mantener intactos encuadres o marcos manuales, duplica el proyecto antes de aplicar una alternativa.

La selección es local y usa reglas interpretables sobre miniaturas originales. El detector local ubica caras sin identificar personas. Con una sola imagen o muy pocas fotos puede haber alternativas similares.

## Encuadre y ajuste a los bordes

El modelo integrado de ML Kit 16.1.7 procesa miniaturas al importar y abrir un proyecto. Dirección artística indica cuántas caras se localizaron. No se guardan las coordenadas faciales. Si no se detecta un rostro, se estima el punto de mayor detalle por contraste local. La app no solicita acceso a Internet.

Las propuestas nuevas exploran 17 desplazamientos por foto y penalizan los cortes, los rostros sobre divisiones y la cobertura por capas superiores. Es una heurística. Una cara puede quedar tapada si falta espacio o si la detección falla. Las composiciones guardadas mantienen sus ajustes. Para revisar una alternativa, abre Dirección artística y elige una propuesta. Para experimentar sin alterar el original, duplica antes el proyecto.

Al arrastrar, el marco se alinea a menos de 7 dp de los bordes y divisiones. Sigue arrastrando para soltarlo. Recortar mueve solo la imagen interna y no activa este ajuste.

## Alineación, capas y foco manual

- **Cuadrícula** alterna entre apagada, tercios y cuartos. Mientras mueves una foto se muestran guías rosas. El imán de 7 dp compara los bordes y centros del marco con los de las demás fotos visibles, el centro y los límites de página y la cuadrícula activa. Sigue arrastrando para soltarlo. Las líneas son ayudas del editor y quedan fuera del JPG.
- **Capas** permite seleccionar incluso una foto tapada o de otra página. **Intercambiar → Elegir de la lista** abre las miniaturas disponibles. Se cambian las fotos con sus tratamientos y puntos focales, manteniendo los marcos en su posición.
- **Punto focal** abre la imagen completa. Toca el detalle importante y pulsa Aplicar. Se centra hasta donde permite el recorte sin dejar huecos. El foco elegido sustituye la detección automática de esa foto en nuevas propuestas. Usa **Usar enfoque automático** para quitarlo.
- **Bloquear** protege la capa y evita mover su tira completa. Mientras haya bloqueos, se conserva la estructura del diseño. En los diseños automáticos, Otra versión redistribuye las fotos libres si hay al menos dos. Desbloquea desde Capas para habilitar cambios de formato, páginas, estilo y orden de capas.
- Los bloqueos y focos manuales se guardan en el proyecto. La cuadrícula es una preferencia temporal de edición.

## SVG y máscaras a mano alzada

**SVG** abre el selector de archivos. Usa dibujos estáticos UTF-8 de hasta 2 MiB con viewBox o dimensiones. Convierte texto y símbolos complejos a trazados. No se admiten scripts, entidades, imágenes incrustadas, patrones ni referencias use. El proyecto conserva una copia privada y utiliza [AndroidSVG 1.4](https://bigbadaboom.github.io/androidsvg/) para renderizarla con transparencia, hasta 900 px en la previsualización y 3000 px en la exportación. Se edita como una capa completa.

Selecciona una foto o SVG y pulsa **Máscara → Dibujar**. Traza un contorno cerrado alrededor de lo que quieres conservar. Se une el último punto con el primero. Puedes reemplazar el trazo, deshacer el último intento, borrar y ver el recorte antes de aplicar. **Quitar máscara** restaura el marco sin recorte libre. Solo se conserva un contorno de hasta 1024 puntos por capa. La máscara se aplica dentro del marco y no modifica el original.

## Proyectos y papelera

Cada importación guarda copias privadas en el dispositivo. **Proyectos** separa **Borradores** y **Mis posts**. Toca una portada para revisar sus páginas y abrirla. Un post se abre como copia editable. **Duplicar** copia el proyecto actual para probar variaciones. Las copias comparten los archivos de imagen.

En **Proyectos**, mantén pulsada una portada o toca **Seleccionar**. Puedes marcar favoritos o mover varios trabajos a **Papelera**. Desde la 0.14 puedes incluir el borrador activo. Si lo seleccionas, se avisa antes de moverlo y después se abre otra composición disponible. Al quitar la última no se genera un borrador vacío. En la papelera, marca los trabajos y elige **Restaurar** para devolver cada uno a su sección. El plazo es de 30 días desde el traslado. **Eliminar para siempre** no se puede deshacer.

Los proyectos ocupan espacio local y se pierden al desinstalar o borrar datos. En **Proyectos**, usa **Respaldar** para guardar el proyecto actual con sus imágenes en un ZIP, o todos los borradores y posts en una carpeta, con un ZIP para cada uno. La papelera, los diseños guardados y los ajustes no se incluyen. **Restaurar** recupera uno o varios respaldos como trabajos nuevos, con su nombre. Los posts vuelven a **Mis posts**. Si una foto está dañada o falta, el proyecto se abre con un recuadro gris en su lugar y se avisa. Un proyecto cuyo archivo está dañado aparece como **Dañado** y se puede mover a la papelera. El menú **•••** permite nombrar, marcar o enviar un trabajo a la papelera. Las fotos privadas siguen disponibles durante el plazo de recuperación. La aplicación no solicita permiso de Internet. Las fotos y los archivos generados permanecen fuera del repositorio.

## Formatos

| Formato | Píxeles por página |
|---|---|
| 4:5 | 1080 × 1350 |
| 1:1 | 1080 × 1080 |
| 3:4 | 1080 × 1440 |
| 9:16 | 1080 × 1920 |
| 4:3 | 1440 × 1080 |
| 16:9 | 1920 × 1080 |

## Historias

Elige **Historia** en **Nuevo lienzo** para abrir una página de 1080 × 1920. Añade o reordena páginas en el editor. Activa **Más → Mostrar zona segura** para dejar espacio en los bordes superior e inferior. La zona segura solo aparece en el editor. En **Vista previa**, toca a la izquierda o derecha para pasar de una historia a otra. **Exportar** guarda un JPG por historia y permite elegir solo la página activa.

### Video

Pulsa **+ Video** en la página activa para elegir un clip SDR del teléfono. Ajusta el inicio y el fin para dejar un máximo de 30 segundos. Puedes silenciar el audio y decidir cuántas capas quedan debajo del video. El video nuevo se coloca por encima de las capas actuales. El encuadre del clip se centra y conserva su proporción. Abre **Vista previa** y pulsa reproducir para ver la composición. **Editar video** permite cambiar o quitar el clip.

Cada página con video se exporta como MP4 en Movies/CHROMA en Android 10 y posteriores. Las demás páginas se guardan como JPG. Los respaldos ZIP incluyen las fuentes de video para restaurar el proyecto aunque hayas borrado el original del teléfono.

## Desarrollo

Si trabajas con un agente de código, empieza por [AGENTS.md](AGENTS.md).

Consulta la [guía de publicación](docs/PUBLICAR.md), la [configuración inicial](SETUP.md), el [documento maestro](docs/CHROMA.md) y la [especificación V2](docs/CHROMA-V2.txt). La versión 0.1 de SETUP.md documenta la prueba de entorno, sustituida por el editor.

Abre la raíz en Android Studio y ejecuta el módulo `app`, o desde la terminal:

```sh
source ./android-env.sh
./gradlew :app:assembleDebug
bash tests/check.sh
```

El script ejecuta las pruebas y lint, y funciona en macOS y Linux. Respeta JAVA_HOME y ANDROID_HOME si ya están definidos y no necesita emulador. Las pruebas están en `app/src/test` y cubren la geometría del motor, los proyectos y su migración, los respaldos, el dibujo, la resolución de exportación y el estado del editor. GitHub Actions las ejecuta y compila la app en cada cambio. El motor se prueba con 8208 combinaciones de formatos, cantidades, estilos y semillas. En un emulador ARM64 API 37 se comprobó el arranque y la exportación de 18 JPG (tres por formato), sus dimensiones y la restauración de 4:3 mediante Deshacer desde 16:9. Se reimportó un JPG y se exportó en dos páginas tras inicializar el factor de muestreo en 1 para evitar una división por cero. La versión 0.14 publicada se comprobó en un Pixel 7a con Android 17: actualización desde la 0.12, edición de texto, exportación de dos páginas 4:5, papelera y restauración. Pendientes la validación con fotografías reales y las pruebas de rendimiento en teléfono físico.

## Licencia

CHROMA se distribuye con la [licencia MIT](LICENSE). Las bibliotecas de terceros, incluido ML Kit de Google, conservan sus propias condiciones.

[Prueba de la 0.15 en Android](docs/versions/V0.15-PRUEBA.md) · [Plan 0.15](docs/versions/V0.15.md) · [Referencias creativas](docs/research/REFERENCIAS.md)
