# CHROMA · Documento maestro de producto y arquitectura

La [especificación V2 íntegra](CHROMA-V2.txt) forma parte de este documento. No se encontró una V1 independiente entre los materiales disponibles. Queda pendiente contrastarla si aparece. El alcance final conserva las secciones 1–20 de V2 y sus ocho fases posteriores a la fase 0.

## Decisiones previas a la implementación

- Una sola escena por proyecto. Smart Create propone escenas, Creative Assistant propone cambios parciales y Free Studio edita directamente. Los tres comparten el historial, los recursos y la salida. Se unifican así las operaciones repetidas de las secciones 2, 13, 14 y 16.
- Fotos, páginas y alternativas son cantidades independientes. Las restricciones explícitas prevalecen sobre el estilo y la puntuación. Si una petición no cabe, se explica el límite y se ofrecen otros valores. Nunca se descarta una foto obligatoria. Los bloqueos futuros impedirán regenerar la zona afectada.
- La selección cromática describe originales. Dirección artística interpreta esos datos. Los filtros futuros añadirán una segunda descripción sin alterar el original. Preferencias locales solo con control para desactivar y borrar.
- Offline, Kotlin, Compose y Canvas Android. Un módulo de aplicación inicial con contratos Kotlin independientes de la interfaz. La identidad de producción es dev.chroma.photos desde 0.12. El desarrollo usa dev.chroma.photos.debug y los prototipos hasta 0.11, dev.chroma.smoke, que sigue siendo el paquete del código.

## Contratos

1. Photo Intelligence recibe un recurso y devuelve identificador, proporción y color dominante estimado en miniatura. Futuro caché por huella y versión del análisis, agrupación semántica y detección de sujetos.
2. Art Direction recibe descriptores y elección editorial. Devuelve fondo, márgenes y separación. Estilos futuros podrán combinarse por compatibilidad explícita.
3. Layout Intelligence recibe fotos, páginas, dirección y semilla. Divide recursivamente regiones según proporción y densidad. Si faltan fotos, extiende una región por varias páginas. Si sobran, alterna densidades. Las divisiones y la asignación son paramétricas.
4. Creative Ranking puntúa candidatos válidos por pérdida de recorte y continuidad cromática. Búsqueda acotada y reproducible para limitar latencia. Son heurísticas, no medidas de belleza. Antes de aumentar el número de candidatos, medir tiempo y memoria con los mismos datos y semillas. Más adelante penalizar similitud entre alternativas y añadir preferencias.
5. Render Engine recibe escena, página, mapa de imágenes y Canvas. Recorta al viewport antes de trasladar las coordenadas globales. La interfaz superpone controles que quedan fuera de la exportación.

## Escena y gramática

Versión 1 en JSON local con imágenes privadas separadas. Cada proyecto es un archivo en files/projects y cada post uno en files/posts, con escritura atómica fuera del hilo de interfaz. Los proyectos de versiones hasta 0.10 se trasladan desde las preferencias al primer uso. Los archivos de la papelera conservan el identificador original y el instante de vencimiento. La limpieza al arrancar o al borrar definitivamente respeta las referencias de proyectos, posts, papelera vigente, historial y portapapeles. Si algún documento no se puede leer, no se elimina ninguna. Una unidad horizontal equivale a la anchura de una página. La altura es el cociente entre alto y ancho del formato elegido. Al cambiar de formato se escalan las posiciones y tamaños verticales de los marcos y se conserva la geometría horizontal. El fondo precede a una lista ordenada de nodos de imagen identificables. Cada nodo referencia un recurso y un rectángulo global. La gramática inicial expande carrusel → regiones → imagen o subdivisión horizontal/vertical; las hojas usan recorte centrado. Un nodo panorámico mantiene su transformación a ambos lados de una división.

Para persistencia, JSON con versionado entero, migraciones secuenciales y rechazo de versiones desconocidas. Separar archivos de imágenes de la escena. Ampliar los nodos con matriz local, opacidad, bloqueo, visibilidad, grupos, máscaras, efectos, texto, formas y texturas. Los marcos contendrán ranuras y capas. Ejemplo de formato propuesto para catálogos externos, todavía sin cargador:

```json
{
  "version": 1,
  "styles": [{"id":"paper","margin":0.06,"gap":0.02,"allowed":["split"]}],
  "frames": [{"id":"print","slots":[[0.04,0.04,0.92,0.88]],"background":"#FFFDF5"}],
  "primitives": [{"id":"split","axis":["x","y"],"fraction":[0.35,0.65],"children":2}]
}
```

## Primera entrega y aceptación

Importar 1–12 fotos o usar una muestra original. Usar todas las fotos, elegir 1–6 páginas en uno de los seis formatos del editor, variar el diseño y el fondo, mover imágenes y deshacer. Exportar una imagen por página en orden. Se recupera el último proyecto con su página, capas, ampliaciones y giros. La edición libre completa, modos separados, catálogos, filtros, plantillas y aprendizaje quedan en el plan V2.

- Probar determinismo, cobertura de fotos, límites y continuidad con 1/3, 6/8, 15/8, 30/10 y 50/12 fotos/páginas en el motor. Los últimos casos superan a propósito los controles de la interfaz.
- En emulador comprobar arranque, generación, edición, exportación y reimportación. Verificar cantidad y dimensiones de salida. Pendientes pruebas en teléfono, Android 8, fotos giradas, memoria baja y revisión humana con series reales.
- Riesgos principales: picos al decodificar originales, pérdida de detalle al ampliar miniaturas, recortes de caras, permisos de proveedores y complejidad de estilos. Limitar muestras, trabajar fuera del hilo UI y exportar página a página. No incorporar material propietario. Registrar procedencia y licencia de recursos futuros.

## Dirección artística implementada

Una muestra de 48 × 48 puntos estima color dominante, luminosidad media, desviación de luminosidad y saturación. La paleta parte del color dominante con menor distancia RGB acumulada y añade hasta tres colores distintos por máxima separación. El orden de decisión prioriza oscuridad u orientación horizontal, saturación, contraste en series de cinco o más imágenes y mezcla de orientaciones. Galería es la opción de reserva.

Cada dirección evalúa 18 candidatos por ronda. El coste combina pérdida estimada de recorte ponderada por tamaño, transiciones de color, protagonismo y contraste de portada y repetición respecto al diseño anterior. El resultado depende de la serie, formato, páginas, dirección, ronda y escena de partida. Es una heurística editorial pendiente de calibración con fotografías reales. Las pruebas incluyen las cinco reglas y 2082 configuraciones editoriales de geometría, cobertura, continuidad y determinismo.

## Free Studio

El editor manual comparte Scene, Node y Canvas con las propuestas editoriales. Kind distingue foto, texto, forma y textura. Los nodos gráficos usan un recurso lógico sin mapa de bits. Los atributos opcionales se agregan al final del registro de capa y los proyectos anteriores se leen con valores predeterminados. La escena guarda el formato, los fondos por página y el modo de creación. Los álbumes sin recursos se distinguen de la muestra incluida. Las operaciones de historial conservan las referencias de los recursos correspondientes.

Los grupos admiten traslación y escala comunes. Las capas se pueden copiar entre proyectos de la misma sesión sin subir fotos a ningún servicio. Las texturas se generan con semillas fijas. Los elementos y las máscaras se recortan en el espacio global, antes de exportar una página a la vez. La cuadrícula, la selección y la ampliación de inspección solo se dibujan en el editor.

Límites actuales: hasta 12 páginas y 24 imágenes distintas por álbum manual. Los recursos personalizados se importan como imágenes compatibles con el selector de Android. El importador SVG conserva el documento local y lo rasteriza al abrir y exportar. Los contornos libres se guardan normalizados respecto al marco. Se recomienda duplicar antes de una recomposición. El guardado automático es local y no reemplaza una copia de seguridad.
