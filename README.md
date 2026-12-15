# CHROMA Photos

Editor local de carruseles fotográficos para Android. Prototipo 0.2 con Kotlin y Jetpack Compose.

## Probar el editor

Abre la raíz del repositorio en Android Studio, sincroniza Gradle y ejecuta el módulo app. La muestra contiene seis ilustraciones generadas en el dispositivo. Para usar imágenes propias, pulsa **＋ Fotos** y elige de 1 a 12 archivos.

- Cierra el selector con Atrás o deslízalo hacia abajo si aparece como panel. Después de elegir, pulsa **Volver al editor** para conservar la página y el diseño, o **Importar** para crear otro proyecto.
- Elige de 1 a 6 páginas y una dirección visual entre Papel, Tinta y Croma.
- En propuestas de dos o más páginas, al menos una imagen atraviesa una división. La tira superior muestra el carrusel unido. Toca una miniatura para editar esa página. La línea inferior indica la página activa y no forma parte de la exportación.
- Pulsa **Otra versión** para regenerar. Arrastra una foto para moverla y usa **Deshacer** para recuperar el estado anterior.
- Toca **4:5 ▾** para elegir el formato de todo el carrusel. La posición relativa y los cruces se conservan. El recorte centrado se ajusta al marco sin deformar las imágenes. **Deshacer** recupera el formato anterior.
- **Exportar** guarda un JPG por página en Pictures/CHROMA desde Android 10. En versiones anteriores se solicita una carpeta.

## Collage y retícula

Los proyectos nuevos con varias imágenes empiezan en Collage. Para aplicar el efecto a un proyecto anterior selecciona **Collage**. El generador usa fotos de fondo a sangre y coloca encima instantáneas y negativos según la cantidad de imágenes. **Otra versión** conserva el modo. **Retícula** vuelve a separar las fotos. Cambiar de modo regenera la composición. Usa Deshacer para recuperar los ajustes o duplica antes de experimentar.

Toca una capa y pulsa **Marco** para alternar entre foto sin borde, instantánea y película. Pellizca sobre la foto para redimensionar su marco. Activa **Recortar** para mover o ampliar la imagen dentro del marco. El desplazamiento queda limitado al área sobrante de la imagen. Si no hay margen, amplía primero.

## Proyectos y edición

Cada importación guarda copias privadas en el dispositivo. Al abrir la app se recupera el último diseño. En **Proyectos** puedes abrir por fecha o duplicar el actual para probar variaciones. Las copias del proyecto comparten los archivos de imagen.

Toca una foto. Usa − y + para cambiar la ampliación entre 100 y 400 %, gira en pasos de 90° o desliza la barra lateralmente para cambiar el orden de las capas. Regenerar el diseño sustituye los ajustes manuales. Deshacer solo conserva el historial de la sesión actual.

Los proyectos ocupan espacio local y se pierden al desinstalar o borrar datos. Todavía no hay eliminación individual ni copia de seguridad de proyectos editables. La aplicación no solicita permiso de Internet. Las fotos y los archivos generados permanecen fuera del repositorio.

| Formato | Píxeles por página |
|---|---|
| 4:5 | 1080 × 1350 |
| 1:1 | 1080 × 1080 |
| 3:4 | 1080 × 1440 |
| 9:16 | 1080 × 1920 |
| 4:3 | 1440 × 1080 |
| 16:9 | 1920 × 1080 |

## Desarrollo

Consulta la [configuración inicial](SETUP.md), el [documento maestro](docs/CHROMA.md) y la [especificación V2](docs/CHROMA-V2.txt). La versión 0.1 de SETUP.md documenta la prueba de entorno, sustituida por el editor.

En macOS con Android Studio instalado en la ruta habitual, ejecuta desde la raíz:

```sh
source ./android-env.sh
./gradlew :app:assembleDebug
bash tests/check.sh
```

La prueba de geometría usa el compilador Kotlin incluido en la distribución de Gradle del proyecto. Se probaron 8208 combinaciones de formatos, cantidades, estilos y semillas. En un emulador ARM64 API 37 se comprobó el arranque y la exportación de 18 JPG (tres por formato), sus dimensiones y la restauración de 4:3 mediante Deshacer desde 16:9. Se reimportó un JPG y se exportó en dos páginas tras inicializar el factor de muestreo en 1 para evitar una división por cero. Pendientes la validación con fotografías reales y las pruebas de rendimiento en teléfono físico.

## Tira de película

Con tres o más fotos, elige **Tira** para generar negativos numerados sobre un fondo continuo. Desde cuatro fotos se añade una instantánea inclinada. Arrastra un fotograma para mover toda su tira y usa **Recortar** para ajustar únicamente la imagen seleccionada. La tira se mantiene dentro del lienzo. Los marcos sueltos ofrecen **Inclinar** en pasos de 3°. Los proyectos anteriores conservan su composición hasta que cambies de modo o generes otra versión.

## Efectos por fotografía

Toca una foto y abre **Efectos**. El panel muestra la página actual. **Aplicar** guarda el conjunto como una operación que puedes deshacer. **Cancelar** descarta la prueba.

- **Filtros** ofrece Original, Cálido, Frío, Cine, Lavado y B/N. La intensidad mezcla cada tratamiento con el color original. Son interpretaciones propias sin calibración de películas comerciales.
- **Texturas** permite combinar grano, viñeta y fuga de luz con intensidad independiente. El grano se genera con semilla fija.
- **Marcos** incluye TV CRT con carcasa, pantalla redondeada, reflejo y líneas de barrido, y VHS con indicador de reproducción, contador decorativo y ruido de seguimiento. Los fotogramas de una tira conservan su marco compartido.

Al regenerar, cada foto mantiene filtro y texturas. Los marcos y el recorte siguen el diseño nuevo. El análisis cromático usa el original. Los efectos se guardan como parámetros y se dibujan en la vista previa y la exportación sin alterar los archivos de origen.

## Dirección artística

Las nuevas importaciones reciben un estilo inicial. En **Dirección artística** puedes consultar la paleta, el motivo de la recomendación y las vistas continuas de cada alternativa. Desliza la lista para ver todos los estilos. **Generar otras propuestas** cambia la semilla. Cerrar mantiene el proyecto actual. Tocar una propuesta recompone todo el carrusel y permite deshacer.

Galería, Cinemático e Historia en color están disponibles desde una foto. Diario de viaje requiere dos y Archivo analógico tres. El editor conserva filtros y texturas al cambiar la composición. Para mantener intactos encuadres o marcos manuales, duplica el proyecto antes de aplicar una alternativa.

La selección es local y usa reglas interpretables sobre miniaturas originales. El detector local ubica caras sin identificar personas. Con una sola imagen o muy pocas fotos puede haber alternativas similares.

## Encuadre y ajuste a los bordes

El modelo integrado de ML Kit 16.1.7 procesa miniaturas al importar y abrir un proyecto. Dirección artística indica cuántas caras se localizaron. No se guardan las coordenadas faciales. Si no se detecta un rostro, se estima el punto de mayor detalle por contraste local. La app no solicita acceso a Internet.

Las propuestas nuevas exploran 17 desplazamientos por foto y penalizan los cortes, los rostros sobre divisiones y la cobertura por capas superiores. Es una heurística. Una cara puede quedar tapada si falta espacio o si la detección falla. Las composiciones guardadas mantienen sus ajustes. Para revisar una alternativa, abre Dirección artística y elige una propuesta. Para experimentar sin alterar el original, duplica antes el proyecto.

Al arrastrar, el marco se alinea a menos de 7 dp de los bordes y divisiones. Sigue arrastrando para soltarlo. Recortar mueve solo la imagen interna y no activa este ajuste.

## Alineación, capas y foco manual

- **Cuadrícula** alterna entre apagada, tercios y cuartos. Mientras mueves una foto se muestran guías rosas. El imán de 7 dp compara los bordes y centros del marco con los de las demás fotos visibles, el centro y los límites de página y la cuadrícula activa. Sigue arrastrando para soltarlo. Las líneas son ayudas del editor y quedan fuera del JPG.
- **Capas** permite seleccionar incluso una foto tapada o de otra página. **Intercambiar** abre las miniaturas disponibles. Se cambian las fotos con sus tratamientos y puntos focales, manteniendo los marcos en su posición.
- **Punto focal** abre la imagen completa. Toca el detalle importante y pulsa Aplicar. Se centra hasta donde permite el recorte sin dejar huecos. El foco elegido sustituye la detección automática de esa foto en nuevas propuestas. Usa **Usar enfoque automático** para quitarlo.
- **Bloquear** protege la capa y evita mover su tira completa. Mientras haya bloqueos, se conserva la estructura del diseño. Otra versión redistribuye las fotos libres si hay al menos dos. Desbloquea desde Capas para habilitar cambios de formato, páginas, estilo y orden de capas.
- Los bloqueos y focos manuales se guardan en el proyecto. La cuadrícula es una preferencia temporal de edición.
