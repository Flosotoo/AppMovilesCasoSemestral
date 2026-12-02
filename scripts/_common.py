"""Utilidades compartidas para los scripts de orquestación y pruebas de TeqRuta."""

import glob
import json
import os
from pathlib import Path
import platform
import re
import shutil
import socket
import subprocess
import sys
import urllib.error
import urllib.request

ROOT = Path(__file__).resolve().parent.parent
BACKEND = ROOT / "backend"
LOGS_DIR = BACKEND / "logs"
PID_FILE = LOGS_DIR / "services_pids.json"
PACKAGE_NAME = "com.example.teqmed"
DEFAULT_APK = ROOT / "teqruta" / "apk" / "TeqRuta-release.apk"

SERVICES = (
    ("ms-usuarios", 8081, "/api/roles"),
    ("ms-flota-destinos", 8082, "/api/destinos"),
    ("ms-traslados", 8083, "/api/traslados"),
)

URL_USUARIOS = "http://127.0.0.1:8081"
URL_MAESTROS = "http://127.0.0.1:8082"
URL_TRASLADOS = "http://127.0.0.1:8083"
URL_ER_API = "https://open.er-api.com/v6/latest/USD"


def configure_utf8():
    """Reconfigura stdout/stderr en UTF-8 para evitar errores de codificación en consolas."""
    try:
        if hasattr(sys.stdout, "reconfigure"):
            sys.stdout.reconfigure(encoding="utf-8", errors="replace")
        if hasattr(sys.stderr, "reconfigure"):
            sys.stderr.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass


def find_adb():
    """Localiza el ejecutable adb en PATH, ANDROID_HOME, ANDROID_SDK_ROOT o ~/Android/Sdk."""
    which_adb = shutil.which("adb")
    if which_adb:
        return which_adb
    exe = "adb.exe" if os.name == "nt" else "adb"
    for var in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        base = os.environ.get(var)
        if base:
            cand = Path(base) / "platform-tools" / exe
            if cand.is_file():
                return str(cand)
    home_cand = Path.home() / "Android" / "Sdk" / "platform-tools" / exe
    if home_cand.is_file():
        return str(home_cand)
    return None


def list_adb_devices(adb):
    """Retorna la lista de seriales de dispositivos/emuladores en estado 'device'."""
    res = subprocess.run([adb, "devices"], capture_output=True, text=True, check=True)
    devices = []
    for line in res.stdout.splitlines()[1:]:
        parts = line.strip().split()
        if len(parts) >= 2 and parts[1] == "device":
            devices.append(parts[0])
    return devices


def _java_major_version(executable):
    try:
        res = subprocess.run([str(executable), "-version"], capture_output=True, text=True)
        if res.returncode != 0:
            return 0
        out = (res.stderr or "") + "\n" + (res.stdout or "")
        match = re.search(r'version "(?:1\.)?(\d+)', out)
        return int(match.group(1)) if match else 0
    except OSError:
        return 0


def java_environment():
    """Configura un entorno priorizando Java 17 (requerido por Spring Boot 3.4.5 en TeqRuta)."""
    env = os.environ.copy()
    exe_name = "java.exe" if os.name == "nt" else "java"

    candidates = []
    for var in ("TEQRUTA_JAVA_HOME", "JAVA_HOME"):
        val = os.environ.get(var)
        if val:
            candidates.append(Path(val))

    if os.name == "nt":
        for pat in (r"C:\Program Files\Java\*", r"C:\Program Files\Eclipse Adoptium\*"):
            candidates.extend(Path(p) for p in sorted(glob.glob(pat)))
    elif platform.system() == "Darwin":
        candidates.extend(Path(p) for p in sorted(glob.glob("/Library/Java/JavaVirtualMachines/*/Contents/Home")))
    else:
        candidates.extend(Path(p) for p in sorted(glob.glob("/usr/lib/jvm/*")))

    valid = []
    for cand in candidates:
        exe = cand / "bin" / exe_name
        if exe.is_file():
            major = _java_major_version(exe)
            if major >= 17:
                # Prioridad 0 para Java 17 exacto (evita incompatibilidades con JDK 25 en Maven/Spring)
                valid.append((0 if major == 17 else 1, major, cand, exe))

    if valid:
        valid.sort(key=lambda x: (x[0], x[1]))
        _, _, chosen_home, chosen_exe = valid[0]
        env["JAVA_HOME"] = str(chosen_home)
        env["PATH"] = str(chosen_exe.parent) + os.pathsep + env.get("PATH", "")
        return env

    which_java = shutil.which("java")
    if which_java and _java_major_version(which_java) >= 17:
        return env

    raise RuntimeError(
        "Se requiere Java 17+. Instala OpenJDK 17 o define JAVA_HOME / TEQRUTA_JAVA_HOME."
    )


def port_open(port):
    """Comprueba si un puerto TCP local está escuchando en 127.0.0.1."""
    with socket.socket(socket.AF_INET, socket.SOCK_STREAM) as sock:
        sock.settimeout(0.5)
        return sock.connect_ex(("127.0.0.1", port)) == 0


def http_json(method, url, payload=None, timeout=6.0):
    """Ejecuta una petición HTTP JSON y retorna (status_code, body_parseado)."""
    data = json.dumps(payload).encode("utf-8") if payload is not None else None
    headers = {"Content-Type": "application/json"} if payload is not None else {}
    req = urllib.request.Request(url, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            raw = resp.read().decode("utf-8")
            try:
                return resp.status, json.loads(raw) if raw else None
            except ValueError:
                return resp.status, raw
    except urllib.error.HTTPError as err:
        raw = err.read().decode("utf-8")
        try:
            return err.code, json.loads(raw) if raw else None
        except ValueError:
            return err.code, raw
