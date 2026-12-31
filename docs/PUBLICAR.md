# Publicar CHROMA

La app publicada es `dev.chroma.photos`. Las compilaciones de desarrollo usan `dev.chroma.photos.debug`, y las pruebas hasta 0.11, `dev.chroma.smoke`. Son tres apps distintas para Android: conviven y no comparten proyectos.

## Preparación, una sola vez

Estos pasos corresponden al **propietario del repositorio**. En un repositorio personal, los colaboradores no pueden crear entornos ni guardar sus secretos.

### 1. Crear la clave

En un ordenador de confianza y fuera del repositorio. `keytool` pide la contraseña: usa una larga, generada por un gestor de contraseñas.

```sh
keytool -genkeypair -storetype PKCS12 -keystore ~/chroma-release.p12 -alias chroma \
  -keyalg RSA -keysize 4096 -validity 10000 -dname "CN=CHROMA Photos"
```

Guarda el archivo y la contraseña en el gestor, y otra copia en un lugar distinto. **Si se pierde la clave, no se podrán actualizar las instalaciones existentes.** Nunca la subas al repositorio.

### 2. Crear el entorno `release` y proteger las etiquetas

Requiere `gh` con la sesión del propietario. Cambia `REVISOR` por la cuenta que aprobará cada publicación.

```sh
REPO=abugueno/chroma_photos
REVISOR=abugueno

gh api -X PUT "repos/$REPO/environments/release" --input - <<JSON
{"reviewers": [{"type": "User", "id": $(gh api "users/$REVISOR" --jq .id)}],
 "deployment_branch_policy": {"protected_branches": false, "custom_branch_policies": true}}
JSON
gh api -X POST "repos/$REPO/environments/release/deployment-branch-policies" -f name='v*' -f type=tag

# Solo los administradores pueden crear, mover o borrar etiquetas de versión.
gh api -X POST "repos/$REPO/rulesets" --input - <<'JSON'
{"name": "Etiquetas de versión", "target": "tag", "enforcement": "active",
 "bypass_actors": [{"actor_id": 5, "actor_type": "RepositoryRole", "bypass_mode": "always"}],
 "conditions": {"ref_name": {"include": ["refs/tags/v*"], "exclude": []}},
 "rules": [{"type": "creation"}, {"type": "update"}, {"type": "deletion"}]}
JSON
```

Equivale a **Settings → Environments** y **Settings → Rules**. Si un colaborador debe crear etiquetas, omite la última regla o añádelo a las excepciones.

### 3. Guardar los secretos en el entorno

```sh
base64 < ~/chroma-release.p12 | gh secret set CHROMA_KEYSTORE_BASE64 --env release --repo abugueno/chroma_photos
gh secret set CHROMA_KEYSTORE_PASSWORD --env release --repo abugueno/chroma_photos
```

El segundo comando pide la contraseña sin mostrarla. Usa `--env release`: como secretos del repositorio quedarían fuera de la aprobación.

### 4. Comprobar

```sh
gh api repos/abugueno/chroma_photos/environments/release --jq '[.protection_rules[].type], .deployment_branch_policy'
gh api repos/abugueno/chroma_photos/environments/release/deployment-branch-policies --jq '.branch_policies[] | [.name, .type]'
gh secret list --env release --repo abugueno/chroma_photos
```

Deben aparecer `required_reviewers`, la política `v*` de tipo `tag` y los dos secretos. Haz todo esto **antes de subir la primera etiqueta**: si el entorno no existe, GitHub lo crea sin protección.

### Si lo hace un agente de código

- Puede ejecutar los pasos 2 y 4 con la sesión del propietario.
- Los pasos 1 y 3 debe hacerlos **una persona en su propia terminal**. La clave y la contraseña no deben pasar por el chat, los registros, los argumentos de un comando ni el repositorio.
- No debe crear etiquetas `v*` ni aprobar publicaciones sin que el propietario lo pida.
- Debe escribir las novedades de cada versión, como explica «Publicar una versión».

## Publicar una versión

1. Aumenta `versionCode` y `versionName` en `app/build.gradle.kts`.
2. Escribe las novedades en `changelogs/<versionCode>.txt`, dentro de `fastlane/metadata/android/es-ES` y de `en-US`, con un máximo de 500 caracteres. Las pruebas fallan si falta un idioma o el texto es más largo. GitHub muestra las de `es-ES`. Si cambia lo que se ve, actualiza también las capturas en los dos idiomas.
   - Parte de todo lo integrado desde la última versión publicada (`gh release list`): `git fetch origin --tags` y `git log --first-parent <etiqueta>..origin/main`. Mira los cambios, no solo los títulos de los PR.
   - Cuenta lo que notará quien usa la app, con palabras sencillas y lo más importante primero. Deja fuera el trabajo interno.
   - Di siempre lo que se quita y lo que cambia al actualizar.
   - Justo antes de crear la etiqueta, repite la comparación. Si después se integró algo visible, actualiza primero las novedades y, si hace falta, las capturas.
3. Integra los cambios en `main` y crea la etiqueta:

```sh
git switch main && git pull
git tag v0.12 && git push origin v0.12
```

4. Aprueba la publicación en la pestaña **Actions**.
5. Instala el APK publicado en un teléfono e importa una foto con una cara. **Diseño automático → Dirección artística** debe indicar «Rostros detectados». La reducción de código puede romper el detector sin mostrar errores, y las pruebas automáticas no lo cubren. Exporta también una página con foto y otra con video, y ábrelas.

El flujo comprueba que la etiqueta esté en `main` y coincida con la versión, ejecuta las pruebas, compila, firma y publica el APK con su suma SHA-256. El AAB para Google Play queda como archivo `google-play` de la ejecución, disponible según la retención configurada en GitHub.

La compilación y la firma son trabajos separados. La clave solo existe en el segundo, donde no se ejecuta Gradle ni ninguna dependencia.

Para firmar sin GitHub:

```sh
source ./android-env.sh
bash tests/check.sh :app:assembleRelease :app:bundleRelease
read -rs CHROMA_KEYSTORE_PASSWORD && export CHROMA_KEYSTORE_PASSWORD
CHROMA_KEYSTORE=~/chroma-release.p12 bash tools/sign.sh app/build/outputs/apk/release/app-release-unsigned.apk \
  app/build/outputs/bundle/release/app-release.aab build/release
```

## Verificación de desarrolladores de Android

Google exige desde el 30 de septiembre de 2026 que las apps de las tiendas participantes en Brasil, Indonesia, Singapur y Tailandia pertenezcan a un desarrollador verificado. Ha anunciado que lo ampliará a todo el mundo en 2027, también para los APK descargados fuera de una tienda.

Antes de esa ampliación hay que verificar la identidad y registrar `dev.chroma.photos` con la huella SHA-256 del certificado, que aparece en cada publicación. Se hace en Play Console o, si no se usa Google Play, en Android Developer Console. Consulta las [fechas y opciones vigentes](https://developer.android.com/developer-verification).

## Google Play

Preparado en este repositorio:

| Requisito | Ubicación |
|---|---|
| Título, descripciones y novedades | `fastlane/metadata/android`, en `es-ES` y `en-US` |
| Icono de 512 px, gráfico de 1024 × 500 y capturas | Carpeta `images` de cada idioma |
| Política de privacidad | [docs/PRIVACIDAD.md](PRIVACIDAD.md) y menú **CHROMA ▾ → Privacidad y licencias** |
| AAB firmado, API 37 y bibliotecas de 64 bits con páginas de 16 KB | Archivo `google-play` de cada publicación |

`python3 tools/icon.py` vuelve a generar los iconos y el gráfico.

Pendiente en Play Console:

1. **Crear la cuenta** y verificar la identidad. Las cuentas personales creadas después del 13 de noviembre de 2023 necesitan una [prueba cerrada con al menos 12 personas durante 14 días seguidos](https://support.google.com/googleplay/android-developer/answer/14151465) antes de publicar para todos.
2. **Decidir la firma antes de la prueba abierta o de producción.** Por defecto Google crea su propia clave, y entonces la versión de Play y la de GitHub no pueden actualizarse entre sí. Para que compartan firma hay que [entregar a Google una copia de la clave de CHROMA](https://support.google.com/googleplay/android-developer/answer/9842756) y usar otra distinta para subir los archivos. Comprueba el certificado de una descarga de Play antes de contar con ello.
3. **Política de privacidad:** `https://github.com/abugueno/chroma_photos/blob/main/docs/PRIVACIDAD.md`
4. **Seguridad de los datos:** la app no transmite datos fuera del dispositivo, porque no tiene permiso de Internet. Google no considera recopilación el [tratamiento que ocurre solo en el dispositivo](https://support.google.com/googleplay/android-developer/answer/10787469). Revisa esta respuesta si alguna vez se añade ese permiso, ya que ML Kit [envía datos de diagnóstico](https://developers.google.com/ml-kit/android-data-disclosure) cuando tiene conexión.
5. **Clasificación de contenido, público objetivo, anuncios (no) y acceso a la app (sin cuenta).**
6. **Categoría y correo de contacto.** El correo será público.
