# Motor, dibujo y proyectos guardados

- Las posiciones se miden en anchos de página: x=1 es el borde izquierdo de la segunda página. Una capa puede ocupar varias.
- El mismo código dibuja el editor, la vista previa y la exportación. Lo que ayuda a editar (selección, cuadrícula, marcas) se dibuja aparte y nunca llega al archivo.
- `Node.visible(page)` decide qué se dibuja y qué se exporta. Un error ahí hace desaparecer contenido.
- Sombras y marcos se dibujan un poco fuera de la capa. Prueba con capas giradas, junto al borde de una página y divididas.
- Cambiar, duplicar o borrar páginas no puede borrar una capa que la persona no ha borrado.

## Si cambias el dibujo o la geometría

Compara con `main`:

```sh
bash tools/compare-render.sh
```

Dibuja 500 capas al azar con las dos versiones y dice qué imágenes cambian. Que cambie alguna no es un error, pero explica cada diferencia en el PR.

## Proyectos guardados

- Los proyectos y respaldos de versiones anteriores tienen que abrirse. Un campo nuevo necesita un valor para cuando falta.
- Un valor de un `enum` que se guarda no se renombra ni se reordena sin migración.
- Un proyecto guardado no depende del idioma.
