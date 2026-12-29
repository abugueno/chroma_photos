# CHROMA Photos

Editor local de carruseles fotográficos para Android. Desarrollado con Kotlin y Jetpack Compose. Consulta la [política de privacidad](docs/PRIVACIDAD.md).

## Free Studio

Abre la raíz en Android Studio y ejecuta el módulo app. El último proyecto se recupera al abrir. Si tu selección muestra herramientas de capa, pulsa **Listo** para volver al menú de creación. Las filas de herramientas se desplazan horizontalmente.

1. Pulsa **Nuevo** para empezar con un lienzo vacío. Elige uno de seis formatos y entre 1 y 12 páginas. Puedes seguir editando un diseño automático desde el menú **Editorial ▾**.
2. **Foto** añade un archivo del selector de Android al proyecto actual, incluidos PNG transparentes. **Automático** abre una selección de hasta 12 fotos para crear otro proyecto. El límite de Free Studio es de 24 imágenes distintas por proyecto.
3. **Texto** permite añadir títulos y párrafos con saltos manuales. Toca el nombre de la fuente para alternar negrita, serif, monoespaciada y cursiva. **Forma** ofrece ocho geometrías. **Fondo** permite usar una muestra o valor hexadecimal en una página o en todo el carrusel. **Textura** añade papel, rayado o arañazos como capa. Las imágenes externas compatibles pueden usarse como recursos mediante Foto.
4. Toca una capa, arrástrala o pellizca para redimensionar. **Transformar** ajusta ancho, alto, inclinación y opacidad. **Máscara** recorta la foto sin cambiar el original. Usa **Zoom** para ampliar y desplazar la vista y **Restablecer** para editar de nuevo.
5. Con **Selección** activa, toca otras capas en el lienzo o en **Capas**. Desplaza las herramientas para agrupar, duplicar, copiar, bloquear, ocultar, reordenar o quitar elementos. **Alinear** incluye distribución para tres o más elementos. **Copiar** y **Pegar** funcionan entre proyectos durante la misma sesión, sin usar el portapapeles del sistema.
6. **Páginas** añade al final o elimina la página actual con confirmación. La tira inferior muestra el carrusel continuo. El selector de formato conserva la posición relativa de los elementos.
7. **Exportar** guarda un JPG por página en Pictures/CHROMA desde Android 10. En versiones anteriores se solicita una carpeta. Las guías y el zoom de la vista no afectan a la salida.

El panel **Editorial** rehace la composición con los recursos fotográficos del álbum. Sustituye las capas manuales. Duplica el proyecto antes si quieres mantener ambas versiones. El historial de deshacer y rehacer conserva hasta 40 estados durante la sesión. Las capas y fondos se guardan automáticamente.

## Collage y retícula

Los proyectos automáticos comienzan con la dirección recomendada. Para aplicar el efecto a un proyecto anterior selecciona **Collage**. El generador usa fotos de fondo a sangre y coloca encima instantáneas y negativos según la cantidad de imágenes. **Otra versión** conserva el modo. **Retícula** vuelve a separar las fotos. Cambiar de modo regenera la composición. Usa Deshacer para recuperar los ajustes o duplica antes de experimentar.

Toca una capa y pulsa **Efectos → Marcos** para alternar entre foto sin borde, instantánea y película. Pellizca sobre la foto para redimensionar su marco. Activa **Recortar** para mover o ampliar la imagen dentro del marco. El desplazamiento queda limitado al área sobrante de la imagen. Si no hay margen, amplía primero.

## Proyectos y edición

Cada importación guarda copias privadas en el dispositivo. Al abrir la app se recupera el último diseño. En **Proyectos** puedes abrir por fecha o duplicar el actual para probar variaciones. Las copias del proyecto comparten los archivos de imagen.

Toca una foto. Usa Zoom − y Zoom + para cambiar la ampliación entre 100 y 400 %, gira en pasos de 90° o desliza la barra lateralmente para cambiar el orden de las capas. Regenerar el diseño sustituye los ajustes manuales. Deshacer solo conserva el historial de la sesión actual.

En **Proyectos**, mantén pulsada una portada o toca **Seleccionar**. Puedes marcar favoritos o mover varios trabajos a **Papelera**. Desde la 0.14 puedes incluir el borrador activo. Si lo seleccionas, se avisa antes de moverlo. Al quitar el último borrador no se genera uno vacío. En la papelera, toca las miniaturas y elige **Restaurar** para devolver cada una a su sección. El plazo es de 30 días desde el traslado. **Eliminar para siempre** no se puede deshacer.

Los proyectos ocupan espacio local y se pierden al desinstalar o borrar datos. En **Proyectos**, usa **Respaldar** para guardar el proyecto actual con sus imágenes en un ZIP y **Restaurar** para recuperarlo como proyecto nuevo. El menú **•••** permite nombrar, marcar o enviar un trabajo a la papelera. Las fotos privadas siguen disponibles durante el plazo de recuperación. La aplicación no solicita permiso de Internet. Las fotos y los archivos generados permanecen fuera del repositorio.

| Formato | Píxeles por página |
|---|---|
| 4:5 | 1080 × 1350 |
| 1:1 | 1080 × 1080 |
| 3:4 | 1080 × 1440 |
| 9:16 | 1080 × 1920 |
| 4:3 | 1440 × 1080 |
| 16:9 | 1920 × 1080 |

## Historias

Elige **Historia** en **Nuevo Free Studio** para abrir una página de 1080 × 1920. Añade o reordena páginas en el editor. Activa **Mostrar guías** para dejar espacio en los bordes superior e inferior. Las guías solo aparecen en el editor. En **Vista previa**, toca a la izquierda o derecha para pasar de una historia a otra. **Exportar** guarda un JPG por historia y permite elegir solo la página activa.

### Video

Pulsa **+ Video** en la página activa para elegir un clip del teléfono. Ajusta el inicio y el fin para dejar un máximo de 30 segundos. Puedes silenciar el audio y decidir cuántas capas quedan debajo del video. El encuadre del clip se centra y conserva su proporción. Abre **Vista previa** y pulsa reproducir para ver la composición. **Editar video** permite cambiar o quitar el clip.

Cada página con video se exporta como MP4 en Movies/CHROMA en Android 10 y posteriores. Las demás páginas se guardan como JPG. Los respaldos ZIP incluyen las fuentes de video para restaurar el proyecto aunque hayas borrado el original del teléfono.

## Desarrollo

Consulta la [guía de publicación](docs/PUBLICAR.md), la [configuración inicial](SETUP.md), el [documento maestro](docs/CHROMA.md) y la [especificación V2](docs/CHROMA-V2.txt). La versión 0.1 de SETUP.md documenta la prueba de entorno, sustituida por el editor.

En macOS con Android Studio instalado en la ruta habitual, ejecuta desde la raíz:

```sh
source ./android-env.sh
./gradlew :app:assembleDebug
bash tests/check.sh
```

El script funciona en macOS y Linux. Respeta JAVA_HOME y ANDROID_HOME si ya están definidos y no necesita emulador. Las pruebas están en `app/src/test` y cubren la geometría del motor, los proyectos y su migración, los respaldos, el dibujo, la resolución de exportación y el estado del editor. GitHub Actions las ejecuta y compila la app en cada cambio. El motor se prueba con 8208 combinaciones de formatos, cantidades, estilos y semillas. En un emulador ARM64 API 37 se comprobó el arranque y la exportación de 18 JPG (tres por formato), sus dimensiones y la restauración de 4:3 mediante Deshacer desde 16:9. Se reimportó un JPG y se exportó en dos páginas tras inicializar el factor de muestreo en 1 para evitar una división por cero. Pendientes la validación con fotografías reales y las pruebas de rendimiento en teléfono físico.

## Tira de película

Con tres o más fotos, elige **Tira** para generar negativos numerados sobre un fondo continuo. Desde cuatro fotos se añade una instantánea inclinada. Arrastra un fotograma para mover toda su tira y usa **Recortar** para ajustar únicamente la imagen seleccionada. La tira se mantiene dentro del lienzo. Los marcos sueltos ofrecen **Inclinar** en pasos de 3°. Los proyectos anteriores conservan su composición hasta que cambies de modo o generes otra versión.

## Efectos por fotografía

Toca una foto y abre **Efectos**. El panel muestra la página actual. **Aplicar** guarda el conjunto como una operación que puedes deshacer. **Cancelar** descarta la prueba.

- **Filtros** ofrece Original, Cálido, Frío, Cine, Lavado y B/N. La intensidad mezcla cada tratamiento con el color original. Son interpretaciones propias sin calibración de películas comerciales.
- **Texturas** permite combinar grano, viñeta y fuga de luz con intensidad independiente. El grano se genera con semilla fija.
- **Marcos** incluye TV CRT con carcasa, pantalla redondeada, reflejo y líneas de barrido, y VHS con indicador de reproducción, contador decorativo y ruido de seguimiento. Los fotogramas de una tira conservan su marco compartido.

Al regenerar, cada foto mantiene filtro, texturas y giro. Los marcos y el recorte siguen el diseño nuevo. El análisis cromático usa el original. Los efectos se guardan como parámetros y se dibujan en la vista previa y la exportación sin alterar los archivos de origen.

## Dirección artística

Las nuevas importaciones reciben un estilo inicial. En **Dirección artística** puedes consultar la paleta, el motivo de la recomendación y las vistas continuas de cada alternativa. Desliza la lista para ver todos los estilos. **Generar otras propuestas** cambia la semilla. Cerrar mantiene el proyecto actual. Tocar una propuesta recompone todo el carrusel y permite deshacer.

Galería, Cinemático e Historia en color están disponibles desde una foto. Diario de viaje requiere dos y Archivo analógico tres. El editor conserva filtros y texturas al cambiar la composición. Para mantener intactos encuadres o marcos manuales, duplica el proyecto antes de aplicar una alternativa.

La selección es local y usa reglas interpretables sobre miniaturas originales. El detector local ubica caras sin identificar personas. Con una sola imagen o muy pocas fotos puede haber alternativas similares.

## Encuadre y ajuste a los bordes

El modelo integrado de ML Kit 16.1.7 procesa miniaturas al importar y abrir un proyecto. Dirección artística indica cuántas caras se localizaron. No se guardan las coordenadas faciales. Si no se detecta un rostro, se estima el punto de mayor detalle por contraste local. La app no solicita acceso a Internet.

Las propuestas nuevas exploran 17 desplazamientos por foto y penalizan los cortes, los rostros sobre divisiones y la cobertura por capas superiores. Es una heurística. Una cara puede quedar tapada si falta espacio o si la detección falla. Las composiciones guardadas mantienen sus ajustes. Para revisar una alternativa, abre Dirección artística y elige una propuesta. Para experimentar sin alterar el original, duplica antes el proyecto.

Al arrastrar, el marco se alinea a menos de 7 dp de los bordes y divisiones. Sigue arrastrando para soltarlo. Recortar mueve solo la imagen interna y no activa este ajuste.

## Alineación, capas y foco manual

- **Guías** alterna entre apagada, tercios y cuartos. Mientras mueves una foto se muestran guías rosas. El imán de 7 dp compara los bordes y centros del marco con los de las demás fotos visibles, el centro y los límites de página y la cuadrícula activa. Sigue arrastrando para soltarlo. Las líneas son ayudas del editor y quedan fuera del JPG.
- **Capas** permite seleccionar incluso una foto tapada o de otra página. **Intercambiar** abre las miniaturas disponibles. Se cambian las fotos con sus tratamientos y puntos focales, manteniendo los marcos en su posición.
- **Punto focal** abre la imagen completa. Toca el detalle importante y pulsa Aplicar. Se centra hasta donde permite el recorte sin dejar huecos. El foco elegido sustituye la detección automática de esa foto en nuevas propuestas. Usa **Usar enfoque automático** para quitarlo.
- **Bloquear** protege la capa y evita mover su tira completa. Mientras haya bloqueos, se conserva la estructura del diseño. Otra versión redistribuye las fotos libres si hay al menos dos. Desbloquea desde Capas para habilitar cambios de formato, páginas, estilo y orden de capas.
- Los bloqueos y focos manuales se guardan en el proyecto. La cuadrícula es una preferencia temporal de edición.

## SVG y máscaras a mano alzada

**SVG** abre el selector de archivos. Usa dibujos estáticos UTF-8 de hasta 2 MiB con viewBox o dimensiones. Convierte texto y símbolos complejos a trazados. No se admiten scripts, entidades, imágenes incrustadas, patrones ni referencias use. El proyecto conserva una copia privada y utiliza [AndroidSVG 1.4](https://bigbadaboom.github.io/androidsvg/) para renderizarla con transparencia, hasta 900 px en la previsualización y 3000 px en la exportación. Se edita como una capa completa.

Selecciona una foto o SVG y pulsa **Máscara → Dibujar**. Traza un contorno cerrado alrededor de lo que quieres conservar. Se une el último punto con el primero. Puedes reemplazar el trazo, deshacer el último intento, borrar y ver el recorte antes de aplicar. **Quitar máscara** restaura el marco sin recorte libre. Solo se conserva un contorno de hasta 1024 puntos por capa. La máscara se aplica dentro del marco y no modifica el original.

## Licencia

CHROMA se distribuye con la [licencia MIT](LICENSE). Las bibliotecas de terceros, incluido ML Kit de Google, conservan sus propias condiciones.

## Desarrollo

[Plan 0.15](docs/versions/V0.15.md) · [Referencias creativas](docs/research/REFERENCIAS.md) · [Guía para continuar](docs/MODEL_HANDOFF.md)
