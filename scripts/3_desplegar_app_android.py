#!/usr/bin/env python3
"""Despliegue automatizado del APK release de TeqRuta en emulador o dispositivo Android vía ADB.

- Localiza adb automáticamente y verifica un dispositivo en estado 'device'.
- Habilita Wi-Fi y datos móviles del emulador (evita bloqueos por pruebas offline previas).
- Instala TeqRuta/teqruta/apk/TeqRuta-release.apk (con fallback uninstall+install ante conflicto de firma).
- Lanza com.example.teqmed y valida que no haya FATAL EXCEPTION al iniciar.
"""

import argparse
from pathlib import Path
import subprocess
import sys
import time

from _common import (
    DEFAULT_APK,
    PACKAGE_NAME,
    ROOT,
    configure_utf8,
    find_adb,
    list_adb_devices,
)

configure_utf8()


def main():
    parser = argparse.ArgumentParser(description="Instala y lanza TeqRuta-release.apk en Android")
    parser.add_argument("--apk", type=Path, default=DEFAULT_APK, help="Ruta al APK a instalar")
    parser.add_argument("--serial", help="Serial específico de dispositivo/emulador (ej. emulator-5554)")
    parser.add_argument("--no-launch", action="store_true", help="Instalar sin lanzar la app")
    args = parser.parse_args()

    adb = find_adb()
    if not adb:
        print("[ERROR] No se encontró 'adb'. Agrega Android platform-tools al PATH o define ANDROID_HOME.")
        return 1

    devices = list_adb_devices(adb)
    if not devices:
        print("[ERROR] No hay ningún emulador o dispositivo Android conectado (adb devices vacío).")
        print("Inicia tu AVD desde Android Studio Device Manager y reintenta.")
        return 1

    serial = args.serial or devices[0]
    if serial not in devices:
        print(f"[ERROR] Dispositivo '{serial}' no encontrado. Disponibles: {', '.join(devices)}")
        return 1

    if not args.apk.is_file():
        print(f"[ERROR] No existe el APK en: {args.apk}")
        return 1

    print(f"[INFO] Dispositivo destino: {serial}")
    print(f"[INFO] APK: {args.apk.relative_to(ROOT)} ({args.apk.stat().st_size / (1024 * 1024):.1f} MB)")

    subprocess.run([adb, "-s", serial, "shell", "svc", "wifi", "enable"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    subprocess.run([adb, "-s", serial, "shell", "svc", "data", "enable"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)

    inst = subprocess.run([adb, "-s", serial, "install", "-r", str(args.apk)], capture_output=True, text=True)
    if inst.returncode != 0:
        print("[WARN] Falló adb install -r (posible conflicto de firma). Desinstalando versión previa...")
        subprocess.run([adb, "-s", serial, "uninstall", PACKAGE_NAME], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        inst = subprocess.run([adb, "-s", serial, "install", str(args.apk)], capture_output=True, text=True)
        if inst.returncode != 0:
            print(f"[ERROR] Falló la instalación del APK:\n{inst.stdout}\n{inst.stderr}")
            return 1

    print("[OK] APK instalado correctamente.")

    if args.no_launch:
        return 0

    subprocess.run([adb, "-s", serial, "logcat", "-c"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    subprocess.run([adb, "-s", serial, "shell", "am", "force-stop", PACKAGE_NAME], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    subprocess.run(
        [adb, "-s", serial, "shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1"],
        stdout=subprocess.DEVNULL,
        stderr=subprocess.DEVNULL,
        check=True,
    )
    time.sleep(3.5)

    logs = subprocess.run([adb, "-s", serial, "logcat", "-d"], capture_output=True, text=True).stdout
    fatals = [l for l in logs.splitlines() if "FATAL EXCEPTION" in l]
    http_ok = [l for l in logs.splitlines() if "okhttp.OkHttpClient" in l and "<-- 200" in l]

    if fatals:
        print("[ERROR] Se detectó FATAL EXCEPTION al iniciar la app:")
        for line in fatals[:10]:
            print("  ", line)
        return 1

    print(f"[OK] App {PACKAGE_NAME} lanzada sin crashes (respuestas HTTP 200 observadas: {len(http_ok)}).")
    return 0


if __name__ == "__main__":
    sys.exit(main())
