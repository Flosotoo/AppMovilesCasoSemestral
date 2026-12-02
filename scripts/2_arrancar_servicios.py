#!/usr/bin/env python3
"""Arranque, monitoreo y detención de los 3 microservicios Spring Boot de TeqRuta.

Servicios gestionados:
  - ms-usuarios       (:8081) -> /api/roles
  - ms-flota-destinos (:8082) -> /api/destinos
  - ms-traslados      (:8083) -> /api/traslados
"""

import argparse
import json
import os
from pathlib import Path
import platform
import re
import shutil
import signal
import subprocess
import sys
import time
import urllib.error
import urllib.request

from _common import (
    BACKEND,
    LOGS_DIR,
    PID_FILE,
    ROOT,
    SERVICES,
    configure_utf8,
    java_environment,
    port_open,
)

configure_utf8()


def service_ready(port, health_path, timeout=2.0):
    url = f"http://127.0.0.1:{port}{health_path}"
    try:
        with urllib.request.urlopen(url, timeout=timeout) as resp:
            return resp.status == 200
    except (urllib.error.URLError, OSError):
        return False


def kill_process(pid):
    try:
        if platform.system() == "Windows":
            res = subprocess.run(
                ["taskkill", "/F", "/T", "/PID", str(pid)],
                stdout=subprocess.DEVNULL,
                stderr=subprocess.DEVNULL,
            )
            return res.returncode == 0
        os.killpg(os.getpgid(pid), signal.SIGTERM)
        for _ in range(30):
            if not Path(f"/proc/{pid}").exists():
                return True
            time.sleep(0.1)
        os.killpg(os.getpgid(pid), signal.SIGKILL)
        return True
    except (ProcessLookupError, PermissionError, OSError):
        try:
            os.kill(pid, signal.SIGTERM)
            return True
        except OSError:
            return False


def _kill_port_owner(port):
    """Detiene procesos que escuchen en el puerto dado cuando no estaban en services_pids.json."""
    if platform.system() == "Windows":
        res = subprocess.run(["netstat", "-ano"], capture_output=True, text=True)
        pids = set()
        for line in res.stdout.splitlines():
            if f":{port} " in line and "LISTENING" in line:
                parts = line.split()
                if parts and parts[-1].isdigit():
                    pids.add(int(parts[-1]))
        return any(kill_process(pid) for pid in pids)

    if shutil.which("fuser"):
        res = subprocess.run(["fuser", "-k", f"{port}/tcp"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
        if res.returncode == 0:
            return True

    if shutil.which("ss"):
        res = subprocess.run(["ss", "-tlnp", f"sport = :{port}"], capture_output=True, text=True)
        pids = {int(m) for m in re.findall(r"pid=(\d+)", res.stdout)}
        killed = False
        for pid in pids:
            try:
                os.kill(pid, signal.SIGTERM)
                killed = True
            except OSError:
                pass
        return killed
    return False


def stop_services(force_ports=False):
    stopped = 0
    if PID_FILE.exists():
        try:
            pids = json.loads(PID_FILE.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            pids = {}
        for name, pid in pids.items():
            if kill_process(pid):
                print(f"[OK] Detenido {name} (PID {pid})")
                stopped += 1
        try:
            PID_FILE.unlink()
        except OSError:
            pass

    # También limpiar posible archivo legado en raíz si existiera
    legacy_pid = ROOT / "services_pids.json"
    if legacy_pid.exists():
        try:
            legacy_pid.unlink()
        except OSError:
            pass

    time.sleep(0.5)
    still_open = [(name, port) for name, port, _ in SERVICES if port_open(port)]
    if still_open:
        if force_ports:
            for name, port in still_open:
                if _kill_port_owner(port):
                    print(f"[OK] Puerto liberado por proceso externo: {name} (:{port})")
                    stopped += 1
            time.sleep(1.0)
            still_open = [(name, port) for name, port, _ in SERVICES if port_open(port)]
            if still_open:
                print(f"[WARN] Puertos aún ocupados tras --force-ports: {', '.join(f'{n}:{p}' for n, p in still_open)}")
                return 1
        else:
            print(
                "[WARN] Puertos ocupados por procesos externos (no registrados en services_pids.json): "
                + ", ".join(f"{n}:{p}" for n, p in still_open)
            )
            print("       Usa --force-ports para detenerlos limpiamente.")

    if stopped == 0 and not still_open:
        print("[INFO] Todos los microservicios ya estaban detenidos.")
    return 0


def status_services():
    all_up = True
    for name, port, path in SERVICES:
        up = service_ready(port, path)
        state = "UP (200 OK)" if up else ("PORT OPEN" if port_open(port) else "DOWN")
        print(f"  - {name:20s} :{port} -> {state}")
        if not up:
            all_up = False
    return 0 if all_up else 1


def maven_cmd(service_dir):
    if os.name == "nt":
        mvnw = service_dir / "mvnw.cmd"
        return [str(mvnw)] if mvnw.is_file() else ["mvn.cmd"]
    mvnw = service_dir / "mvnw"
    return [str(mvnw)] if mvnw.is_file() and os.access(mvnw, os.X_OK) else ["mvn"]


def start_services(detached=False, force_build=False, timeout_sec=60):
    env = java_environment()
    LOGS_DIR.mkdir(parents=True, exist_ok=True)

    already_up = []
    started_pids = {}
    if PID_FILE.exists():
        try:
            started_pids = json.loads(PID_FILE.read_text(encoding="utf-8"))
        except (OSError, ValueError):
            started_pids = {}

    for name, port, path in SERVICES:
        if service_ready(port, path):
            print(f"[INFO] {name} (:{port}) ya está activo y respondiendo 200 OK.")
            already_up.append(name)
            continue

        svc_dir = BACKEND / name
        if not svc_dir.is_dir():
            print(f"[ERROR] No existe el directorio {svc_dir}")
            return 1

        cmd = maven_cmd(svc_dir)
        if force_build:
            print(f"[BUILD] Compilando {name}...")
            build_res = subprocess.run([*cmd, "-DskipTests", "package"], cwd=str(svc_dir), env=env)
            if build_res.returncode != 0:
                print(f"[ERROR] Falló la compilación de {name}.")
                return 1

        log_path = LOGS_DIR / f"{name}.log"
        run_cmd = [*cmd, "spring-boot:run"]
        popen_kwargs = {
            "cwd": str(svc_dir),
            "env": env,
            "stderr": subprocess.STDOUT,
        }
        if os.name != "nt":
            popen_kwargs["start_new_session"] = True
        else:
            popen_kwargs["creationflags"] = subprocess.CREATE_NEW_PROCESS_GROUP

        with open(log_path, "wb") as log_file:
            popen_kwargs["stdout"] = log_file
            proc = subprocess.Popen(run_cmd, **popen_kwargs)

        started_pids[name] = proc.pid
        print(f"[START] {name} (:{port}) lanzado (PID {proc.pid}) -> {log_path.relative_to(ROOT)}")

    if started_pids:
        PID_FILE.write_text(json.dumps(started_pids, indent=2), encoding="utf-8")

    deadline = time.time() + timeout_sec
    pending = {name for name, _, _ in SERVICES if name not in already_up}
    while pending and time.time() < deadline:
        for name, port, path in SERVICES:
            if name in pending and service_ready(port, path):
                print(f"[READY] {name} (:{port}{path}) -> 200 OK")
                pending.remove(name)
        if pending:
            time.sleep(1.0)

    if pending:
        print(f"[ERROR] Timeout esperando servicios: {', '.join(sorted(pending))}")
        print(f"Revisa los logs en {LOGS_DIR.relative_to(ROOT)}/")
        return 1

    print("\n[OK] Los 3 microservicios de TeqRuta están operativos.")
    if detached:
        return 0

    print("Presiona Ctrl+C para detener los microservicios...")
    try:
        while True:
            time.sleep(1)
    except KeyboardInterrupt:
        print("\n[INFO] Deteniendo microservicios...")
        stop_services()
    return 0


def main():
    parser = argparse.ArgumentParser(description="Gestiona los 3 microservicios Spring Boot de TeqRuta")
    parser.add_argument("--detached", action="store_true", help="Dejar los servicios corriendo en segundo plano")
    parser.add_argument("--stop", action="store_true", help="Detener los servicios registrados")
    parser.add_argument("--force-ports", action="store_true", help="Con --stop, detiene también procesos ajenos en 8081/8082/8083")
    parser.add_argument("--status", action="store_true", help="Consultar estado HTTP de los 3 servicios")
    parser.add_argument("--build", action="store_true", help="Ejecutar mvn package -DskipTests antes de iniciar")
    args = parser.parse_args()

    if args.stop:
        return stop_services(force_ports=args.force_ports)
    if args.status:
        return status_services()
    return start_services(detached=args.detached, force_build=args.build)


if __name__ == "__main__":
    sys.exit(main())
