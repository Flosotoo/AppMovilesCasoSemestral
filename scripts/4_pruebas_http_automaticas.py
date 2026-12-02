#!/usr/bin/env python3
"""Suite de Pruebas HTTP Automáticas y Auditoría de Contratos de TeqRuta.

- Audita contratos estáticos (@RestController) buscando mappings duplicados.
- Ejecuta pruebas reales (casos positivos, negativos, unicidad, idempotencia,
  filtros, peajes 1:N, validación de campos persistidos y limpieza) contra los
  3 microservicios Spring Boot + H2 y la API externa open.er-api.com.
"""

import re
import sys
import time
import uuid

from _common import (
    ROOT,
    URL_ER_API,
    URL_MAESTROS,
    URL_TRASLADOS,
    URL_USUARIOS,
    configure_utf8,
    http_json,
)

configure_utf8()


class TestRunner:
    def __init__(self):
        self.passed = 0
        self.failed = 0
        self.errors = []

    def check(self, name, condition, detail=""):
        if condition:
            self.passed += 1
            print(f"[PASS] {name}" + (f" ({detail})" if detail else ""))
        else:
            self.failed += 1
            msg = f"{name}: {detail}" if detail else name
            self.errors.append(msg)
            print(f"[FAIL] {msg}")


def mapping_paths(args_str):
    if not args_str:
        return [""]
    found = re.findall(r'"([^"]*)"', args_str)
    return found or [""]


def auditar_contratos(runner):
    print("\n=== 1. AUDITORÍA ESTÁTICA DE CONTRATOS REST ===")
    annotation = re.compile(r"@(Get|Post|Put|Delete|Patch)Mapping\b\s*(?:\(([^)]*)\))?")
    seen = {}
    duplicates = []
    total_routes = 0

    for java_file in (ROOT / "backend").glob("ms-*/src/main/java/**/*.java"):
        src = java_file.read_text(encoding="utf-8")
        if "@RestController" not in src:
            continue
        ms_name = java_file.relative_to(ROOT / "backend").parts[0]
        header = src.split("public class")[0]
        base_m = re.search(r"@RequestMapping\s*\(([^)]*)\)", header)
        prefixes = mapping_paths(base_m.group(1)) if base_m else [""]
        for match in annotation.finditer(src):
            method = match.group(1).upper()
            for prefix in prefixes:
                for suffix in mapping_paths(match.group(2)):
                    full = (prefix.rstrip("/") + "/" + suffix.lstrip("/")).rstrip("/") or "/"
                    norm = re.sub(r"\{[^}]+\}", "{}", full)
                    key = (ms_name, method, norm)
                    total_routes += 1
                    if key in seen:
                        duplicates.append(f"{ms_name} {method} {full}")
                    seen[key] = str(java_file.relative_to(ROOT))

    runner.check(
        "Contratos REST sin mappings duplicados",
        total_routes >= 20 and not duplicates,
        f"rutas={total_routes}, duplicados={duplicates}",
    )


def probar_ms_usuarios(runner):
    print("\n=== 2. MS-USUARIOS (:8081) ===")
    code, roles = http_json("GET", f"{URL_USUARIOS}/api/roles")
    runner.check(
        "GET /api/roles devuelve >= 4 roles",
        code == 200 and isinstance(roles, list) and len(roles) >= 4,
        f"code={code}, n={len(roles) if isinstance(roles, list) else 0}",
    )

    code, body = http_json("POST", f"{URL_USUARIOS}/api/auth/login", {"email": "admin@teqmed.cl", "clave": "admin123"})
    runner.check(
        "POST /api/auth/login válido (Admin)",
        code == 200 and isinstance(body, dict) and body.get("rolCodigo") == "ADMIN",
        f"code={code}",
    )

    code, _ = http_json("POST", f"{URL_USUARIOS}/api/auth/login", {"email": "admin@teqmed.cl", "clave": "clave_incorrecta"})
    runner.check("POST /api/auth/login clave incorrecta -> 401", code == 401, f"code={code}")

    code, _ = http_json("POST", f"{URL_USUARIOS}/api/auth/login", {"email": "inexistente@teqmed.cl", "clave": "123"})
    runner.check("POST /api/auth/login correo inexistente -> 401", code == 401, f"code={code}")

    suffix = uuid.uuid4().hex[:6]
    qa_rut = f"88{suffix}-K"
    qa_email = f"qa.{suffix}@teqmed.cl"
    uid = None
    try:
        payload = {
            "rut": qa_rut,
            "nombre": "QA Automatizado",
            "email": qa_email,
            "hashClave": "qa1234",
            "rolId": 3,
            "activo": True,
            "primerAcceso": False,
            "consentimientoUbicacion": True,
            "actualizadoEn": int(time.time() * 1000),
        }
        code, created = http_json("POST", f"{URL_USUARIOS}/api/usuarios", payload)
        uid = created.get("id") if isinstance(created, dict) else None
        runner.check("POST /api/usuarios crea usuario temporal -> 201", code == 201 and uid is not None, f"code={code}, id={uid}")

        code_dup, _ = http_json("POST", f"{URL_USUARIOS}/api/usuarios", payload)
        runner.check("POST /api/usuarios duplicado (RUT/email) -> 409", code_dup == 409, f"code={code_dup}")

        if uid is not None:
            code_p, patched = http_json("PATCH", f"{URL_USUARIOS}/api/usuarios/{uid}/estado", {"activo": False})
            runner.check(
                "PATCH /api/usuarios/{id}/estado desactiva cuenta -> 200",
                code_p == 200 and isinstance(patched, dict) and patched.get("activo") is False,
                f"code={code_p}",
            )

            code_forb, _ = http_json("POST", f"{URL_USUARIOS}/api/auth/login", {"email": qa_email, "clave": "qa1234"})
            runner.check("POST /api/auth/login cuenta desactivada -> 403", code_forb == 403, f"code={code_forb}")

            payload["nombre"] = "QA Editado"
            payload["activo"] = True
            code_u, updated = http_json("PUT", f"{URL_USUARIOS}/api/usuarios/{uid}", payload)
            runner.check(
                "PUT /api/usuarios/{id} actualiza nombre -> 200",
                code_u == 200 and isinstance(updated, dict) and updated.get("nombre") == "QA Editado",
                f"code={code_u}",
            )
    finally:
        if uid is not None:
            code_d, _ = http_json("DELETE", f"{URL_USUARIOS}/api/usuarios/{uid}")
            runner.check("DELETE /api/usuarios/{id} limpieza -> 204", code_d == 204, f"code={code_d}")
            code_404, _ = http_json("GET", f"{URL_USUARIOS}/api/usuarios/{uid}")
            runner.check("GET /api/usuarios/{id} tras eliminar -> 404", code_404 == 404, f"code={code_404}")


def probar_ms_maestros(runner):
    print("\n=== 3. MS-FLOTA-DESTINOS (:8082) ===")
    patente_raw = f"qa{uuid.uuid4().hex[:4]}"
    patente_up = patente_raw.upper()
    dest_id = None

    # Vehículos CRUD + normalización
    try:
        veh_payload = {
            "patente": patente_raw,
            "marca": "Suzuki",
            "modelo": "Swift QA",
            "propiedad": "EMPRESA",
            "tipoCombustible": "BENZINA_95",
            "rendimientoKmL": 15.0,
            "activo": True,
            "actualizadoEn": int(time.time() * 1000),
        }
        code, veh = http_json("POST", f"{URL_MAESTROS}/api/vehiculos", veh_payload)
        runner.check(
            "POST /api/vehiculos crea y normaliza patente -> 201",
            code == 201 and isinstance(veh, dict) and veh.get("patente") == patente_up,
            f"code={code}, pat={veh.get('patente') if isinstance(veh, dict) else None}",
        )

        veh_payload["modelo"] = "Swift QA Edit"
        code_u, veh_u = http_json("PUT", f"{URL_MAESTROS}/api/vehiculos/{patente_up}", veh_payload)
        runner.check(
            "PUT /api/vehiculos/{patente} actualiza -> 200",
            code_u == 200 and isinstance(veh_u, dict) and veh_u.get("modelo") == "Swift QA Edit",
            f"code={code_u}",
        )

        code_p, veh_p = http_json("PATCH", f"{URL_MAESTROS}/api/vehiculos/{patente_up}/estado", {"activo": False})
        runner.check(
            "PATCH /api/vehiculos/{patente}/estado -> 200",
            code_p == 200 and isinstance(veh_p, dict) and veh_p.get("activo") is False,
            f"code={code_p}",
        )
    finally:
        code_d, _ = http_json("DELETE", f"{URL_MAESTROS}/api/vehiculos/{patente_up}")
        runner.check("DELETE /api/vehiculos/{patente} limpieza -> 204", code_d == 204, f"code={code_d}")
        code_404, _ = http_json("DELETE", f"{URL_MAESTROS}/api/vehiculos/{patente_up}")
        runner.check("DELETE /api/vehiculos inexistente -> 404", code_404 == 404, f"code={code_404}")

    # Destinos CRUD (incluye PUT y 404)
    try:
        dest_payload = {
            "nombreInstitucion": "Clínica QA HTTP",
            "nombreCliente": "Cliente QA",
            "tipoRecinto": "CLINICA",
            "comuna": "Concepción",
            "distanciaOficialKm": 14.5,
            "montoPeajeEstandar": 1200,
            "activo": True,
            "actualizadoEn": int(time.time() * 1000),
        }
        code, dest = http_json("POST", f"{URL_MAESTROS}/api/destinos", dest_payload)
        dest_id = dest.get("id") if isinstance(dest, dict) else None
        runner.check("POST /api/destinos crea destino -> 201", code == 201 and dest_id is not None, f"code={code}, id={dest_id}")

        if dest_id is not None:
            dest_payload["nombreInstitucion"] = "Clínica QA HTTP Edit"
            dest_payload["distanciaOficialKm"] = 22.0
            code_u, dest_u = http_json("PUT", f"{URL_MAESTROS}/api/destinos/{dest_id}", dest_payload)
            runner.check(
                "PUT /api/destinos/{id} actualiza nombre y distancia -> 200",
                code_u == 200
                and isinstance(dest_u, dict)
                and dest_u.get("nombreInstitucion") == "Clínica QA HTTP Edit"
                and abs(float(dest_u.get("distanciaOficialKm", 0)) - 22.0) < 0.01,
                f"code={code_u}",
            )

            code_p, dest_p = http_json("PATCH", f"{URL_MAESTROS}/api/destinos/{dest_id}/estado", {"activo": False})
            runner.check(
                "PATCH /api/destinos/{id}/estado -> 200",
                code_p == 200 and isinstance(dest_p, dict) and dest_p.get("activo") is False,
                f"code={code_p}",
            )
    finally:
        if dest_id is not None:
            code_d, _ = http_json("DELETE", f"{URL_MAESTROS}/api/destinos/{dest_id}")
            runner.check("DELETE /api/destinos/{id} limpieza -> 204", code_d == 204, f"code={code_d}")
            code_404, _ = http_json("DELETE", f"{URL_MAESTROS}/api/destinos/{dest_id}")
            runner.check("DELETE /api/destinos inexistente -> 404", code_404 == 404, f"code={code_404}")

    # Parámetros GET + PUT (restaurando valor original)
    code, params = http_json("GET", f"{URL_MAESTROS}/api/parametros")
    runner.check(
        "GET /api/parametros devuelve tarifas activas",
        code == 200 and isinstance(params, list) and len(params) >= 1,
        f"code={code}, n={len(params) if isinstance(params, list) else 0}",
    )
    if isinstance(params, list) and params:
        target = next((p for p in params if p.get("tipo") == "PRECIO_LITRO_CNE"), params[0])
        tipo = target["tipo"]
        orig_val = float(target["valor"])
        orig_ref = target.get("fuenteReferencia") or ""
        test_val = orig_val + 10.0
        try:
            code_up, updated_p = http_json(
                "PUT",
                f"{URL_MAESTROS}/api/parametros/{tipo}",
                {"valor": test_val, "fuenteReferencia": "Prueba QA HTTP"},
            )
            runner.check(
                f"PUT /api/parametros/{tipo} actualiza valor -> 200",
                code_up == 200 and isinstance(updated_p, dict) and abs(float(updated_p.get("valor", 0)) - test_val) < 0.01,
                f"code={code_up}, valor={updated_p.get('valor') if isinstance(updated_p, dict) else None}",
            )
        finally:
            http_json(
                "PUT",
                f"{URL_MAESTROS}/api/parametros/{tipo}",
                {"valor": orig_val, "fuenteReferencia": orig_ref},
            )


def probar_ms_traslados(runner):
    print("\n=== 4. MS-TRASLADOS (:8083) - ESQUEMA REAL, PEAJES 1:N, IDEMPOTENCIA Y RESOLUCIÓN ===")
    qa_uuid = f"qa-e2e-{uuid.uuid4()}"
    now = int(time.time() * 1000)
    try:
        traslado_payload = {
            "id": qa_uuid,
            "tecnicoId": 3,
            "vehiculoPatente": "KJTR45",
            "destinoId": 1,
            "sentido": "IDA",
            "timestampInicio": now - 600000,
            "timestampFin": now,
            "odometroInicial": 20000.0,
            "odometroFinal": 20010.0,
            "latitudInicio": -36.8270,
            "longitudInicio": -73.0503,
            "timestampGpsInicio": now - 600000,
            "latitudFin": -36.8201,
            "longitudFin": -73.0444,
            "timestampGpsFin": now,
            "montoPeajes": 1800,
            "fotoPeajeUri": "file:///qa/peaje1.jpg",
            "timestampFotoPeaje": now,
            "costoTotal": 2833.33,
            "precioLitroAplicado": 1240.0,
            "tarifaKmAplicada": None,
            "porcentajeDesviacion": 92.3,
            "desviacionDetectada": True,
            "estado": "FINALIZADO",
            "peajes": [
                {
                    "monto": 1800,
                    "fotoUri": "file:///qa/peaje1.jpg",
                    "timestampFoto": now,
                }
            ],
        }

        # 1er POST verificando valores reales persistidos (anti falso positivo Jackson)
        code1, t1 = http_json("POST", f"{URL_TRASLADOS}/api/traslados", traslado_payload)
        fields_ok = (
            isinstance(t1, dict)
            and t1.get("id") == qa_uuid
            and abs(float(t1.get("costoTotal") or 0) - 2833.33) < 0.01
            and t1.get("montoPeajes") == 1800
            and t1.get("desviacionDetectada") is True
        )
        runner.check(
            "POST /api/traslados persiste costoTotal, montoPeajes y desviación reales -> 200",
            code1 == 200 and fields_ok,
            f"code={code1}, costo={t1.get('costoTotal') if isinstance(t1, dict) else None}",
        )

        # 2do POST idéntico (idempotencia por UUID)
        _, before_list = http_json("GET", f"{URL_TRASLADOS}/api/traslados")
        count_before = len(before_list) if isinstance(before_list, list) else -1
        code2, _ = http_json("POST", f"{URL_TRASLADOS}/api/traslados", traslado_payload)
        _, after_list = http_json("GET", f"{URL_TRASLADOS}/api/traslados")
        count_after = len(after_list) if isinstance(after_list, list) else -1
        runner.check(
            "POST /api/traslados idempotente por UUID (no duplica)",
            code2 == 200 and count_before == count_after,
            f"before={count_before}, after={count_after}",
        )

        # PUT /api/traslados/{id}
        traslado_payload["odometroFinal"] = 20012.0
        traslado_payload["costoTotal"] = 3040.0
        code_put, t_put = http_json("PUT", f"{URL_TRASLADOS}/api/traslados/{qa_uuid}", traslado_payload)
        runner.check(
            "PUT /api/traslados/{id} actualiza odometroFinal y costoTotal -> 200",
            code_put == 200
            and isinstance(t_put, dict)
            and abs(float(t_put.get("odometroFinal") or 0) - 20012.0) < 0.01
            and abs(float(t_put.get("costoTotal") or 0) - 3040.0) < 0.01,
            f"code={code_put}",
        )

        # GET /{id}/peajes (verifica relación 1:N real)
        code_pj, peajes = http_json("GET", f"{URL_TRASLADOS}/api/traslados/{qa_uuid}/peajes")
        runner.check(
            "GET /api/traslados/{id}/peajes devuelve comprobante persistido (monto=1800)",
            code_pj == 200 and isinstance(peajes, list) and len(peajes) == 1 and peajes[0].get("monto") == 1800,
            f"code={code_pj}, peajes={peajes}",
        )

        # PATCH /{id}/resolucion usando estado oficial VALIDADO
        code_res, resolved = http_json(
            "PATCH",
            f"{URL_TRASLADOS}/api/traslados/{qa_uuid}/resolucion",
            {"jefeResolucionId": 2, "decisionResolucion": "VALIDADO", "comentarioResolucion": "Validado QA"},
        )
        runner.check(
            "PATCH /api/traslados/{id}/resolucion cambia estado a VALIDADO -> 200",
            code_res == 200
            and isinstance(resolved, dict)
            and resolved.get("estado") == "VALIDADO"
            and resolved.get("decisionResolucion") == "VALIDADO",
            f"code={code_res}, estado={resolved.get('estado') if isinstance(resolved, dict) else None}",
        )

        # GET con filtros combinados
        code_f, filtered = http_json(
            "GET",
            f"{URL_TRASLADOS}/api/traslados?tecnicoId=3&estado=VALIDADO&desde={now - 700000}&hasta={now + 60000}",
        )
        found_in_filter = isinstance(filtered, list) and any(item.get("id") == qa_uuid for item in filtered)
        runner.check(
            "GET /api/traslados?tecnicoId=3&estado=VALIDADO&desde&hasta encuentra traslado",
            code_f == 200 and found_in_filter,
            f"code={code_f}, matches={len(filtered) if isinstance(filtered, list) else 0}",
        )
    finally:
        code_d, _ = http_json("DELETE", f"{URL_TRASLADOS}/api/traslados/{qa_uuid}")
        runner.check("DELETE /api/traslados/{id} limpieza -> 204", code_d == 204, f"code={code_d}")
        code_404, _ = http_json("GET", f"{URL_TRASLADOS}/api/traslados/{qa_uuid}")
        runner.check("GET /api/traslados/{id} tras eliminar -> 404", code_404 == 404, f"code={code_404}")


def probar_api_externa(runner):
    print("\n=== 5. API EXTERNA (OPEN ER-API USD -> CLP/EUR/BRL) ===")
    code, data = http_json("GET", URL_ER_API, timeout=8.0)
    rates = data.get("rates", {}) if isinstance(data, dict) else {}
    clp = rates.get("CLP")
    eur = rates.get("EUR")
    brl = rates.get("BRL")
    runner.check(
        "GET open.er-api.com devuelve tasas válidas (CLP, EUR, BRL)",
        code == 200
        and isinstance(clp, (int, float))
        and clp > 500
        and isinstance(eur, (int, float))
        and eur > 0
        and isinstance(brl, (int, float))
        and brl > 0,
        f"code={code}, CLP={clp}, EUR={eur}, BRL={brl}",
    )


def main():
    print("=" * 74)
    print("  TEQRUTA · SUITE DE PRUEBAS HTTP AUTOMÁTICAS Y CONTRATOS REST")
    print("=" * 74)
    runner = TestRunner()
    auditar_contratos(runner)
    probar_ms_usuarios(runner)
    probar_ms_maestros(runner)
    probar_ms_traslados(runner)
    probar_api_externa(runner)

    print("\n" + "=" * 74)
    print(f"  RESUMEN: {runner.passed}/{runner.passed + runner.failed} pruebas aprobadas ({runner.failed} fallidas)")
    print("=" * 74)
    return 0 if runner.failed == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
