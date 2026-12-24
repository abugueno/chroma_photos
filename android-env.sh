# Cargar desde la raíz con: source ./android-env.sh
# Respeta JAVA_HOME y ANDROID_HOME si ya están definidos.
if [ "$(uname)" = Darwin ]; then
    : "${JAVA_HOME:=/Applications/Android Studio.app/Contents/jbr/Contents/Home}"
    : "${ANDROID_HOME:=$HOME/Library/Android/sdk}"
else
    : "${ANDROID_HOME:=$HOME/Android/Sdk}"
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export JAVA_HOME
    PATH="$JAVA_HOME/bin:$PATH"
fi
export ANDROID_HOME
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
