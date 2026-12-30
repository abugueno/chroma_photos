"""Recorre la app por el texto de la pantalla. Uso en harness/pruebas-en-android.md."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

LIMIT = 12


def adb(*args):
    return subprocess.run(["adb", *args], capture_output=True, timeout=30).stdout


def screen():
    adb("shell", "rm", "-f", "/data/local/tmp/ui.xml")
    adb("shell", "uiautomator", "dump", "/data/local/tmp/ui.xml")
    try:
        root = ET.fromstring(adb("exec-out", "cat", "/data/local/tmp/ui.xml"))
    except ET.ParseError:
        return []
    found = []
    for node in root.iter("node"):
        text = node.get("text") or node.get("content-desc")
        if text:
            left, top, right, bottom = map(int, re.findall(r"-?\d+", node.get("bounds")))
            found.append((text, (left + right) // 2, (top + bottom) // 2))
    return found


def wait(start):
    end = time.time() + LIMIT
    while True:
        now = screen()
        for item in now:
            if item[0].startswith(start):
                return item
        if time.time() > end:
            sys.exit(f"No aparece {start!r}. En pantalla: {[text for text, _, _ in now]}")


def main(args):
    if not os.environ.get("ANDROID_SERIAL"):
        sys.exit("Define ANDROID_SERIAL con el dispositivo que quieres usar (adb devices).")
    if args == ["list"]:
        print("\n".join(sorted({text for text, _, _ in screen()})))
    elif args[:1] == ["tap"] and len(args) in (2, 3):
        _, x, y = wait(args[1])
        adb("shell", "input", "tap", str(x), str(y))
        if len(args) == 3:
            wait(args[2])
    elif args[:1] == ["shot"] and len(args) == 2:
        with open(args[1], "wb") as out:
            out.write(adb("exec-out", "screencap", "-p"))
    else:
        sys.exit("Uso: ui.py list | tap TEXTO [TEXTO ESPERADO] | shot ARCHIVO.png")


main(sys.argv[1:])
