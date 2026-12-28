# CHROMA 0.13 · Revisión de uso

## Conclusión

La tarea prioritaria es limpiar una biblioteca con portadas parecidas sin perder una composición. Conviene distinguir las copias antes de proponer más acciones. La papelera de 30 días ya protege esos recursos. El siguiente paso recomendado es distinguir las variantes de un trabajo antes de seleccionar varias.

Revisión del código y recorrido en un emulador Android API 37 a 1080 × 2400 con contenido de muestra. Las referencias externas proceden de las guías de uso. No se hicieron entrevistas ni pruebas con usuarios. Las observaciones del editor y la exportación requieren validación en un teléfono físico.

## Cambios realizados

| Problema | Referencia | Decisión |
|---|---|---|
| El menú de cada tarjeta obligaba a repetir el borrado. | [Google Fotos para Android](https://support.google.com/photos/answer/6128858?hl=es&co=GENIE.Platform%3DAndroid) permite la selección prolongada y coloca la acción de borrado abajo. | Mantener pulsada una portada activa el modo de selección. Cada toque añade o quita un trabajo. El contador y las acciones permanecen visibles. |
| Un gesto oculto es difícil de descubrir. | [Fotos de Apple](https://support.apple.com/es-es/guide/iphone/iphee7aff030/ios) ofrece Seleccionar para elegir varios elementos. | Botón Seleccionar, casillas, Cancelar y salida con Atrás. El borrador abierto se identifica y queda protegido. |
| Seleccionar todos podría borrar trabajos fuera del filtro. | [Files de Google](https://support.google.com/files/answer/10607740?hl=es) muestra la cantidad de archivos antes de moverlos a la papelera. | Todos abarca la lista filtrada completa, incluidas las tarjetas fuera de pantalla. Se separan borradores y posts. La confirmación indica la cantidad y los favoritos incluidos. El primer paso mueve a la papelera. El borrado definitivo exige otra confirmación dentro de ella. |

## Próximas mejoras por prioridad

| Prioridad | Hallazgo | Cambio y prueba de aceptación |
|---|---|---|
| Alta | Las copias restauradas llevan una fecha nueva y a menudo comparten portada y título. | Guardar fecha de origen y relación con el post. Mostrar páginas y una segunda miniatura. Comparar dos variantes sin abrir el editor. Nunca deduplicar solo por portada. |
| Alta | El primer arranque mostró un indicador de carga prolongado durante el análisis de las muestras en el emulador. | Abrir una muestra precalculada. Medir hasta la primera interacción en un teléfono sin proyectos. |
| Media | Respaldar, Restaurar y Duplicar aparecen junto al listado pero afectan al proyecto actual o crean uno nuevo. | Mover el respaldo y la duplicación a cada tarjeta. Mantener Importar respaldo en la biblioteca. Probar restauración múltiple con progreso, errores individuales y cancelación. |
| Media | Cambiar una foto, editar su encuadre y mover el carrusel dependen de gestos y modos distintos. | Enseñar el gesto al primer uso. Mantener un indicador de Recortar. Probar mover una capa entre dos páginas y luego ajustar su encuadre sin desplazar el lienzo. |
| Media | En pantallas estrechas varias herramientas del editor requieren desplazamiento lateral. | Medir con ancho de 360 dp, letra al 150 % y TalkBack. Verificar acceso a vista previa, exportación y confirmaciones sin solapamientos. |

## Prueba propuesta para la próxima iteración

Con una biblioteca de prueba de 25 trabajos, pedir a cinco personas que protejan dos favoritos, borren tres pruebas, encuentren una copia concreta y exporten el carrusel. Registrar qué tareas completan sin ayuda, selecciones equivocadas, tiempo y retrocesos. Objetivo de seguridad: cero borrados involuntarios. No usar bibliotecas personales en este ensayo.

## Comparativa de cinco flujos de edición

**Decisión propuesta para 0.14.** Priorizar versiones y selección de capas. En la biblioteca que motivó el cambio, restaurar ocho posts también produjo ocho borradores. Con portadas casi iguales, seleccionar más rápido aumenta la posibilidad de equivocarse. En el editor, la misma ambigüedad aparece al intentar tocar una foto tapada por otra. En ambos casos conviene mostrar qué se va a modificar antes de actuar.

**Alcance.** Se revisaron las fichas y guías oficiales enlazadas, el código de CHROMA y la biblioteca del emulador. Las guías describen patrones disponibles en los productos. Los recorridos y objetivos de abajo son propuestas para CHROMA. No se midieron tiempos de competidores ni se probaron sus aplicaciones instaladas.

### 1 · SCRL y la continuidad entre páginas

[La ficha Android de SCRL](https://play.google.com/store/apps/details?id=com.appostrophe.scrl&hl=en) presenta un lienzo libre y plantillas para carruseles continuos. En CHROMA se puede mover una foto entre páginas y revisar el resultado en Vista previa. El selector de plantillas y la previsualización se abren por separado. La portada por sí sola oculta el ritmo de las páginas interiores.

**Prototipo.** En Plantillas, ofrecer una tira desplazable con la portada y los dos cortes siguientes, renderizada con las fotos elegidas. Mostrar páginas, fotos necesarias y formato. Al probar otra composición, conservar el recorte manual y ofrecer Crear variante antes de reemplazar. Mantener el lienzo libre accesible sin plantilla.

**Prueba.** Colocar un retrato junto al corte 2–3 de un carrusel 4:5, comparar dos plantillas y cancelar. Verificar que la cara siga visible y que la composición inicial conserve posición y zoom. Repetir en 1:1 y 9:16. Comparar la tira de vista previa con las páginas exportadas.

### 2 · Canva y la selección de capas superpuestas

[El panel de capas de Canva](https://www.canva.com/help/finding-and-arranging-layers/) permite localizar y seleccionar elementos. [La guía de agrupación](https://www.canva.com/help/layer-group-align/) relaciona orden, alineación y grupo. En CHROMA, Capas enumera miniatura, página y bloqueo. Al frente y Al fondo viven en Más. El diálogo de capas se cierra al elegir.

**Prototipo.** Usar una bandeja inferior que deje visible el lienzo. Resaltar la misma capa en ambos lugares. Filtrar por página actual, con opción de ver todas. Mostrar ojo, candado y asa de orden. Para fotos entre páginas, una sola fila con ambas páginas. Ofrecer subir o bajar un nivel también sin arrastrar, para TalkBack.

**Prueba.** Seleccionar una foto oculta por dos marcos, subirla un nivel y bloquearla sin mover el texto superior. Verificar el orden en la exportación y que Deshacer revierta una operación cada vez.

### 3 · Lightroom y las variantes de un mismo trabajo

[Lightroom guarda versiones de edición](https://helpx.adobe.com/lightroom/mobile/review-rate-and-manage-versions/create-versions-of-your-photo-edits.html) y [permite comparar manteniendo pulsado](https://helpx.adobe.com/lightroom/mobile/get-started/gesture-controls-in-lightroom-for-mobile.html). En CHROMA ya existen Duplicar, Otra versión y Guardar versión actual. Cada acción tiene un destino diferente. Un post restaurado desde ZIP aparece además como borrador.

**Prototipo.** Una ficha por proyecto, con variantes nombradas y una etiqueta de última exportación. Conservar identificador de origen, orden de páginas y fecha de creación al respaldar. En las copias anteriores, permitir agrupar manualmente. Nunca fusionar trabajos automáticamente por parecido de portada. Limitar el gesto de comparar a Efectos para que no compita con la pulsación larga del editor.

**Prueba.** Crear tres variantes con portada idéntica y distinta página 3. Identificar cuál se exportó, comparar esa página y recuperar la segunda sin sustituir la tercera. Al restaurar una copia, conservar su relación con el original sin compartir cambios futuros.

### 4 · VSCO y la coherencia visual en serie

[Las recetas de VSCO](https://support.vsco.co/en/articles/12698502-how-to-create-and-apply-a-recipe) y [copiar ajustes](https://support.vsco.co/en/articles/12698498-how-do-i-copy-and-paste-my-edits-to-content) facilitan repetir un acabado. CHROMA ya permite guardar estilos, pero Mis estilos es la sexta pestaña horizontal de Efectos. Para aplicar uno a varias fotos, hoy se repite la operación individual.

**Prototipo.** En Efectos mostrar recientes con miniaturas reales y un botón Copiar ajustes. Elegir destinos mediante casillas. Por defecto transferir color, grano e intensidad. Bordes y marcos se incluyen solo si se seleccionan. Excluir capas bloqueadas, punto focal, máscara y geometría. Mostrar qué fotos cambiarán y permitir deshacer el lote completo.

**Prueba.** Aplicar una receta a seis de ocho fotos, con una capa bloqueada y una foto que cruza dos páginas. Comparar el número de pasos con la edición individual. Comprobar que la capa compartida reciba el ajuste una vez y que ninguna posición cambie.

### 5 · CapCut y el control directo en la vista previa

[CapCut describe la selección de una superposición en la tira y su ajuste en pantalla](https://www.capcut.com/resource/how-to-add-an-overlay-to-a-video). En CHROMA dos dedos navegan el carrusel y, dentro de Recortar, ajustan la imagen. Un dedo desplaza la capa y la esquina gira y escala. El riesgo es confundir el marco con su contenido.

**Prototipo.** Conservar dos dedos para navegar. Mostrar un asa de rotación y una acción Recortar junto al borde seleccionado, fuera del rostro. Dentro del recorte, atenuar el exterior y mostrar una indicación persistente junto a Hecho. Retirar los controles al arrastrar o abrir la vista previa. Evitar trasladar una línea de tiempo de vídeo a un carrusel estático.

**Prueba.** Recorrer cuatro páginas, mover una capa, girarla, recortar su interior y volver al lienzo. Registrar cada movimiento de cámara involuntario. Repetir con una foto pequeña en una esquina y con una foto de fondo.

## Secuencia de validación

1. **Biblioteca y versiones.** Probar selección, recuperación y comparación con 25 trabajos e imágenes repetidas. Objetivo de producto: al menos cuatro de cinco participantes encuentran la variante pedida sin ayuda y ninguno pierde un trabajo.
2. **Capas y gestos.** Comparar la interfaz actual y la bandeja propuesta alternando el orden entre participantes. Registrar primera acción, deshacer involuntario, tiempo y errores de selección. Objetivo: reducir errores sin reducir el espacio útil al mover una capa.
3. **Plantillas y estilos.** Probar con dos álbumes, uno de viajes y otro de retratos. Comprobar continuidad, tiempo hasta la primera exportación y cuántos recortes deben rehacerse. Decidir si adelantar esta fase según los errores registrados.
4. **Accesibilidad.** Repetir selección, recuperación y borrado con TalkBack y letra al 150 %. Exigir que se anuncien la sección, el número seleccionado y el carácter definitivo de la última confirmación.

Los objetivos son criterios para una futura prueba moderada. Los resultados técnicos de la 0.13 se documentan en [SETUP.md](../SETUP.md).
