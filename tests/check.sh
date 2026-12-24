#!/bin/bash
# Pruebas del motor, el almacenamiento, el dibujo y el estado. No necesita emulador.
set -eu
cd "$(dirname "$0")/.."
source ./android-env.sh
./gradlew :app:testDebugUnitTest "$@"
