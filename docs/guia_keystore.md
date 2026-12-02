# Guía: sacar las claves del keystore del repositorio (arreglo 1)

## El problema

`teqruta/keystore.properties` está subido a GitHub. Trae la clave del almacén (`storePassword`), la clave de la llave (`keyPassword`) y el alias. Como `teqruta/keystore/teqruta-release.jks` también está en el repo, cualquiera que vea el repositorio puede firmar un APK haciéndose pasar por TeqRuta.

Hay que hacer dos cosas, en este orden:

1. **Cambiar las claves.** Aunque borremos el archivo ahora, las claves viejas siguen en el historial de git (`git log -p`). Por eso no basta con borrarlo: hay que generar un keystore nuevo.
2. **Que el archivo de claves nunca más se suba.**

> El `.jks` y el APK firmado **sí se quedan en el repo**: la rúbrica (IE 3.3.1) los pide, y por eso están como excepción en el `.gitignore`. El `.jks` está cifrado y sin la clave no sirve. Lo único que sale del repo es `keystore.properties`.

## Pasos

Todo se hace desde la raíz del repo (`AppsMoviles/`).

### 1. Dejar de seguir `keystore.properties` (sin borrarlo del disco)

```powershell
git rm --cached teqruta/keystore.properties
```

`--cached` lo quita de git, pero el archivo sigue en tu PC.

### 2. Agregarlo al `.gitignore`

En `.gitignore`, sección `# --- Android / Gradle (teqruta/) ---`, agrega:

```
teqruta/keystore.properties
```

Comprueba que quedó ignorado. Este comando debe mostrar la línea del `.gitignore`:

```powershell
git check-ignore -v teqruta/keystore.properties
```

### 3. Generar un keystore NUEVO con claves nuevas

En Android Studio, con el proyecto `teqruta` abierto:

1. **Build → Generate Signed App Bundle or APK… → APK → Next**.
2. Haz clic en **Create new…**.
3. **Key store path:** `teqruta/keystore/teqruta-release.jks`. Reemplaza el archivo viejo.
4. Inventa claves nuevas: **no reutilices las anteriores**. Usa un alias, por ejemplo `teqruta`, y validez de 25 años.
5. Completa nombre y organización (TeqMed) y haz clic en **OK**.
6. Cierra el asistente sin generar el APK; lo generamos en el paso 5.

Anota las claves en un lugar privado, no en el repo ni en el chat del grupo.

### 4. Crear `keystore.properties` solo en tu PC

Crea `teqruta/keystore.properties` con las claves nuevas:

```properties
storeFile=keystore/teqruta-release.jks
storePassword=CLAVE_NUEVA_DEL_ALMACEN
keyAlias=teqruta
keyPassword=CLAVE_NUEVA_DE_LA_LLAVE
```

`storeFile` es relativo a `teqruta/`, porque `build.gradle.kts` usa `rootProject.file(...)`.

No hay que tocar `build.gradle.kts`. Ya lee el archivo solo si existe:

```kotlin
val propsFile = rootProject.file("keystore.properties")
if (propsFile.exists()) { ... }
```

Por eso, quien clone el repo sin el archivo igual puede compilar y correr la versión debug. Solo no puede firmar el release.

### 5. Regenerar el APK firmado

Desde `teqruta/`:

```powershell
.\gradlew :app:assembleRelease
```

Copia `app/build/outputs/apk/release/app-release.apk` a `teqruta/apk/TeqRuta-release.apk` para reemplazar el anterior.

Verifica la firma. Debe decir `Verified using v2 scheme: true`:

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\build-tools\<version>\apksigner.bat" verify --verbose teqruta/apk/TeqRuta-release.apk
```

### 6. Commit

Antes de confirmar, revisa con `git status` que `keystore.properties` **no** aparezca.

```powershell
git add .gitignore teqruta/keystore/teqruta-release.jks teqruta/apk/TeqRuta-release.apk
```

```powershell
git commit -m "fix(seguridad): sacar keystore.properties del repo y rotar claves de firma"
```

### 7. Entregar las claves al profesor por privado

Si el profesor necesita firmar o revisar el release, envíale las claves por un canal privado: un mensaje en el AVA, o en persona. Nunca por un issue, un README ni un commit.

## Lista de verificación

- [ ] `git ls-files teqruta/keystore.properties` no muestra nada.
- [ ] `git check-ignore -v teqruta/keystore.properties` muestra la regla.
- [ ] El `.jks` es nuevo y sus claves son distintas de las anteriores.
- [ ] `assembleRelease` funciona en tu PC con el `keystore.properties` local.
- [ ] El APK nuevo pasa `apksigner verify`.
- [ ] Las claves solo se compartieron por privado.

## Para defenderlo en la presentación

> "Las credenciales de firma no van en el control de versiones: el `.jks` está cifrado y se sube porque lo pide la rúbrica, pero sus claves viven en un `keystore.properties` local que está en el `.gitignore`. Como las claves anteriores quedaron en el historial de git, no bastaba con borrar el archivo: generamos un keystore nuevo con claves nuevas, así las viejas ya no firman nada."
