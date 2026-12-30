# Motor, dibujo y proyectos guardados

- Las posiciones se miden en anchos de página: x=1 es el borde izquierdo de la segunda página. Una capa puede ocupar varias.
- El mismo código dibuja el editor, la vista previa y la exportación. Lo que ayuda a editar (selección, cuadrícula, marcas) se dibuja aparte y nunca llega al archivo.
- `Node.visible(page)` decide qué se dibuja y qué se exporta. Un error ahí hace desaparecer contenido.
- Sombras y marcos se dibujan un poco fuera de la capa. Prueba con capas giradas, junto al borde de una página y divididas.
- Reordenar o duplicar páginas no pierde capas. Eliminar una página quita solo lo que está únicamente en ella: lo que ocupa otras páginas o quedó fuera del lienzo se conserva.

## Si cambias el dibujo o la geometría

Compara con el punto de `main` del que salió tu rama:

```sh
bash tools/compare-render.sh
```

Dibuja 500 capas al azar con las dos versiones, incluidos tus cambios sin confirmar, y dice qué imágenes cambian. Que cambie alguna no es un error, pero explica cada diferencia en el PR.

No cubre los espacios vacíos de las plantillas, reordenar páginas, cambiar de formato ni los diseños automáticos. Eso necesita sus propias pruebas.

## Proyectos guardados

- Los proyectos y respaldos de versiones anteriores tienen que abrirse. Un campo nuevo necesita un valor para cuando falta.
- Un valor de un `enum` que se guarda no se renombra ni se reordena sin migración.
- Un proyecto guardado no depende del idioma.
- Las fuentes se guardan por su posición en `Lettering`: añade las nuevas al final. Cada archivo de `assets/fonts` necesita su aviso en `app/licencias.txt`.
- Ya no se importan fuentes, pero los proyectos y respaldos que usan una tienen que abrirse igual.
