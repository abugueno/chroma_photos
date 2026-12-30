#!/bin/bash
# Dibuja las mismas capas al azar con esta copia y con otra versión, y compara las imágenes.
# Uso: bash tools/compare-render.sh [versión]   (por defecto, el punto de origin/main del que salió esta rama)
set -euo pipefail
cd "$(dirname "$0")/.."
root=$PWD
base=$(git rev-parse --verify "${1:-$(git merge-base HEAD origin/main)}^{commit}")
echo "Comparo con $(git log -1 --format='%h %s' "$base")"
source ./android-env.sh
work=$(mktemp -d)
trap 'git -C "$root" worktree remove --force "$work/base" 2>/dev/null || true; rm -rf "$work"' EXIT
test=app/src/test/java/dev/chroma/smoke
git worktree add -q --detach "$work/base" "$base"
# Solo hace falta esta prueba. Las demás pueden no compilar con la otra versión.
rm -rf "${work:?}/base/$test"
mkdir -p "$work/base/$test"
cp "$test/RenderDump.kt" "$work/base/$test/"
if [ -f local.properties ]; then cp local.properties "$work/base/"; fi
draw() { (cd "$1" && CHROMA_RENDER_DUMP="$work/$2" ./gradlew -q :app:testDebugUnitTest --tests '*RenderDump' --rerun); }
draw "$root" new
draw "$work/base" old
python3 - "$work/old" "$work/new" <<'PY'
import sys
side = 120
size = side * side * 4
old, new = (open(path, "rb").read() for path in sys.argv[1:])
if not old or len(old) != len(new):
    sys.exit("Las dos versiones no han dibujado lo mismo.")
blank = b"\xff" * size
total = len(old) // size
changed = 0
for i in range(total):
    a, b = old[i * size:(i + 1) * size], new[i * size:(i + 1) * size]
    if a == b:
        continue
    changed += 1
    pixels = sum(a[j:j + 4] != b[j:j + 4] for j in range(0, size, 4))
    note = " · ahora está vacía" if b == blank else " · antes estaba vacía" if a == blank else ""
    print(f"capa {i // 2}, página {i % 2 + 1}: {pixels} píxeles{note}")
print(f"{total - changed} de {total} imágenes iguales, {changed} distintas")
PY
