#!/bin/bash
# Pruebas del motor, el almacenamiento, el dibujo, el estado y los textos, más lint. No necesita emulador.
set -eu
cd "$(dirname "$0")/.."
source ./android-env.sh
./gradlew :app:testDebugUnitTest :app:lintDebug "$@"
