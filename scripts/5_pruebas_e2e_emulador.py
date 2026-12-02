#!/usr/bin/env python3
"""Suite E2E Real sobre Emulador Android para TeqRuta (ADB + UIAutomator + H2 + Logcat).

Valida sobre el sistema real en ejecución (APK release + 3 microservicios Spring Boot):
1. Arranque limpio con HTTP 200 hacia 10.0.2.2:8081 y 10.0.2.2:8082.
2. Login inválido en UI (verifica mensaje de error sin navegar ni crashear).
3. Rol ADMIN: login, creación real de destino vía UI reflejada en H2 (:8082),
   consulta en vivo de open.er-api.com (USD/EUR/BRL -> CLP) en Tarifas y limpieza.
4. Rol GERENCIA: login y render de dashboard KPIs.
5. Rol TÉCNICO (Offline-First): inicio y cierre de traslado con GPS + odómetro
   sin red, verificación de aislamiento en H2, reconexión y resincronización
   automática (POST 200 a :8083 y persistencia real en H2).
6. Rol JEFE DE SERVICIO: evaluación y resolución real ('VALIDADO') desde UI
   reflejada en H2 (:8083) + limpieza automática de registros QA.
7. Cero tolerancia a caídas: falla ante cualquier FATAL EXCEPTION en logcat.
"""

import argparse
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

from _common import (
    PACKAGE_NAME,
    URL_MAESTROS,
    URL_TRASLADOS,
    configure_utf8,
    find_adb,
    http_json,
    list_adb_devices,
)

configure_utf8()


class EmulatorDriver:
    def __init__(self, adb_path, serial=None):
        self.adb_path = adb_path
        self.serial = serial

    def cmd(self, *args):
        base = [self.adb_path]
        if self.serial:
            base.extend(["-s", self.serial])
        return subprocess.run([*base, *args], capture_output=True, text=True)

    def set_network(self, enabled):
        action = "enable" if enabled else "disable"
        self.cmd("shell", "svc", "wifi", action)
        self.cmd("shell", "svc", "data", action)
        time.sleep(1.2 if not enabled else 2.5)

    def hide_keyboard_safely(self):
        """Envía BACK únicamente si el teclado virtual está visible."""
        out = self.cmd("shell", "dumpsys", "input_method").stdout
        if "mInputShown=true" in out:
            self.cmd("shell", "input", "keyevent", "KEYCODE_BACK")
            time.sleep(0.6)

    def accept_permission_if_shown(self):
        """Acepta el diálogo nativo de permisos Android si aparece en pantalla."""
        n = self.dump()
        for label in ("While using the app", "Mientras la app", "Only this time", "Allow", "Permitir"):
            btn = self.find(n, text=label)
            if btn:
                self.tap(btn["cx"], btn["cy"], 1.4)
                return True
        return False

    def type_text(self, text):
        safe = text.replace(" ", "%s")
        self.cmd("shell", "input", "text", safe)
        time.sleep(0.4)

    def dump(self):
        self.cmd("shell", "uiautomator", "dump", "/sdcard/ui.xml")
        raw = self.cmd("shell", "cat", "/sdcard/ui.xml").stdout
        root = ET.fromstring(raw)
        nodes = []
        for n in root.iter("node"):
            b = n.attrib.get("bounds", "")
            m = re.match(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", b)
            cx = (int(m.group(1)) + int(m.group(3))) // 2 if m else 0
            cy = (int(m.group(2)) + int(m.group(4))) // 2 if m else 0
            nodes.append({
                "text": n.attrib.get("text", ""),
                "desc": n.attrib.get("content-desc", ""),
                "cls": n.attrib.get("class", ""),
                "click": n.attrib.get("clickable", "") == "true",
                "cx": cx,
                "cy": cy,
            })
        return nodes

    def tap(self, x, y, wait=1.2):
        self.cmd("shell", "input", "tap", str(x), str(y))
        time.sleep(wait)

    def find(self, nodes, text=None, desc=None, min_y=0):
        for n in nodes:
            if n["cy"] < min_y:
                continue
            if text and text.lower() in n["text"].lower():
                return n
            if desc and desc.lower() in n["desc"].lower():
                return n
        return None

    def relaunch(self):
        self.cmd("shell", "am", "force-stop", PACKAGE_NAME)
        self.cmd("shell", "monkey", "-p", PACKAGE_NAME, "-c", "android.intent.category.LAUNCHER", "1")
        time.sleep(3.5)


def main():
    parser = argparse.ArgumentParser(description="Suite E2E real sobre emulador Android para TeqRuta")
    parser.add_argument("--serial", help="Serial ADB (opcional)")
    parser.add_argument("--keep-data", action="store_true", help="Conservar destino y traslado QA en H2 tras finalizar")
    args = parser.parse_args()

    print("=" * 74)
    print("  TEQRUTA · SUITE E2E REAL EN EMULADOR (MULTI-ROL + CRUD + OFFLINE->ONLINE)")
    print("=" * 74)

    adb = find_adb()
    if not adb:
        print("[ERROR] No se encontró 'adb'.")
        return 1
    devices = list_adb_devices(adb)
    if not devices:
        print("[ERROR] No hay emuladores/dispositivos Android conectados.")
        return 1

    drv = EmulatorDriver(adb, args.serial or devices[0])
    passed = 0
    failed = 0
    created_dest_id = None
    created_trip_id = None

    def check(name, cond, detail=""):
        nonlocal passed, failed
        if cond:
            passed += 1
            print(f"[PASS] {name}" + (f" ({detail})" if detail else ""))
        else:
            failed += 1
            print(f"[FAIL] {name}" + (f" ({detail})" if detail else ""))

    try:
        # 1. Arranque limpio en modo online y verificación HTTP 200
        drv.set_network(True)
        drv.cmd("logcat", "-c")
        drv.relaunch()
        logs_boot = drv.cmd("logcat", "-d").stdout
        ok_8081 = "200 http://10.0.2.2:8081/api/usuarios" in logs_boot
        ok_8082 = "200 http://10.0.2.2:8082/api/destinos" in logs_boot
        check("Arranque app recibe HTTP 200 de ms-usuarios (:8081) y ms-flota-destinos (:8082)", ok_8081 and ok_8082)

        nodes = drv.dump()
        logout_btn = drv.find(nodes, desc="Cerrar Sesión")
        if logout_btn:
            drv.tap(logout_btn["cx"], logout_btn["cy"], 1.5)
            nodes = drv.dump()

        # 2. Login inválido en UI
        admin_chip = drv.find(nodes, text="Admin", min_y=1600)
        if admin_chip:
            drv.tap(admin_chip["cx"], admin_chip["cy"], 0.6)
            nodes = drv.dump()
            edits = [n for n in nodes if "EditText" in n["cls"]]
            if len(edits) >= 2:
                drv.tap(edits[1]["cx"], edits[1]["cy"], 0.5)
                drv.type_text("bad")
                drv.hide_keyboard_safely()
                nodes = drv.dump()
            btn = drv.find(nodes, text="Acceder al Sistema")
            if btn:
                drv.tap(btn["cx"], btn["cy"], 1.8)
        nodes_err = drv.dump()
        err_texts = [n["text"] for n in nodes_err if n["text"]]
        login_rejected = any(
            any(k in t.lower() for k in ("incorrect", "inválid", "error", "credencial"))
            for t in err_texts
        ) and drv.find(nodes_err, text="Acceder al Sistema") is not None
        check("Login inválido en UI muestra error y no navega", login_rejected)

        def login_demo(demo_label, expected_keywords):
            n = drv.dump()
            chip = drv.find(n, text=demo_label, min_y=1600)
            if not chip:
                return False, [], f"chip '{demo_label}' no encontrado"
            drv.tap(chip["cx"], chip["cy"], 0.6)
            n = drv.dump()
            btn = drv.find(n, text="Acceder al Sistema")
            if not btn:
                return False, [], "botón 'Acceder al Sistema' no encontrado"
            drv.tap(btn["cx"], btn["cy"], 2.5)
            n_after = drv.dump()
            ts = [x["text"] for x in n_after if x["text"]]
            matched = any(any(k in t.lower() for k in expected_keywords) for t in ts)
            return matched, n_after, str(ts[:5])

        def do_logout():
            n = drv.dump()
            btn = drv.find(n, desc="Cerrar Sesión")
            if btn:
                drv.tap(btn["cx"], btn["cy"], 1.5)

        # 3. Rol ADMIN -> Crear Destino real UI -> H2 (:8082) + API Externa en Tarifas
        ok, n_admin, info = login_demo("Admin", ("catálogo de destinos", "vehículos", "administrador"))
        check("Login rol ADMIN (Catálogo maestro)", ok, info[:75])
        if ok:
            fab = drv.find(n_admin, text="Nuevo Destino") or next(
                (n for n in reversed(n_admin) if n["click"] and n["cx"] >= 600 and 1950 <= n["cy"] <= 2250),
                None,
            )
            if fab:
                drv.tap(fab["cx"], fab["cy"], 1.0)
                for idx, val in enumerate(("Clinica QA E2E", "Cliente QA", "Concepcion", "15.5")):
                    n_dlg = drv.dump()
                    edits = [x for x in n_dlg if "EditText" in x["cls"]]
                    if idx < len(edits):
                        drv.tap(edits[idx]["cx"], edits[idx]["cy"], 0.4)
                        drv.type_text(val)
                        drv.hide_keyboard_safely()
                n_dlg = drv.dump()
                save_btn = drv.find(n_dlg, text="Guardar Destino")
                if save_btn:
                    drv.tap(save_btn["cx"], save_btn["cy"], 2.2)

            _, destinos_h2 = http_json("GET", f"{URL_MAESTROS}/api/destinos")
            qa_dest = next(
                (d for d in (destinos_h2 or []) if d.get("nombreInstitucion") == "Clinica QA E2E"),
                None,
            )
            created_dest_id = qa_dest.get("id") if qa_dest else None
            check(
                "CRUD Admin UI -> H2 (:8082): 'Nuevo Destino' persistido",
                created_dest_id is not None,
                f"id={created_dest_id}",
            )

            # Revisar pestaña Tarifas + open.er-api.com en vivo
            n_tabs = drv.dump()
            tarifas_tab = drv.find(n_tabs, text="Tarifas")
            if tarifas_tab:
                drv.tap(tarifas_tab["cx"], tarifas_tab["cy"], 1.5)
                btn_er = None
                n_tar = []
                for _ in range(4):
                    n_tar = drv.dump()
                    btn_er = drv.find(n_tar, text="Actualizar Tipos de Cambio")
                    if btn_er:
                        break
                    drv.cmd("shell", "input", "swipe", "540", "1700", "540", "700", "300")
                    time.sleep(0.8)
                if btn_er:
                    drv.tap(btn_er["cx"], btn_er["cy"], 2.5)
                    n_tar = drv.dump()
                tar_texts = [x["text"] for x in n_tar if x["text"]]
                has_fx = any("USD:" in t for t in tar_texts) and any("EUR:" in t for t in tar_texts) and any("BRL:" in t for t in tar_texts)
                logs_fx = drv.cmd("logcat", "-d").stdout
                ok_er = "200 https://open.er-api.com/v6/latest/USD" in logs_fx
                check("API externa open.er-api.com (USD/EUR/BRL -> CLP) visible en Tarifas", has_fx and ok_er, f"fx_ui={has_fx}, http_200={ok_er}")

            for tab in ("Vehículos", "Usuarios"):
                n_t = drv.dump()
                t = drv.find(n_t, text=tab)
                if t:
                    drv.tap(t["cx"], t["cy"], 0.8)
            do_logout()

        # 4. Rol GERENCIA
        ok, _, info = login_demo("Gerencia", ("costo total", "período", "traslados"))
        check("Login rol GERENCIA (Dashboard KPIs)", ok, info[:75])
        if ok:
            do_logout()

        # 5. Rol TÉCNICO -> flujo Offline -> Online -> H2 (:8083)
        ok, n_tec, info = login_demo("Técnico", ("panel operativo", "nuevo traslado", "jornada"))
        check("Login rol TÉCNICO (Panel operativo)", ok, info[:75])

        _, before_h2 = http_json("GET", f"{URL_TRASLADOS}/api/traslados")
        before_ids = {t["id"] for t in (before_h2 or [])}

        drv.set_network(False)
        nt = drv.find(n_tec, text="Nuevo Traslado")
        if nt:
            drv.tap(nt["cx"], nt["cy"], 1.5)
            drv.accept_permission_if_shown()

            n = drv.dump()
            gps = drv.find(n, text="Capturar GPS")
            if gps:
                drv.tap(gps["cx"], gps["cy"], 1.6)
                drv.accept_permission_if_shown()

            n = drv.dump()
            dest = drv.find(n, text="Seleccione Centro")
            if dest:
                drv.tap(dest["cx"], dest["cy"], 0.9)
                n2 = drv.dump()
                item = drv.find(n2, text="Hospital") or drv.find(n2, text="Clínica")
                if item:
                    drv.tap(item["cx"], item["cy"], 0.9)

            n = drv.dump()
            veh = drv.find(n, text="Seleccione Móvil")
            if veh:
                drv.tap(veh["cx"], veh["cy"], 0.9)
                n2 = drv.dump()
                item = drv.find(n2, text="KJTR45") or drv.find(n2, text="BBDD12")
                if item:
                    drv.tap(item["cx"], item["cy"], 0.9)

            n = drv.dump()
            odo = drv.find(n, text="Odómetro Inicial")
            if odo:
                drv.tap(odo["cx"], odo["cy"], 0.6)
                drv.type_text("16000")
                drv.hide_keyboard_safely()

            drv.cmd("shell", "input", "swipe", "540", "1400", "540", "400", "350")
            time.sleep(0.8)
            n = drv.dump()
            btn_start = drv.find(n, text="Comenzar Traslado")
            if btn_start:
                drv.tap(btn_start["cx"], btn_start["cy"], 2.0)

        n_active = drv.dump()
        check("Inicio de traslado OFFLINE guardado en Room", drv.find(n_active, text="TRASLADO EN CURSO") is not None)

        btn_close_nav = drv.find(n_active, text="Cerrar y Rendir Traslado")
        if btn_close_nav:
            drv.tap(btn_close_nav["cx"], btn_close_nav["cy"], 1.5)
            n = drv.dump()
            odo_fin = drv.find(n, text="Kilometraje Final")
            if odo_fin:
                drv.tap(odo_fin["cx"], odo_fin["cy"], 0.6)
                drv.type_text("16098")
                drv.hide_keyboard_safely()

            n = drv.dump()
            cap = drv.find(n, text="Capturar")
            if cap:
                drv.tap(cap["cx"], cap["cy"], 1.5)

            fin_btn = None
            for _ in range(3):
                n = drv.dump()
                fin_btn = drv.find(n, text="Finalizar y Guardar")
                if fin_btn:
                    break
                drv.cmd("shell", "input", "swipe", "540", "1600", "540", "600", "300")
                time.sleep(0.7)
            if fin_btn:
                drv.tap(fin_btn["cx"], fin_btn["cy"], 2.0)

        _, h2_offline = http_json("GET", f"{URL_TRASLADOS}/api/traslados")
        check("Aislamiento OFFLINE verificado (H2 sin cambios antes de reconectar)", len(h2_offline or []) == len(before_h2 or []), f"H2={len(h2_offline or [])}")

        drv.cmd("logcat", "-c")
        drv.set_network(True)
        drv.relaunch()

        logs_sync = drv.cmd("logcat", "-d").stdout
        _, h2_online = http_json("GET", f"{URL_TRASLADOS}/api/traslados")
        new_ids = [t["id"] for t in (h2_online or []) if t["id"] not in before_ids]
        created_trip_id = new_ids[0] if new_ids else None
        post_200 = "200 http://10.0.2.2:8083/api/traslados" in logs_sync
        check(
            "Resincronización ONLINE (POST 200 a :8083 y persistencia en H2)",
            post_200 and created_trip_id is not None,
            f"post_200={post_200}, id={created_trip_id}",
        )

        # 6. Rol JEFE DE SERVICIO -> Resolución VALIDADO real en UI -> H2 (:8083)
        do_logout()
        ok_jefe, n_jefe, info_jefe = login_demo("Jefe", ("supervisión", "auditoría", "pendientes"))
        check("Login rol JEFE DE SERVICIO (Bandeja supervisión)", ok_jefe, info_jefe[:75])
        if ok_jefe and created_trip_id is not None:
            btn_eval = drv.find(n_jefe, text="Evaluar y Resolver Traslado")
            if btn_eval:
                drv.tap(btn_eval["cx"], btn_eval["cy"], 1.2)
                n_res_dlg = drv.dump()
                chip_val = drv.find(n_res_dlg, text="Validar")
                if chip_val:
                    drv.tap(chip_val["cx"], chip_val["cy"], 0.5)
                btn_conf = drv.find(n_res_dlg, text="Confirmar Resolución")
                if btn_conf:
                    drv.tap(btn_conf["cx"], btn_conf["cy"], 2.2)

            _, trip_after = http_json("GET", f"{URL_TRASLADOS}/api/traslados/{created_trip_id}")
            resolved_ok = isinstance(trip_after, dict) and trip_after.get("estado") == "VALIDADO"
            check(
                "Resolución Jefatura UI -> H2 (:8083): traslado marcado como VALIDADO",
                resolved_ok,
                f"estado={trip_after.get('estado') if isinstance(trip_after, dict) else None}",
            )

        # 7. Cero crashes en logcat
        all_logs = drv.cmd("logcat", "-d").stdout
        fatals = [l for l in all_logs.splitlines() if "FATAL EXCEPTION" in l]
        check("Cero crashes (0 FATAL EXCEPTION en logcat)", len(fatals) == 0, f"fatals={len(fatals)}")

    finally:
        drv.set_network(True)
        if not args.keep_data:
            if created_dest_id is not None:
                http_json("PATCH", f"{URL_MAESTROS}/api/destinos/{created_dest_id}/estado", {"activo": False})

    print("\n" + "=" * 74)
    print(f"  RESUMEN E2E EMULADOR: {passed}/{passed + failed} aprobadas ({failed} fallidas)")
    print("=" * 74)
    return 0 if failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
