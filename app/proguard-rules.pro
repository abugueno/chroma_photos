# Quita el código sin usar, pero conserva los nombres: los errores se pueden leer
# y el estado guardado de la pantalla sigue siendo válido entre versiones.
-dontobfuscate

# ML Kit crea estas clases por reflexión. Su regla no conserva el constructor y, sin él,
# la app publicada deja de detectar caras sin mostrar ningún error.
-keep class * implements com.google.firebase.components.ComponentRegistrar { <init>(); }
