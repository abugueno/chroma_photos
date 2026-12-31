# Guía para agentes

CHROMA es una app de Android (Kotlin, Compose) para crear carruseles de fotos. Todo ocurre en el teléfono: sin cuentas, servidores ni permisos de red. Este archivo vale para cualquier agente de código. Lo que hace la app está en el [README](README.md).

## Antes de cambiar algo, lee lo que corresponda

- [harness/interfaz.md](harness/interfaz.md): textos, botones, pantallas o accesibilidad.
- [harness/motor.md](harness/motor.md): dibujo, exportación, geometría o proyectos guardados.
- [harness/pruebas-en-android.md](harness/pruebas-en-android.md): qué probar según el cambio, y cómo hacerlo en el emulador o en un teléfono.
- [docs/PUBLICAR.md](docs/PUBLICAR.md): versiones. Empieza por «Si lo hace un agente de código».

## Compilar y probar

```sh
bash tests/check.sh :app:assembleDebug
```

Ejecuta las pruebas y lint, y compila. No necesita emulador. En cada PR, GitHub compila además la versión publicable: añade `:app:assembleRelease` si cambias dependencias o reglas de ProGuard.

## Lo que decide una persona

- Publicar, crear etiquetas `v*` o aprobar una publicación: solo si lo pide el propietario.
- Integrar un PR que no abriste tú ni un agente que lanzaste: solo si te lo piden. Los tuyos se integran como dice el paso 5 de abajo.
- Cambiar nombres visibles, mover botones o cambiar el estilo: propón antes de hacerlo.
- Añadir una biblioteca, un permiso o cualquier envío de datos fuera del teléfono.
- Cualquier cambio que pueda perder proyectos ya guardados.

## Cómo llega un cambio a main

1. Rama propia desde `main` actualizado. Un tema por PR. Conserva los cambios ajenos.
2. Las pruebas y lint pasan. Un error corregido lleva una prueba que falla sin la corrección.
3. Prueba solo lo que pide [la tabla](harness/pruebas-en-android.md#qué-probar), una vez por PR y no en cada push. La mayoría de los cambios no necesita teléfono.
4. Revisión independiente: otro agente lee el código, sin tu opinión, y dice si está listo. Corrige lo que encuentre y pide que revise la corrección.
   - Puedes lanzar tú mismo a los agentes revisores, sin pedir permiso, en cuanto abras el PR y mientras corre la comprobación de GitHub.
   - Si hay varios PR, o partes que no dependen entre sí, lanza un revisor para cada uno a la vez.
   - Los revisores solo leen: no cambian archivos ni ramas, no comentan en GitHub y no tocan teléfonos ni emuladores.
   - Pide un veredicto claro («listo» o «corregir antes») y solo problemas comprobados, con archivo y línea. Comprueba lo que digan antes de corregir.
   - Su veredicto no basta para integrar: falta el resto del paso 5. Tampoco autoriza a publicar.
5. Integra tu PR, sin volver a preguntar, cuando la revisión y la comprobación de GitHub están bien en su último commit y las pruebas de la tabla están hechas y salieron bien.
   - Usa `gh pr merge NÚMERO --merge --match-head-commit SHA`. `SHA` es el commit completo que se revisó. Si falla porque hay commits nuevos, se revisan primero.
   - Pregunta y espera la respuesta si falta una prueba, si incluye algo de «Lo que decide una persona» que ninguna persona ha aprobado o si te han pedido esperar.
   - Al terminar, di qué se integró y qué quedó sin comprobar.

En el PR separa lo que se comprobó de lo que no. Actualiza el README si cambia algo que describe.

Si cambia algo que notará quien usa la app, añádelo en el mismo PR a las novedades de la próxima versión, en los dos idiomas (`fastlane/metadata/android/*/changelogs/<versionCode>.txt`). Si la versión de `main` ya tiene etiqueta (`git fetch origin --tags`), usa el número siguiente. Eso no sube la versión ni publica nada: lo decide el propietario.

## Escribir

- Documentos, commits, PR y comentarios de scripts en español; comentarios de Kotlin en inglés. Siempre con palabras sencillas.
- El repositorio es público: nada de datos personales, números de serie ni material de otros proyectos.
- Un `@nombre` en GitHub avisa a esa persona. Úsalo solo si quieres avisarla.
- Estos archivos describen cómo se trabaja hoy. Si algo cambia, corrígelos en el mismo PR y borra lo que ya no valga.
