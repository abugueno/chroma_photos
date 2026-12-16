#!/bin/bash
set -eu
source ./android-env.sh
lib=("$HOME"/.gradle/wrapper/dists/gradle-9.4.1-bin/*/gradle-9.4.1/lib)
out=$(mktemp -d)
java -cp "$lib/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath "$lib/kotlin-stdlib-2.3.0.jar" -d "$out" app/src/main/java/dev/chroma/smoke/Engine.kt app/src/main/java/dev/chroma/smoke/Editorial.kt app/src/main/java/dev/chroma/smoke/Focus.kt app/src/main/java/dev/chroma/smoke/CarouselCamera.kt app/src/main/java/dev/chroma/smoke/Presets.kt app/src/main/java/dev/chroma/smoke/Reference.kt tests/EngineCheck.kt
java -cp "$out:$lib/*" dev.chroma.smoke.EngineCheckKt
