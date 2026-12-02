#!/usr/bin/env python3
"""Reinicio limpio de bases de datos H2 locales de TeqRuta (y opcionalmente Room en emulador).

Elimina los archivos H2 persistentes (*.mv.db / *.trace.db / *.lock.db / *sync-conflict*)
de los 3 microservicios para que al volver a arrancar carguen las semillas iniciales limpias.
"""

import argparse
import subprocess
import sys

from _common import (
    BACKEND,
    PACKAGE_NAME,
    ROOT,
    SERVICES,
    configure_utf8,
    find_adb,
    list_adb_devices,
    port_open,
)

configure_utf8()


def main():
    parser = argparse.ArgumentParser(description="Reinicia las bases H2 locales de TeqRuta")
    parser.add_argument(
        "--clear-app",
        action="store_true",
        help="Limpia también Room y preferencias locales de la app en el emulador (pm clear)",
    )
    args = parser.parse_args()

    print("=" * 70)
    print("  TEQRUTA · REINICIO DE BASES DE DATOS H2 LOCALES")
    print("=" * 70)

    active_ports = [f"{name} (:{port})" for name, port, _ in SERVICES if port_open(port)]
    if active_ports:
        print(f"[ERROR] Hay microservicios activos: {', '.join(active_ports)}.")
        print("Detenlos primero con: python3 scripts/2_arrancar_servicios.py --stop --force-ports")
        return 1

    removed = 0
    for svc, _, _ in SERVICES:
        data_dir = BACKEND / svc / "data"
        if not data_dir.exists():
            print(f"[INFO] {svc}: sin directorio data/ (nada que limpiar)")
            continue
        for pattern in ("*.mv.db", "*.trace.db", "*.lock.db", "*sync-conflict*"):
            for db_file in data_dir.glob(pattern):
                try:
                    db_file.unlink()
                    print(f"[OK] Eliminado: {db_file.relative_to(ROOT)}")
                    removed += 1
                except OSError as exc:
                    print(f"[ERROR] No se pudo eliminar {db_file.relative_to(ROOT)}: {exc}")
                    return 1

    print(f"\n[OK] Limpieza H2 finalizada ({removed} archivos eliminados).")

    if args.clear_app:
        adb = find_adb()
        if not adb:
            print("[WARN] No se encontró adb en el sistema; se omite --clear-app.")
            return 0
        devices = list_adb_devices(adb)
        if not devices:
            print("[WARN] No hay dispositivos/emuladores conectados; se omite --clear-app.")
            return 0
        res = subprocess.run([adb, "-s", devices[0], "shell", "pm", "clear", PACKAGE_NAME], capture_output=True, text=True)
        if res.returncode == 0 and "Success" in res.stdout:
            print(f"[OK] Datos locales Room limpiados en emulador ({PACKAGE_NAME}).")
        else:
            print(f"[WARN] No se pudo limpiar la app en emulador: {(res.stdout + res.stderr).strip()}")

    return 0


if __name__ == "__main__":
    sys.exit(main())
