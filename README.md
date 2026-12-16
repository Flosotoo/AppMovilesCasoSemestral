# TeqRuta – Gestión de Traslados en Terreno (TEQMED SpA)

> **Asignatura:** DSY1105 – Desarrollo de Aplicaciones Móviles (Duoc UC)  
> **Evaluación:** Experiencia de Aprendizaje 3 (Parcial 4 Encargo + Parcial 5 Defensa Individual)

---

## 1. Nombre del Proyecto y Contexto

**TeqRuta** es la aplicación móvil desarrollada para **TEQMED SpA** (Concepción, Chile) orientada a registrar, valorizar, auditar y reportar los traslados operativos en terreno de sus técnicos biomédicos hacia clínicas, hospitales y centros de diálisis de la zona centro-sur (Concepción, Talcahuano, Chillán, Los Ángeles y Temuco).

Opera bajo arquitectura **Offline-First (8 horas sin conexión)** con **SQLite Room** como fuente local de verdad, sincronizada vía **Retrofit** contra **3 microservicios propios en Spring Boot + H2** y complementada con el consumo de una **API externa pública de tipo de cambio (`open.er-api.com`)**.

---

## 2. Integrantes y Planificación

- **Antonio Jara**
- **Florencia Soto**
- **Backlog y distribución de tareas:** [`docs/TeqRuta_Backlog.xlsx`](docs/TeqRuta_Backlog.xlsx) (Épicas `EP01`–`EP07`, Requisitos Funcionales `RF-01`–`RF-38` e Historias de Usuario).

---

## 3. Funcionalidades Implementadas (`EP01`–`EP07`)

- **Acceso y RBAC (`EP01`):** Inicio de sesión (con respaldo offline en Room), **registro de usuarios** (la cuenta nace como `TECNICO` inactiva hasta que un administrador la activa), **recuperación de contraseña** (RUT + correo de la cuenta), **modificación de perfil** (nombre, correo y clave, confirmando la clave actual), persistencia de sesión, consentimiento GPS y navegación según rol (`TECNICO`, `JEFE`, `GERENCIA`, `ADMIN`).
- **Registro en Terreno y Recursos Nativos (`EP02`):** Check-in / Check-out de traslados (Ida/Retorno), sello puntual de ubicación **GPS (`FusedLocationProviderClient`)** y captura fotográfica obligatoria de comprobantes de peaje con **Cámara nativa (`TakePicture` + `FileProvider`)**.
- **Valorización y Auditoría (`EP03`):** Fórmula unificada de combustible CNE `C = (D / R) * P_litro + Peajes` con congelamiento histórico de tarifas y detección bidireccional de desviaciones (`> 10%` o `> 5 km`).
- **Operación Offline-First y Sincronización (`EP04`):** Persistencia local en Room + `SincronizadorTraslados` que transmite automáticamente los registros `PENDIENTE_OFFLINE` hacia `ms-traslados` al recuperar conectividad.
- **Supervisión de Jefatura (`EP05`):** Bandeja de pendientes/resueltos, comparador visual de distancia declarada vs. oficial y resolución (`VALIDADO`, `OBSERVADO`, `RECHAZADO`) sincronizada con `ms-traslados`.
- **Reportes de Gerencia (`EP06`):** Consolidado de costos por cliente, técnico y vehículo con filtros de período y total equivalente en dólares (API externa).
- **Administración CRUD Completa (`EP07`):** Crear (`POST`), leer (`GET`), editar (`PUT`) y dar de baja/reactivar (`PATCH .../estado`, baja lógica) destinos clínicos, vehículos, usuarios y parámetros tarifarios sincronizados con los microservicios. No se borran registros físicamente para no dejar traslados sin vehículo, destino o autor.
- **API Externa vía Retrofit (`IE 3.1.4`):** Lectura en tiempo real de tipos de cambio (**USD→CLP, EUR→CLP y BRL→CLP**) desde `https://open.er-api.com/v6/latest/USD`, mostrada en `ParametrosAdminScreen` y como total en US$ en `GerenciaHomeScreen` (con botón de reintento si no hay conexión), sin interferir con Room ni los microservicios propios.
- **Identidad visual propia:** Paleta TEQMED (azul institucional, verde clínico y naranjo de ruta) en `ui/theme`, logo e ícono de la app propios (`res/drawable/logo_teqruta.xml`, `ic_launcher_*`), animaciones (`AnimatedContent` entre pantallas de acceso, `AnimatedVisibility` y `animateContentSize` en formularios y tarjetas).

---

## 4. Estructura del Monorepo

```text
AppMovilesCasoSemestral/
├── teqruta/                        # Aplicación móvil Android (Kotlin + Jetpack Compose + M3 + MVVM + Room + Retrofit)
│   ├── app/src/main/               # Código fuente, network_security_config.xml y keepRules/rules.keep
│   ├── app/src/test/               # Pruebas unitarias (JUnit 4 + MockK + Coroutines Test)
│   ├── keystore/teqruta-release.jks# Llave de firma digital (RSA 2048)
│   └── apk/TeqRuta-release.apk     # Ejecutable APK Release firmado y verificado
├── backend/                        # 3 Microservicios Spring Boot 3.4.5 + Spring Data JPA + H2
│   ├── ms-usuarios/                # Puerto 8081 · EP01 (Roles, Usuarios y Login)
│   ├── ms-flota-destinos/                # Puerto 8082 · EP07 (Vehículos, Destinos y Parámetros)
│   └── ms-traslados/               # Puerto 8083 · EP02–EP06 (Traslados, Peajes y Resoluciones)
├── docs/
│   └── TeqRuta_Backlog.xlsx        # Backlog oficial del producto (RF-01 a RF-38)
├── scripts/                        # Orquestación local, despliegue ADB y suites E2E (Python 3)
└── README.md
```

---

## 5. Endpoints Utilizados

### 5.1 API Externa Pública (Consumo vía Retrofit – Solo Lectura)

| Servicio | Método | URL | Uso en la App |
| :--- | :---: | :--- | :--- |
| **ExchangeRate-API** | `GET` | `https://open.er-api.com/v6/latest/USD` | Tipos de cambio en vivo (`USD→CLP`, `EUR→CLP`, `BRL→CLP`) en `ParametrosAdminScreen` y total de costos en US$ en `GerenciaHomeScreen` (`TipoCambioRetrofitService`). |

### 5.2 Microservicio `ms-usuarios` (`http://localhost:8081` · Emulador: `http://10.0.2.2:8081`)

| Método | Endpoint | Descripción |
| :---: | :--- | :--- |
| `POST` | `/api/auth/login` | Autentica credenciales y valida cuenta activa |
| `POST` | `/api/auth/registro` | Registro desde la app: crea una cuenta `TECNICO` inactiva (`409` si el RUT o correo ya existen) |
| `POST` | `/api/auth/recuperar` | Recuperación de contraseña: valida RUT + correo de la misma cuenta y guarda la clave nueva (`404` si no coinciden) |
| `GET` | `/api/roles` | Lista roles RBAC (`ADMIN`, `JEFE`, `TECNICO`, `GERENCIA`) |
| `GET` | `/api/usuarios` | Lista todas las cuentas registradas |
| `GET` | `/api/usuarios/{id}` | Obtiene un usuario por ID |
| `POST` | `/api/usuarios` | Crea una cuenta validando unicidad de RUT y correo (`409` si duplicado) |
| `PUT` | `/api/usuarios/{id}` | Actualiza datos de un usuario |
| `PUT` | `/api/usuarios/{id}/perfil` | Modificación de perfil del propio usuario (exige la clave actual; `401` si no es correcta) |
| `PATCH` | `/api/usuarios/{id}/estado` | Baja lógica / reactivación (`{"activo": false}`) |

### 5.3 Microservicio `ms-flota-destinos` (`http://localhost:8082` · Emulador: `http://10.0.2.2:8082`)

| Método | Endpoint | Descripción |
| :---: | :--- | :--- |
| `GET` / `POST` | `/api/vehiculos` | Lista o crea vehículos de flota |
| `PUT` | `/api/vehiculos/{patente}` | Edita un vehículo por patente |
| `PATCH` | `/api/vehiculos/{patente}/estado` | Activa o desactiva un vehículo |
| `GET` / `POST` | `/api/destinos` | Lista o crea recintos clínicos |
| `PUT` | `/api/destinos/{id}` | Edita un destino clínico |
| `PATCH` | `/api/destinos/{id}/estado` | Activa o desactiva un destino |
| `GET` | `/api/parametros` | Lista parámetros tarifarios y umbrales |
| `PUT` | `/api/parametros/{tipo}` | Actualiza valor y fuente de un parámetro |

### 5.4 Microservicio `ms-traslados` (`http://localhost:8083` · Emulador: `http://10.0.2.2:8083`)

| Método | Endpoint | Descripción |
| :---: | :--- | :--- |
| `GET` | `/api/traslados` | Lista traslados (filtros opcionales `?tecnicoId=`, `?estado=`, `?desde=`, `?hasta=`) |
| `GET` | `/api/traslados/{id}` | Obtiene detalle de un traslado UUID |
| `GET` | `/api/traslados/{id}/peajes` | Lista los comprobantes de peaje 1:N del traslado |
| `POST` | `/api/traslados` | Crea o sincroniza idempotentemente un traslado UUID junto a sus peajes |
| `PUT` | `/api/traslados/{id}` | Actualiza/cierra un traslado y reemplaza sus peajes |
| `PATCH` | `/api/traslados/{id}/resolucion` | Registra decisión de Jefatura (`VALIDADO`, `OBSERVADO`, `RECHAZADO`) |
| `PUT` | `/api/traslados/{id}/correccion` | El técnico corrige un traslado `OBSERVADO` y vuelve a quedar pendiente de revisión (`409` si cambió en el servidor) |

> **Sin `DELETE`:** usuarios, vehículos, destinos y traslados se dan de baja con `PATCH .../estado` (baja lógica) para conservar el historial y las referencias entre tablas.

> **Consolas H2 en vivo (usuario `sa`, sin contraseña):**  
> - `http://localhost:8081/h2-console` (`jdbc:h2:file:./data/usuarios;AUTO_SERVER=TRUE`)  
> - `http://localhost:8082/h2-console` (`jdbc:h2:file:./data/flota-destinos;AUTO_SERVER=TRUE`)  
> - `http://localhost:8083/h2-console` (`jdbc:h2:file:./data/traslados;AUTO_SERVER=TRUE`)

---

## 6. Pasos para Ejecutar

### 6.0 Puesta en Marcha y Verificación Automatizada (Recomendado)

Desde la raíz del repositorio (`AppMovilesCasoSemestral/`):

```bash
# Levantar los 3 microservicios, desplegar el APK release en el emulador y verificar todo
python3 scripts/arrancar_todo.py

# Ejecutar suites de verificación real (contratos REST + H2 + emulador E2E)
python3 scripts/4_pruebas_http_automaticas.py
python3 scripts/5_pruebas_e2e_emulador.py

# Detener microservicios o reiniciar semillas H2/Room
python3 scripts/arrancar_todo.py --stop
python3 scripts/1_reset_bases_datos.py --clear-app
```

### 6.1 Levantar los 3 Microservicios (Java 17 + Maven)

En tres terminales separadas desde `AppMovilesCasoSemestral/`:

```bash
# Terminal 1 – ms-usuarios (:8081)
mvn -f backend/ms-usuarios/pom.xml spring-boot:run

# Terminal 2 – ms-flota-destinos (:8082)
mvn -f backend/ms-flota-destinos/pom.xml spring-boot:run

# Terminal 3 – ms-traslados (:8083)
mvn -f backend/ms-traslados/pom.xml spring-boot:run
```

### 6.2 Ejecutar la App Móvil en Emulador Android

1. Abrir `AppMovilesCasoSemestral/teqruta/` en **Android Studio**.
2. Iniciar un emulador Android (API 26+) — el emulador enruta `10.0.2.2` automáticamente al `localhost` del PC.
3. Ejecutar **Run (`app`)** o instalar el APK release firmado:
   ```bash
   adb install teqruta/apk/TeqRuta-release.apk
   ```
4. **Cuentas de prueba pre-sembradas:**
   - Administrador: `admin@teqmed.cl` / `admin123`
   - Jefe de Servicio: `jefe@teqmed.cl` / `jefe123`
   - Técnico en Terreno: `tecnico@teqmed.cl` / `tecnico123`
   - Gerencia: `gerencia@teqmed.cl` / `gerencia123`

### 6.3 Ejecutar Pruebas Unitarias y Reporte de Cobertura JaCoCo (≥ 80%)

```bash
# Pruebas de integración de los 3 microservicios (Spring Boot + MockMvc)
mvn -f backend/ms-usuarios/pom.xml test
mvn -f backend/ms-flota-destinos/pom.xml test
mvn -f backend/ms-traslados/pom.xml test

# Pruebas unitarias Android (JUnit 4 + MockK) + Cobertura JaCoCo 0.8.14
cd teqruta
./gradlew testDebugUnitTest jacocoLogicaReport
# Abrir reporte HTML en: teqruta/app/build/reports/jacoco/jacocoLogicaReport/html/index.html
```

---

## 7. APK Firmado y Llave Digital (`.jks`)

- **APK Release firmado:** [`teqruta/apk/TeqRuta-release.apk`](teqruta/apk/TeqRuta-release.apk)
- **Keystore generado:** [`teqruta/keystore/teqruta-release.jks`](teqruta/keystore/teqruta-release.jks) (alias `teqruta`, RSA 2048 bits, SHA256withRSA, validez 10.000 días)
- **Configuración Gradle:** [`teqruta/app/build.gradle.kts`](teqruta/app/build.gradle.kts) (`signingConfigs.create("release")` leyendo un `teqruta/keystore.properties` local ignorado por Git, para no publicar las contraseñas de la llave) y reglas R8 para Retrofit/Gson en [`teqruta/app/src/main/keepRules/rules.keep`](teqruta/app/src/main/keepRules/rules.keep).

### Comandos utilizados para generar y verificar la firma

```bash
# 1. Generación de la llave digital (.jks)
keytool -genkeypair -v \
  -keystore teqruta/keystore/teqruta-release.jks \
  -alias teqruta -keyalg RSA -keysize 2048 -validity 10000 \
  -dname "CN=TeqRuta, OU=DSY1105, O=TEQMED SpA, L=Concepcion, ST=Biobio, C=CL"

# 2. Compilación del APK Release firmado
cd teqruta && ./gradlew assembleRelease

# 3. Verificación criptográfica de firma (v1/v2/v3)
apksigner verify --verbose --print-certs apk/TeqRuta-release.apk
```

> **Verificación de la firma:** `apksigner verify --print-certs` reporta firma válida con el certificado `CN=TeqRuta, OU=DSY1105, O=TEQMED SpA, L=Concepcion, ST=Biobio, C=CL`.

---

## 8. Evidencia de Trabajo Colaborativo

- **Repositorio:** https://github.com/Flosotoo/AppMovilesCasoSemestral (historial completo en la rama `master`).
- **Commits por integrante** (se obtiene con `git shortlog -sn --all`):

| Integrante | Usuario Git | Commits (al 15-12-2026) |
| :--- | :--- | :---: |
| Antonio Jara | `Antonio Jara` | 42 |
| Florencia Soto | `Flosotoo` | 18 |

- **Planificación:** backlog con épicas, requisitos e historias de usuario en [`docs/TeqRuta_Backlog.xlsx`](docs/TeqRuta_Backlog.xlsx).
