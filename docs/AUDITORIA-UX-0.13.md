# CHROMA 0.13 · Revisión de uso

## Conclusión

La tarea prioritaria es limpiar una biblioteca con portadas parecidas sin perder una composición. Conviene distinguir las copias antes de proponer más acciones. La siguiente mejora recomendada es una papelera recuperable que conserve los recursos compartidos.

Revisión del código y recorrido en un emulador Android API 37 a 1080 × 2400 con contenido de muestra. Las referencias externas proceden de las guías de uso. No se hicieron entrevistas ni pruebas con usuarios. Las observaciones del editor y la exportación requieren validación en un teléfono físico.

## Cambios realizados

| Problema | Referencia | Decisión |
|---|---|---|
| El menú de cada tarjeta obligaba a repetir el borrado. | [Google Fotos para Android](https://support.google.com/photos/answer/6128858?hl=es&co=GENIE.Platform%3DAndroid) permite la selección prolongada y coloca la acción de borrado abajo. | Mantener pulsada una portada activa el modo de selección. Cada toque añade o quita un trabajo. El contador y las acciones permanecen visibles. |
| Un gesto oculto es difícil de descubrir. | [Fotos de Apple](https://support.apple.com/es-es/guide/iphone/iphee7aff030/ios) ofrece Seleccionar para elegir varios elementos. | Botón Seleccionar, casillas, Cancelar y salida con Atrás. El borrador abierto se identifica y queda protegido. |
| Seleccionar todos podría borrar trabajos fuera del filtro. | [Files de Google](https://support.google.com/files/answer/10607740?hl=es) muestra la cantidad de archivos antes de moverlos a la papelera. | Todos abarca la lista filtrada completa, incluidas las tarjetas fuera de pantalla. Se separan borradores y posts. La confirmación indica la cantidad y los favoritos incluidos. El borrado en CHROMA aún es definitivo. |

## Próximas mejoras por prioridad

| Prioridad | Hallazgo | Cambio y prueba de aceptación |
|---|---|---|
| Alta | No hay recuperación tras confirmar un borrado accidental. | Papelera local. Restaurar un lote después de reiniciar debe recuperar las capas, las fuentes y las fotos. La limpieza debe contar también las referencias de la papelera. |
| Alta | Las copias restauradas llevan una fecha nueva y a menudo comparten portada y título. | Guardar fecha de origen y relación con el post. Mostrar páginas y una segunda miniatura. Comparar dos variantes sin abrir el editor. Nunca deduplicar solo por portada. |
| Alta | El primer arranque mostró un indicador de carga prolongado durante el análisis de las muestras en el emulador. | Abrir una muestra precalculada. Medir hasta la primera interacción en un teléfono sin proyectos. |
| Media | Respaldar, Restaurar y Duplicar aparecen junto al listado pero afectan al proyecto actual o crean uno nuevo. | Mover el respaldo y la duplicación a cada tarjeta. Mantener Importar respaldo en la biblioteca. Probar restauración múltiple con progreso, errores individuales y cancelación. |
| Media | Cambiar una foto, editar su encuadre y mover el carrusel dependen de gestos y modos distintos. | Enseñar el gesto al primer uso. Mantener un indicador de Recortar. Probar mover una capa entre dos páginas y luego ajustar su encuadre sin desplazar el lienzo. |
| Media | En pantallas estrechas varias herramientas del editor requieren desplazamiento lateral. | Medir con ancho de 360 dp, letra al 150 % y TalkBack. Verificar acceso a vista previa, exportación y confirmaciones sin solapamientos. |

## Prueba propuesta para la próxima iteración

Con una biblioteca de prueba de 25 trabajos, pedir a cinco personas que protejan dos favoritos, borren tres pruebas, encuentren una copia concreta y exporten el carrusel. Registrar qué tareas completan sin ayuda, selecciones equivocadas, tiempo y retrocesos. Objetivo de seguridad: cero borrados involuntarios. No usar bibliotecas personales en este ensayo.
