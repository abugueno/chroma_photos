# Política de privacidad de CHROMA

Última actualización: 24 de diciembre de 2026

Esta política se aplica a la app para Android CHROMA (`dev.chroma.photos`), publicada por el responsable del repositorio [abugueno/chroma_photos](https://github.com/abugueno/chroma_photos).

## En resumen

CHROMA trabaja en tu dispositivo. No tiene permiso de acceso a Internet y no incluye cuentas, anuncios ni analítica. No recibimos tus fotos, tus proyectos ni ningún otro dato.

## Qué datos usa la app

- **Fotos, SVG y fuentes que eliges.** Se abren con los selectores de Android, sin acceso al resto de la galería o de tus archivos. CHROMA guarda una copia en su almacenamiento privado para que el proyecto siga funcionando.
- **Proyectos y posts.** Las composiciones, textos y ajustes se guardan en el mismo almacenamiento privado.
- **Caras.** La app busca la posición de las caras para no cortarlas al encuadrar. Usa un modelo de Google ML Kit incluido en la app, que se ejecuta en el teléfono. No identifica a las personas y la app no guarda las posiciones detectadas.

## Qué se comparte

Nada de forma automática. Los archivos salen de la app solo cuando tú exportas imágenes o creas un respaldo, y en la ubicación que corresponde a esa acción. Los respaldos en ZIP contienen tus fotos y no están cifrados.

ML Kit incluye componentes que pueden enviar a Google información técnica de diagnóstico, como el modelo del dispositivo o el rendimiento. CHROMA elimina de la app los permisos de Internet y de estado de la red, por lo que la app no puede enviar esa información por sí misma. Google describe esos datos en su [página sobre ML Kit](https://developers.google.com/ml-kit/android-data-disclosure).

El enlace a esta política se abre en tu navegador, que sí usa Internet. Los selectores de Android y las apps que elijas para guardar o ver archivos tienen sus propias políticas.

## Seguridad, conservación y eliminación

- El almacenamiento privado está protegido por Android frente a otras apps. La copia de seguridad en la nube de Android está desactivada para CHROMA. Algunos teléfonos pueden incluir los datos de la app al transferirlos directamente a un teléfono nuevo.
- Los datos se conservan hasta que los eliminas. Al eliminar un proyecto o un post se borran las copias de las fotos que no use otro trabajo.
- Al desinstalar CHROMA o borrar sus datos desde los ajustes de Android, se elimina todo lo que guarda en privado.
- Las imágenes exportadas y los respaldos son archivos tuyos. Debes borrarlos por separado.

## Cambios

Los cambios se publican en esta página con una fecha nueva. El [historial](https://github.com/abugueno/chroma_photos/commits/main/docs/PRIVACIDAD.md) conserva las versiones anteriores.

## Contacto

Puedes enviar tus preguntas en [Issues](https://github.com/abugueno/chroma_photos/issues). Son públicos: no incluyas fotos ni datos personales. En Google Play también encontrarás el correo de contacto del desarrollador.
