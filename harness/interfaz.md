# Interfaz y textos

## Textos

- El inglés (`res/values`) es el idioma por defecto y el español está en `res/values-es`. Ningún texto visible va escrito en el código.
- Todo texto nuevo entra en los dos idiomas a la vez.
- Guarda datos, no textos: por ejemplo, el número del borrador y no «Borrador 3». Así el texto sigue el idioma.
- Los plurales muestran siempre `%1$d`, también en `one`. El español lleva además `many`.
- Los textos de las plantillas («Diario de viaje») son parte del diseño y hoy solo están en español.

`TextsTest` comprueba las mismas claves y datos en los dos idiomas y los rótulos repetidos en una misma pantalla. También busca textos escritos en el código, aunque no reconoce todos los casos. Si añades un botón a una barra o al menú, añade su clave a la lista de esa prueba.

## Nombres acordados

Antes de proponer un nombre, mira qué usan otras apps y si choca con otro de la misma pantalla.

| Español | Inglés | Qué es | Por qué |
|---|---|---|---|
| + Foto | + Photo | Añade una foto del teléfono | Corto, como + Video y + Página |
| Bandeja | Tray | Tira de fotos del proyecto para arrastrar | Otro verbo se confundía con añadir |
| Intercambiar | Swap | Dos fotos cambian de sitio | No es reemplazar |
| Reemplazar | Replace | Pone otra foto en el espacio de una plantilla | En otras apps significa eso |
| Cuadrícula | Grid | Líneas de 3×3 o 4×4 | Como en Photoshop y en las cámaras |
| Zona segura | Safe area | Bordes que conviene dejar libres en historias | No son guías |
| Transformar | Transform | Tamaño, giro y opacidad | «Ajustes» ya es una sección de Efectos |
| Adornos | Decorations | Papel rasgado, cinta, corazón | «Recortes» sugiere fotos recortadas |
| Stickers | Stickers | Dibujos de la Biblioteca | No son los adornos |
| Diseño automático | Automatic design | Recompone las fotos del proyecto | El botón y su panel se llaman igual |

## Pantallas

- Tienen que funcionar a 360 dp de ancho y con texto al 130 %. Lo importante no puede quedar fuera de la pantalla en una fila que se desplaza.
- La barra inferior lleva como máximo cinco botones por fila.
- El estilo es sobrio: letra normal, superficies lisas y un solo color de acento. Lo colorido son las fotos.
- El naranja es para la acción principal (**Exportar**, **Listo**) y los enlaces. Lo elegido va en blanco en modo oscuro y casi negro en modo claro.
- Todos los colores están en `Skin.kt`, en modo claro y oscuro. Usa `skin.…` y no colores sueltos. `Mark` es solo para lo que se dibuja encima de una foto.
- Alrededor del lienzo hay un gris sin tinte, para no alterar cómo se ven las fotos.
- Una pantalla completa usa `FullScreen` y el botón principal, `MainButton`.
- Comprueba cada cambio visible en los dos modos (`adb shell cmd uimode night yes|no`, con **Aspecto** en **Automático**).
- Los botones que flotan sobre el lienzo desaparecen mientras se arrastra algo, y el lienzo reserva su espacio (`EditorUi.inset`).
- Usa solo un icono para acciones conocidas, como deshacer. Los demás botones llevan texto.
- Lo que sustituye o borra algo se puede deshacer o pide confirmación.

## Lectores de pantalla

- Un botón sin texto lleva descripción (`described`).
- Una opción que puede estar activa pasa `selected` a `Tool`. `on` solo cambia el color.
