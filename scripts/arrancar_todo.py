#!/usr/bin/env python3
"""Lanzador Unificado de TeqRuta para Desarrollo y Defensa Académica (EA3).

Orquesta opcionalmente el reinicio de bases H2, el levantamiento de los
3 microservicios Spring Boot (:8081, :8082, :8083), el despliegue del APK
release en el emulador Android y la ejecución opcional de pruebas E2E.
Al presionar Ctrl+C detiene los microservicios limpiamente.
"""

import argparse
import subprocess
import sys
import time

from _common import ROOT, configure_utf8

configure_utf8()
SCRIPTS_DIR = ROOT / "scripts"


def banner():
    print("=" * 74)
    print("  TEQRUTA · GESTIÓN DE TRASLADOS EN TERRENO (TEQMED SpA)")
    print("  Puesta en Marcha Rápida (Backend Spring Boot + App Android Release)")
    print("=" * 74)


def run_step(script_name, *extra_args):
    cmd = [sys.executable, str(SCRIPTS_DIR / script_name), *extra_args]
    return subprocess.run(cmd).returncode


def main():
    parser = argparse.ArgumentParser(description="Iniciador unificado de TeqRuta")
    parser.add_argument("--stop", action="store_true", help="Detener los 3 microservicios backend")
    parser.add_argument("--reset-db", action="store_true", help="Reiniciar bases H2 (y Room si hay emulador) antes de arrancar")
    parser.add_argument("--build", action="store_true", help="Compilar con Maven antes de iniciar")
    parser.add_argument("--skip-app", action="store_true", help="No desplegar ni lanzar el APK en el emulador")
    parser.add_argument("--test", action="store_true", help="Ejecutar pruebas HTTP y E2E al terminar el despliegue")
    args = parser.parse_args()

    if args.stop:
        return run_step("2_arrancar_servicios.py", "--stop", "--force-ports")

    banner()
    try:
        if args.reset_db:
            print("\n>>> [PASO 1] Reiniciando bases de datos H2 locales...")
            run_step("2_arrancar_servicios.py", "--stop", "--force-ports")
            reset_args = [] if args.skip_app else ["--clear-app"]
            if run_step("1_reset_bases_datos.py", *reset_args) != 0:
                return 1

        print("\n>>> [PASO 2] Iniciando 3 microservicios Spring Boot (:8081, :8082, :8083)...")
        backend_args = ["--detached"]
        if args.build:
            backend_args.append("--build")
        if run_step("2_arrancar_servicios.py", *backend_args) != 0:
            return 1

        if not args.skip_app:
            print("\n>>> [PASO 3] Desplegando TeqRuta-release.apk en emulador Android...")
            if run_step("3_desplegar_app_android.py") != 0:
                print("[WARN] No se pudo desplegar la app (¿emulador apagado?). Los microservicios siguen arriba.")

        if args.test:
            print("\n>>> [PASO 4] Ejecutando suite de pruebas HTTP automáticas...")
            if run_step("4_pruebas_http_automaticas.py") != 0:
                return 1
            if not args.skip_app:
                print("\n>>> [PASO 5] Ejecutando suite E2E real en emulador...")
                if run_step("5_pruebas_e2e_emulador.py") != 0:
                    return 1
            return 0

        print("\n[OK] Entorno TeqRuta listo. Presiona Ctrl+C para detener los microservicios.")
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        print("\n\n[INFO] Señal de detención recibida. Deteniendo microservicios...")
        run_step("2_arrancar_servicios.py", "--stop")
        print("[OK] Microservicios detenidos correctamente.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
