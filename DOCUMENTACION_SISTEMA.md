# Documentación Técnica Completa — **Insert Coins**

> **Propósito de este documento**: Explicar de forma exacta y reproducible cómo funciona actualmente toda la aplicación **Insert Coins** (Android y Android TV): su arquitectura, el origen del catálogo y las ROMs, el motor de descarga/scraping/descompresión, la ejecución nativa de emulación en C++ con LibretroDroid, el servidor embebido HTTP + WebSocket para usar móviles como mandos inalámbricos mediante QR, el mapeo de botones físicos/TV, el sistema de perfiles y el modo Speedrun.

---

## 1. Visión General del Sistema

**Insert Coins** es un launcher y emulador retro nativo para **Android TV y dispositivos Android**, escrito en **Kotlin + Jetpack Compose**, que permite:

1. **Acceso por perfil y PIN** desde una pantalla arcade animada.
2. **Catálogo híbrido nube/local** cargado desde **Supabase** (con respaldo local embebido en el código si no hay conexión).
3. **Descarga y preparación automática de ROMs** bajo demanda (no incluye las ROMs dentro del APK; las descarga de servidores externos, las valida, descomprime `.7z`/`.zip`/`.gz` y genera `.cue` si hace falta).
4. **Emulación nativa en C++** mediante **LibretroDroid (`GLRetroView`)** y cores Libretro compilados (`.so`) empaquetados en `jniLibs` (con descarga automática de respaldo desde Libretro Buildbot).
5. **Mandos inalámbricos en el móvil sin instalar ninguna app**: un servidor HTTP + WebSocket **Ktor CIO** dentro de la propia TV sirve una página web táctil (`pad-nes.html`) accesible escaneando un **código QR**.
6. **Soporte completo de Android TV**: navegación por D-Pad/control remoto y mandos Bluetooth/USB, ocultación automática de controles táctiles en TV y modo **Speedrun** con guardado/carga instantánea de estado en memoria.

---

## 2. Ficha Técnica, Configuración y Dependencias

### 2.1. Identificación y SDK (`app/build.gradle.kts`, `settings.gradle.kts`, `gradle/libs.versions.toml`)

| Parámetro | Valor actual |
|---|---|
| Nombre visible (`strings.xml` / `metadata.json`) | `Insert Coins` |
| `rootProject.name` (`settings.gradle.kts`) | `Insert Coins` |
| `namespace` | `com.example` |
| `applicationId` | `com.aistudio.insertcoins.rkbvwx` |
| `minSdk` / `targetSdk` / `compileSdk` | `24` / `36` / `36` (minorApiLevel 1) |
| AGP / Kotlin / Java | AGP `9.1.1` / Kotlin `2.4.21` / JVM `11` |
| Compose BOM | `2024.09.00` |
| Repositorios (`settings.gradle.kts`) | `google()`, `mavenCentral()`, `https://jitpack.io` |

### 2.2. Librerías principales utilizadas

* **UI y Android TV**:
  * Jetpack Compose + Material 3 (`androidx.compose.material3`, `material-icons-core`, `material-icons-extended`)
  * `androidx.tv:tv-material:1.0.0` y `androidx.tv:tv-foundation:1.0.0`
  * `io.coil-kt:coil-compose:2.7.0` (carga asíncrona de carátulas desde URLs)
* **Emulación Nativa**:
  * `com.github.Swordfish90:LibretroDroid:0.13.1` (desde **JitPack**): proporciona `GLRetroView`, `GLRetroViewData`, `ShaderConfig`, `RumbleEvent` y puente JNI hacia librerías `libretro`.
* **Servidor de Mandos Móviles + QR**:
  * `io.ktor:ktor-server-cio:3.0.3` (servidor HTTP embebido ligero en Kotlin Coroutines)
  * `io.ktor:ktor-server-websockets:3.0.3` (canal bidireccional de baja latencia `/ws`)
  * `com.google.zxing:core:3.5.3` (generación del Bitmap del código QR en memoria)
* **Red, JSON y Descompresión de ROMs**:
  * `com.squareup.okhttp3:okhttp:4.10.0` (descargas binarias con progreso, scraping HTML y llamadas REST a Supabase)
  * `org.apache.commons:commons-compress:1.26.1` + `org.tukaani:xz:1.9` (extracción nativa de archivos `.7z` con `SevenZFile`)
  * `java.util.zip.ZipInputStream`, `ZipFile`, `GZIPInputStream` (extracción de `.zip`, `.gz` y lectura del propio APK)
  * `org.json.JSONArray` / `JSONObject` (incluido en Android SDK)

### 2.3. Configuración de `AndroidManifest.xml`

* **Permisos**:
  * `android.permission.INTERNET`
  * `android.permission.ACCESS_NETWORK_STATE`
  * `android.permission.ACCESS_WIFI_STATE`
* **Features opcionales (`required="false"`)**:
  * `android.software.leanback` (compatibilidad con Android TV Launcher)
  * `android.hardware.touchscreen` (permite instalarse en televisores sin pantalla táctil)
* **Atributos de `<application>`**:
  * `android:largeHeap="true"` (necesario para ROMs grandes de PS1 de 400–520 MB y estados de emulador)
  * `android:hardwareAccelerated="true"`
  * `android:usesCleartextTraffic="true"` (**crítico**: permite que el navegador del móvil acceda al servidor local `http://<IP>:8080/pad` y `ws://<IP>:8080/ws` sin HTTPS)
  * `android:banner="@drawable/banner"` (banner horizontal para el launcher de Android TV)
* **Activity (`MainActivity`)**:
  * `android:screenOrientation="sensorLandscape"` (siempre apaisado)
  * `intent-filter` con `CATEGORY_LAUNCHER` (móvil/tablet) y `CATEGORY_LEANBACK_LAUNCHER` (Android TV)

---

## 3. Estructura de Archivos del Proyecto

```text
app/src/main/
├── AndroidManifest.xml
├── assets/
│   └── pad/
│       └── pad-nes.html                 # Mando táctil web servido por Ktor al móvil
├── jniLibs/
│   ├── arm64-v8a/                       # TVs reales y móviles modernos (ARM 64-bit)
│   │   ├── libfceumm_libretro_android.so      # Core NES
│   │   ├── libsnes9x_libretro_android.so      # Core SNES
│   │   └── libpcsx_rearmed_libretro_android.so # Core PlayStation 1
│   └── x86_64/                          # Emuladores de PC (Android Studio / x86_64)
│       ├── libfceumm_libretro_android.so
│       ├── libsnes9x_libretro_android.so
│       └── libpcsx_rearmed_libretro_android.so
├── java/com/example/
│   ├── MainActivity.kt                  # Arranque, PadServer, estado global y routing
│   ├── data/
│   │   ├── SupabaseGamesRepository.kt   # Cliente REST de catálogo desde Supabase
│   │   ├── UserProfileManager.kt        # Perfiles por PIN + SharedPreferences + sync Supabase
│   │   ├── RomManager.kt                # Scraping, descarga, detección mágica y descompresión de ROMs
│   │   ├── CoreManager.kt               # Localización / extracción / descarga de cores .so
│   │   ├── PadServer.kt                 # Servidor HTTP + WebSocket (puerto 8080 y fallbacks)
│   │   ├── InputBridge.kt               # Traducción botones WebSocket -> RetroPad / Menús TV
│   │   ├── NetworkUtils.kt              # Detección inteligente de IP LAN (Wi-Fi/Ethernet)
│   │   └── QrCodeHelper.kt              # Generador de códigos QR con ZXing
│   ├── model/
│   │   ├── GameData.kt                  # Modelos GameInfo/RetroSystem + catálogo fallback + búsqueda
│   │   └── UserProfile.kt               # Modelo UserProfile y perfiles por defecto (1111, 2222, 3333)
│   ├── speedrun/
│   │   ├── SpeedrunManager.kt           # Gestión de intentos, récords y save states 1-1
│   │   └── SpeedrunOverlay.kt           # HUD de cronómetro, progreso vs Rey Leo y compartir reto
│   └── ui/
│       ├── theme/                       # Color.kt, Theme.kt, Type.kt
│       ├── components/
│       │   ├── RetroLogo.kt             # Logo pixelado "INSERT COINS" con borde/sombra
│       │   ├── CoverArt.kt              # Carátula con Coil + fallback drawable + canvas procedural
│       │   ├── DownloadDialog.kt        # Modal ficha técnica, progreso de ROM y botón Jugar/Reto
│       │   └── ConnectPadsDialog.kt     # Modal QR, selector de IP LAN, slots P1..P4 y prueba A
│       └── screens/
│           ├── HomeScreen.kt            # Fondo GIF arcade, botón parpadeante JUGAR y entrada de PIN
│           ├── LibraryScreen.kt         # Buscador, banner Speedrun, pestañas por consola, grid y cajón lateral
│           └── EmulatorScreen.kt        # Contenedor OpenGL (GLRetroView), controles hardware y errores
└── res/
    ├── drawable/                        # Fondos (GIF/poster), iconos consolas, carátulas fallback, banner, launcher
    ├── font/                            # press_start_2p.ttf y nunito.ttf
    └── values/                          # strings.xml, colors.xml, themes.xml
```

---

## 4. Flujo General de Ejecución y Navegación

La navegación se gestiona en `MainActivity.kt` mediante un `enum class Screen { HOME, LIBRARY, EMULATOR }` sin necesidad de NavController complejo, controlando el botón físico Atrás con `BackHandler` en cada pantalla y en `dispatchKeyEvent`:

1. **`MainActivity.onCreate()`**:
   * Activa pantalla completa borde a borde (`enableEdgeToEdge()`).
   * Inicializa `UserProfileManager.initialize(applicationContext)` cargando el último PIN activo (`1111` por defecto).
   * Arranca el singleton **`PadServer`** en segundo plano (`MainActivity.padServerInstance`), escuchando en `0.0.0.0:8080` desde el primer segundo (así el mando móvil puede controlar incluso los menús antes de abrir un juego).
   * Dentro de `PixelBoxApp()`, un `LaunchedEffect(Unit)` llama a `SupabaseGamesRepository.loadGamesFromSupabase()`.
2. **`Screen.HOME` (`HomeScreen.kt`)**:
   * Muestra fondo animado `R.drawable.bg_arcade_home` (decodificado con `ImageDecoder` / `AnimatedImageDrawable` en Android 9+ y poster estático en anteriores), el logo `RetroLogo` y el botón parpadeante **`JUGAR`**.
   * Al pulsar `JUGAR`, se transforma en el campo de clave de 4 caracteres (`RetroTextEntryConsole`). Al completar 4 caracteres o pulsar Enter/Entrar, valida el PIN en `UserProfileManager.loginWithPin()`.
3. **`Screen.LIBRARY` (`LibraryScreen.kt`)**:
   * Barra superior (`TopHeaderBar`): botón menú lateral, botón VIP, insignia de estado Supabase (`● SUPABASE (N)` o `○ MODO LOCAL`), logo centrado, botón **`Mando 📱`** (abre `ConnectPadsDialog`), **Perfil**, y **Ajustes**.
   * Buscador en tiempo real (`RetroSearchBar` -> `searchGames()`).
   * Banner destacado de Speedrun (**`⚡ RETO SPEEDRUNNER DE LA SEMANA`**).
   * Pestañas horizontales por consola (`Nintendo NES`, `Super Nintendo`, `PlayStation 1`) y rejilla adaptativa (`LazyVerticalGrid`) de carátulas (`GameCard`).
   * Al elegir un juego, se abre el modal **`DownloadDialog`**.
4. **`Screen.EMULATOR` (`EmulatorScreen.kt`)**:
   * Marca `MainActivity.isPlayingGame = true`.
   * Descarga o verifica la ROM (`RomManager.downloadRom`), asegura el core nativo `.so` (`CoreManager.ensureCore`), instancia `GLRetroView` y registra la referencia en `MainActivity.activeRetroView`.
   * Si `isSpeedrunMode == true`, superpone `SpeedrunOverlay` y restaura el punto guardado o pulsa `START` automáticamente para entrar en el nivel 1-1.
   * Al salir (botón `SALIR`, tecla `BACK`, o botón `VOLVER AL MENÚ` del móvil), destruye `GLRetroView`, limpia `activeRetroView = null` y regresa a `Screen.LIBRARY`.

---

## 5. Sistema de Perfiles y PIN (`UserProfileManager.kt`, `UserProfile.kt`)

* **PINs válidos preconfigurados (`VALID_PINS`)**:
  * `"1111"` → `PixelGamer_1111` (👾, Nv. 42, *Maestro Retro 8-Bits*)
  * `"2222"` → `SpeedRunner_2222` (⚡, Nv. 28, *Especialista en Retos*)
  * `"3333"` → `ArcadeKing_3333` (🕹️, Nv. 35, *Campeón de Torneos*)
* **Persistencia local**:
  * Se guarda en `SharedPreferences` (`"insert_coins_user_profiles"`) usando claves prefijadas por PIN (`${pin}_username`, `${pin}_avatar_emoji`, `${pin}_speedrun_record`, `${pin}_speedrun_attempts`, etc.) y `last_active_pin`.
* **Sincronización con Supabase**:
  * Cada inicio de sesión, cambio de nombre/avatar o nuevo intento de speedrun lanza una petición asíncrona `POST` a:
    `https://gslwvqpvpxvhallalrvl.supabase.co/rest/v1/profiles`
  * Usa la cabecera `Prefer: resolution=merge-duplicates` (upsert por `id = "user_<pin>"`).
  * Si Supabase está sin conexión o devuelve error HTTP, el sistema **no bloquea ni falla**: registra un `Log.w` y mantiene los datos persistidos localmente.

---

## 6. De Dónde Salen los Juegos y las ROMs (Catálogo y Almacenamiento)

### 6.1. ¿Están las ROMs dentro del código de la app?

**No.** El APK **no contiene archivos de juegos** (`.nes`, `.smc`, `.pbp`, `.chd`, etc.) para mantener la aplicación ligera y desacoplada. Lo que sí contiene la app es:
1. Un **catálogo dinámico** desde Supabase y un **catálogo de respaldo embebido** en `GameData.kt` con los metadatos y URLs de descarga.
2. Los **emuladores nativos (`.so`)** en `app/src/main/jniLibs/`.

### 6.2. Origen del Catálogo (`SupabaseGamesRepository.kt` y `GameData.kt`)

1. **Fuente principal (Nube — Supabase REST API)**:
   * Endpoint: `GET https://gslwvqpvpxvhallalrvl.supabase.co/rest/v1/games?select=*`
   * Autenticación: cabeceras `apikey` y `Authorization: Bearer <SUPABASE_KEY>` (`sb_publishable_KeHQePV-OucnB47XB83uEQ_KMQvS7jK`).
   * Mapea el campo `platform` de la tabla:
     * `NES` → `"Nintendo NES"`
     * `SNES` → `"Super Nintendo"`
     * `PS`, `PS1`, `PLAYSTATION`, `PLAYSTATION 1` → `"PlayStation 1"`
     * `N64` → `"Nintendo 64"`, `GBA` → `"Game Boy Advance"`, `MD`/`GENESIS` → `"Mega Drive"`
   * Deduce la extensión del archivo (`7z`, `zip`, `cue`, `PBP`, `nes`, `smc`) a partir de `rom_url`, `file_format` o plataforma.
   * Aunque Supabase responda con éxito, inyecta automáticamente `Super Mario Bros. 3` desde el respaldo local si no viene en la respuesta de Supabase.
   * Reconstruye dinámicamente los `StateFlow` `gamesList` y `systemsList` y marca `_isConnected = true`.

2. **Fuente de respaldo (Offline / Fallback — `SUPABASE_INITIAL_GAMES` en `GameData.kt`)**:
   * Al iniciar, `_gamesList` ya arranca precargado con **21 juegos**:
     * **Nintendo NES (10)**: *Super Mario Bros*, *Super Mario Bros. 3*, *Contra*, *Mega Man 2*, *The Legend of Zelda*, *Ninja Gaiden*, *Super C*, *Castlevania*, *Battle City*, *Donkey Kong Classics*.
     * **Super Nintendo (6)**: *Super Mario World*, *Super Mario Kart*, *Super Metroid*, *Street Fighter II: The World Warrior*, *The Legend of Zelda: A Link to the Past*, *final fantasy vi*.
     * **PlayStation 1 (5)**: *World Soccer Winning Eleven 2002*, *Tekken 3*, *Crash Bandicoot 3: Warped*, *Tekken 2*, *Dragon Ball GT: Final Bout*.
   * Si Supabase falla (sin red, timeout o lista vacía `[]`), marca `_isConnected = false`, emite un `Log.w` silencioso y conserva intacto este catálogo local.

### 6.3. Servidores externos donde están alojadas las ROMs

Las URLs configuradas (`romUrl`) y páginas web de origen (`webGameUrl`) apuntan a dos orígenes:
1. **ClassicGameZone**:
   * ROMs NES/SNES: `https://classicgamezone.com/games/roms/{nes|snes}/<slug>.{nes|smc}`
   * ROMs PS1 (formato PBP/7z/psx): `https://roms.classicgamezone.com/ps/<slug>.{PBP|psx|7z}`
   * Página HTML del juego (usada para scraping dinámico): `https://classicgamezone.com/games/<slug>` o `/es/games/<slug>`
2. **Supabase Storage (Bucket público `roms`)**:
   * `https://gslwvqpvpxvhallalrvl.supabase.co/storage/v1/object/public/roms/{nes|snes|ps}/<archivo>`

### 6.4. Carátulas (`CoverArt.kt`)

El orden de prioridad al renderizar la portada de cada juego es:
1. **URL remota (`coverUrl`)** cargada con **Coil** (`SubcomposeAsyncImage`, mayoritariamente `.webp`/`.jpg` de ClassicGameZone).
2. **Recurso local empaquetado (`coverResId`)** en `res/drawable/cover_*.png` (si no hay URL o falla la carga).
3. **Carátula procedural (`ProceduralCoverCanvas`)**: dibuja en `Canvas` un degradado HSL basado en el color de la consola, formas geométricas retro según `gameIndex % 4` y el título dividido en líneas con fuente pixelada.

---

## 7. Descarga, Scraping, Validación y Extracción de ROMs (`RomManager.kt`)

Toda la gestión en disco ocurre dentro del almacenamiento privado de la app (`context.filesDir`), por lo que **no requiere permisos de almacenamiento externo**:

* **Directorio de ROMs**: `filesDir/roms/`
* **Directorio de partidas guardadas / Memory Cards**: `filesDir/saves/`
* **Archivo puntero de resolución**: `filesDir/roms/<cleanSlug>.rompath` (guarda el nombre exacto del archivo final extraído, por ejemplo `tekken-3.pbp` o `juego.cue`).

### Paso 1: Resolución de URLs candidatas (`resolveClassicGameZoneCandidates`)

Antes de descargar, `RomManager` construye una lista ordenada (`linkedSetOf`) de URLs a probar:
1. **Scraping en tiempo real de ClassicGameZone** (si `webGameUrl` contiene `classicgamezone.com`):
   * Descarga las páginas `webGameUrl`, `/games/<slug>` y `/es/games/<slug>` usando un `User-Agent` de Chrome móvil.
   * Desescapa secuencias JSON (`\/`, `\u002F`, `\u0026`) y busca con expresiones regulares:
     * `EJS_gameUrl` (variable estándar de EmulatorJS).
     * Claves JSON comunes (`romUrl`, `rom_url`, `gameUrl`, `game_url`, `romPath`, `fileUrl`, `rom_file`).
     * Enlaces absolutos o relativos terminados en `.nes`, `.smc`, `.sfc`, `.pbp`, `.chd`, `.7z`, `.zip`, `.iso`, `.bin`, `.cue`, `.psx`, `.gba`, `.z64`, `.n64`, `.md`, `.gen`.
     * **`<iframe>` embebidos** (hasta 1 nivel de profundidad dentro de `classicgamezone.com`) para extraer la URL del reproductor si viene encapsulada.
2. **URL explícita (`gameInfo.romUrl`)** configurada en Supabase o `GameData.kt`.
3. **Variantes heurísticas por slug y extensión**: genera combinaciones de `slug`, `Title-Case-Slug`, `compactslug` y `CompactTitleSlug` sobre `roms.classicgamezone.com` y `classicgamezone.com/games/roms/` probando `.PBP`, `.pbp`, `.7z`, `.zip`, `.chd`, `.psx`, `.iso`, `.nes`, `.smc`, `.sfc`.

### Paso 2: Descarga segura y detección por cabeceras mágicas (Magic Bytes)

Por cada URL candidata (con `Referer` y `User-Agent` de navegador, timeout de lectura de 180 s):
1. Rechaza respuestas HTTP no exitosas (`!response.isSuccessful`) y respuestas con `Content-Type: text/html` o `application/json`.
2. Descarga por chunks de 32 KB a un temporal `<romFileName>.download_tmp` notificando el progreso (`0%..90%`).
3. **Filtro anti-soft-404 (`isHtmlOrTextResponse`)**: lee los primeros 256 bytes; si empieza por `<!doctype`, `<html`, `<head`, `<script`, `<?xml` o JSON con `"error"`, descarta el archivo y pasa a la siguiente URL candidata.
4. **Descompresión y empaquetado según firma binaria real** (no confía ciegamente en la extensión de la URL):
   * **GZIP** (`1F 8B`): descomprime con `GZIPInputStream` antes de analizar el contenido interior.
   * **7-Zip** (`37 7A BC AF 27 1C`): extrae con `SevenZFile` (Apache Commons Compress + XZ). Los `.mcr`/`.srm` se envían a `filesDir/saves/` y los juegos a `filesDir/roms/`. Selecciona como archivo principal prioritariamente `.cue`, y si no hay `.cue`, el primero de `pbp`, `chd`, `iso`, `bin`, `smc`, `nes`.
   * **ZIP** (`50 4B 03 04`): misma lógica usando `ZipInputStream`.
   * **CD-ROM BIN crudo (2352 bytes/sector)** (`00 FF*10 00`): lo guarda como `<cleanSlug>.bin` y **genera automáticamente un archivo `.cue`** válido para PS1:
     ```cue
     FILE "<cleanSlug>.bin" BINARY
       TRACK 01 MODE2/2352
         INDEX 01 00:00:00
     ```
   * **Formatos directos detectados por firma**:
     * **PBP** (`00 50 42 50`) → `<cleanSlug>.pbp`
     * **CHD** (`MComprHD`) → `<cleanSlug>.chd`
     * **ISO-9660** (`CD001` en offset `0x8001`) → `<cleanSlug>.iso`
     * O extensión directa verificada (`nes`, `smc`, `sfc`, `cue`, etc.).
5. Guarda el nombre del archivo final en `<cleanSlug>.rompath` y devuelve el `File` listo.

### Paso 3: Caché y recuperación ante errores

* `getRomFile()` comprueba primero `.rompath`, luego extensiones conocidas en `filesDir/roms/`, y si encuentra un `.7z`/`.zip` sin descomprimir en caché lo extrae al vuelo; si encuentra un archivo HTML corrupto guardado previamente, lo borra automáticamente.
* En `DownloadDialog.kt` y `EmulatorScreen.kt`, el botón **`↻ Reintentar`** / **`REPARAR ROM ↺`** llama a `RomManager.deleteRom()`, incrementa el contador de reintento (`downloadAttempt++` o `retryCount++`) y relanza la descarga limpia desde cero.

---

## 8. Ejecución Nativa de Emulación (`CoreManager.kt` + `EmulatorScreen.kt`)

### 8.1. Selección y carga del Core Libretro (`.so`)

`CoreManager` asigna el motor según el nombre del sistema:
* `"Nintendo NES"` → **`fceumm`** (`libfceumm_libretro_android.so`)
* `"Super Nintendo"` → **`snes9x`** (`libsnes9x_libretro_android.so`)
* `"PlayStation 1"` → **`pcsx_rearmed`** (`libpcsx_rearmed_libretro_android.so`)

El método `CoreManager.ensureCore()` busca el `.so` en este orden de prioridad:
1. **`context.applicationInfo.nativeLibraryDir`**: donde Android instala los binarios empaquetados en `app/src/main/jniLibs/{arm64-v8a, x86_64}/`.
2. **`filesDir/cores/`**: carpeta interna privada por si ya se extrajo o descargó previamente.
3. **Extracción directa desde el APK (`context.applicationInfo.sourceDir`)**: abre el APK como `ZipFile` y extrae `lib/<abi>/lib<core>_libretro_android.so` según `Build.SUPPORTED_ABIS`.
4. **Respaldo online desde Libretro Buildbot**: si no existiera para la arquitectura del dispositivo, descarga `https://buildbot.libretro.com/nightly/android/latest/$abi/${coreName}_libretro_android.so.zip`, lo descomprime en `filesDir/cores/` y le da permisos de lectura/ejecución.

### 8.2. Instanciación de `GLRetroView` en `EmulatorScreen.kt`

Cuando la ROM (`isRomReady`) y el core (`isCoreReady`) están listos:
* Se crea un `AndroidView` con `GLRetroView(ctx, GLRetroViewData)`:
  * `coreFilePath`: ruta absoluta al `.so`.
  * `gameFilePath`: ruta absoluta al `.nes` / `.smc` / `.pbp` / `.cue` / `.chd` / `.iso`.
  * `systemDirectory`: `filesDir/system` (para BIOS opcionales si se añadieran).
  * `savesDirectory`: `filesDir/saves` (SRAM y Memory Cards).
  * `shader`: `ShaderConfig.Sharp`.
* Se enlaza al ciclo de vida con `view.onCreate(lifecycleOwner)` y se guarda en `MainActivity.activeRetroView`.
* Se escuchan tres flujos reactivos de LibretroDroid:
  1. `getGLRetroEvents()`: oculta el indicador de carga en cuanto arranca el render OpenGL (con respaldo de 1.5 s).
  2. `getRumbleEvents()`: detecta vibración generada por el juego (golpes, explosiones) y la envía por WebSocket al móvil correspondiente mediante `padServerInstance.sendRumble(player = rEvent.port, durationMs = if (strong) 320 else 90, strong = isStrong)`.
  3. `getGLRetroErrors()`: muestra la pantalla de error con **`REPARAR ROM ↺`**, **`JUGAR EN WEB ▶`** (fallback al navegador) y **`VOLVER ✕`**.

### 8.3. Adaptación específica para Android TV

* `EmulatorScreen.kt` detecta automáticamente si el dispositivo es una TV (`UI_MODE_TYPE_TELEVISION || FEATURE_LEANBACK || !FEATURE_TOUCHSCREEN`).
* En TV **se ocultan por completo** los controles táctiles en pantalla (`!isTvDevice && showTouchControls`, con `showTouchControls = false` por defecto) y también el botón superior `MANDO ON/OFF`.
* Se eliminó la barra inferior de texto de "emulación nativa" para dejar la imagen del juego limpia a pantalla completa bajo la barra superior OSD (o bajo el HUD en modo Speedrun).

---

## 9. Sistema de Mandos Móviles por Wi-Fi/QR y Controles Físicos

Esta es una de las piezas centrales de la arquitectura: permite usar **hasta 4 teléfonos móviles como mandos inalámbricos** en el navegador web (sin instalar ninguna APK en los móviles) y además controlar los **menús de la TV** con el móvil del Jugador 1.

```text
┌───────────────────────────┐            HTTP GET /pad?sys=nes             ┌───────────────────────────┐
│   Móvil / Navegador       │ ◄─────────────────────────────────────────── │   Android TV (App)        │
│   (pad-nes.html + JS)     │                                              │   MainActivity            │
│                           │ ─── WebSocket /ws {"t":"btn","b":"A","d":1} ►│   └── PadServer (Ktor)    │
│   Vibración + Audio       │ ◄── WebSocket /ws {"t":"rumble",...} ────────│       ├── InputBridge     │
│   Multi-touch + WakeLock  │                                              │       ├── GLRetroView     │
└───────────────────────────┘                                              │       └── dispatchKeyEvent│
                                                                           └───────────────────────────┘
```

### 9.1. Detección de IP y Generación del Código QR (`NetworkUtils.kt`, `QrCodeHelper.kt`, `ConnectPadsDialog.kt`)

1. `NetworkUtils.getAllIpAddresses(context)` inspecciona interfaces activas usando tres fuentes en orden:
   * `ConnectivityManager.activeNetwork` + `LinkProperties` (el método más fiable en Android TV).
   * `WifiManager.connectionInfo.ipAddress`.
   * Enumeración de `NetworkInterface.getNetworkInterfaces()` (Wi-Fi `wlan*`, Ethernet `eth*`, Hotspot `ap*`/`rndis*`/`softap*`).
2. `NetworkUtils.getLocalIpAddress()` elige automáticamente la mejor IPv4 LAN con esta prioridad:
   1. `192.168.x.x` (Wi-Fi o Ethernet doméstico)
   2. `10.x.x.x` **excluyendo** `10.0.2.x` (que es la IP NAT interna del emulador de Android Studio)
   3. `172.16.x.x` – `172.31.x.x`
   4. Cualquier interfaz Wi-Fi → Ethernet → primera disponible.
3. `ConnectPadsDialog` genera con **ZXing (`QrCodeHelper`)** un código QR de `380x380 px` apuntando a:
   `http://<IP_SELECCIONADA>:<puerto_activo>/pad?sys=<sistema_actual>`
   * El usuario también puede cambiar manualmente de interfaz de red o escribir una IP personalizada desde el propio diálogo, probar el botón A (`simulateButton(0, "A", true/false)`), reiniciar el servidor y ver en vivo el estado de los 4 slots (`P1..P4`).

### 9.2. Servidor Embebido (`PadServer.kt`)

* Se inicia en `MainActivity.onCreate()` sobre **`0.0.0.0`** probando secuencialmente los puertos **`[8080, 8088, 8888, 8081]`** hasta encontrar uno libre (guarda el elegido en `_activePort`).
* Usa **Ktor CIO** con el plugin **`WebSockets`** (`pingPeriod = 15s`, `timeout = 30s`).
* **Rutas HTTP**:
  * `GET /`: página HTML de estado confirmando puerto activo y enlace a `/pad`.
  * `GET /pad?sys=<sys>`: lee de `assets/pad/pad-<sys>.html`; si no existe plantilla específica para ese sistema (ej. `pad-snes.html` o `pad-psx.html`), hace fallback automático a **`assets/pad/pad-nes.html`**. Añade `Access-Control-Allow-Origin: *` y `Cache-Control: no-cache, no-store, must-revalidate`.
* **Endpoint WebSocket `WS /ws`**:
  * Busca el primer slot libre en `(0..3)` (hasta 4 jugadores simultáneos). Si están todos ocupados, cierra la conexión con `CloseReason.Codes.TRY_AGAIN_LATER`.
  * Al conectar, añade el jugador a `_connectedPlayers` (1..4) y envía el saludo inicial.
  * Mantiene un registro `pressed[slot]` con los botones actualmente pulsados por cada jugador.
  * **Seguridad en desconexión (`finally`)**: si el móvil pierde el Wi-Fi o cierra la pestaña mientras mantenía un botón pulsado, `PadServer` recorre `pressed.remove(slot)` y envía automáticamente `onButton(slot, btn, false)` para evitar botones "pegados".

### 9.3. Protocolo JSON completo Móvil ↔ TV

**Mensajes del Móvil → TV (`/ws`)**:
* Unión (informativo al abrir WS): `{"t":"join","sys":"nes"}`
* Pulsación o suelta de botón: `{"t":"btn","b":"<BOTÓN>","d":1|0}`
  * Valores de `b`: `"UP"`, `"DOWN"`, `"LEFT"`, `"RIGHT"`, `"A"`, `"B"`, `"X"`, `"Y"`, `"L"`, `"R"`, `"SELECT"`, `"START"`.
  * `d`: `1` = pulsado, `0` = soltado.
* Volver al menú de juegos: `{"t":"menu"}`
* Latido cada 10 segundos: `{"t":"ping"}`

**Mensajes de la TV → Móvil (`/ws`)**:
* Asignación de jugador: `{"t":"hello","player":1}` (valores `1` a `4`)
* Vibración háptica por eventos del emulador o navegación: `{"t":"rumble","ms":180,"strong":true|false}`

### 9.4. Mando Web Táctil (`app/src/main/assets/pad/pad-nes.html`)

Es una SPA autocontenida en un único archivo HTML/CSS/JS (~17.7 KB):
* **Pantalla inicial (`#go`)**: botón `▶ TOCA PARA JUGAR` que, aprovechando el gesto del usuario requerido por los navegadores móviles, solicita:
  * Modo pantalla completa (`requestFullscreen`)
  * Bloqueo en orientación horizontal (`screen.orientation.lock('landscape')`)
  * Desbloqueo de `AudioContext` y **Screen Wake Lock** (`navigator.wakeLock.request('screen')`) para que la pantalla del móvil no se apague mientras juegas.
  * Si el móvil se gira en vertical, muestra una pantalla de aviso (`@media (orientation:portrait)`) pidiendo girarlo.
* **Detección multi-touch precisa**:
  * Usa Pointer Events (`pointerdown`, `pointermove`, `pointerup`, `pointercancel`) indexados por `pointerId` para poder pulsar cruceta + `A` + `B` a la vez y deslizar el pulgar sin levantar el dedo.
  * La cruceta tiene zona muerta central (`rad * 0.22`), soporte de diagonales (cuando ambos ejes superan el umbral y ninguno domina por más de `2.2x`) e inclinación visual 3D por CSS (`rotateX`, `rotateY`).
  * También admite teclado físico en PC (`Arrow*`, `Z` = B, `X` = A, `Shift` = SELECT, `Enter` = START).
* **Feedback sensorial**:
  * **Sonido mecánico sintetizado** con WebAudio API (ruido filtrado + oscilador corto al pulsar/soltar, desactivable).
  * **Vibración** (`navigator.vibrate(28)` al pulsar y patrón `[120, 50, 240]` al recibir `rumble` fuerte de la TV, desactivable).
* **Seguridad de salida**: el botón `VOLVER AL MENÚ` exige **doble toque en menos de 2.5 segundos** (`¿SEGURO? TOCA OTRA VEZ`) para evitar salir de la partida accidentalmente.
* **Reconexión automática**: si cae el WebSocket, reintenta con backoff progresivo (`Math.min(tries * 800, 4000)` ms) y actualiza el LED de estado (`VERDE` conectado P1..P4, `AMARILLO` esperando, `ROJO` desconectado/reconectando).

### 9.5. Puente de Entrada (`InputBridge.kt`, `MainActivity.kt` y `EmulatorScreen.kt`)

Dependiendo de si hay un juego activo o estamos navegando por los menús de la TV, `MainActivity` enruta cada evento recibido de `PadServer`:

1. **Cuando hay un emulador activo (`activeRetroView != null`)**:
   * `InputBridge.sendPad(retro, player, button, down)` traduce el nombre del botón mediante `NES_MAP` y aplica `remapGamepadKey`:
     * `"B"` → `KEYCODE_BUTTON_A` → remap a `KEYCODE_BUTTON_B` (botón Sur del RetroPad)
     * `"A"` → `KEYCODE_BUTTON_B` → remap a `KEYCODE_BUTTON_A` (botón Este del RetroPad)
     * `"Y"` → `KEYCODE_BUTTON_X` → remap a `KEYCODE_BUTTON_Y`
     * `"X"` → `KEYCODE_BUTTON_Y` → remap a `KEYCODE_BUTTON_X`
     * Cruceta (`UP`/`DOWN`/`LEFT`/`RIGHT`), `L1`, `R1`, `SELECT`, `START` mantienen su `KeyEvent`.
   * Llama a `retroView.sendKeyEvent(action, retroKey, player)` donde `action` es `0` (DOWN) o `1` (UP) y `player` es `0..3`.
   * *(Nota: el intercambio A↔B y X↔Y hace que la disposición física "Sur = B / Este = A" del mando web y de los mandos Xbox/Android coincida exactamente con la posición Sur/Este de SNES/NES en RetroPad).*

2. **Cuando estamos en los menús de la TV (`activeRetroView == null`, solo `player == 0`)**:
   * `InputBridge.getMenuKeyCode(button)` mapea:
     * `UP/DOWN/LEFT/RIGHT` → `KEYCODE_DPAD_*`
     * `A` → `KEYCODE_DPAD_CENTER` (confirmar/abrir)
     * `START` → `KEYCODE_ENTER`
     * `SELECT` → `KEYCODE_MENU`
   * Inyecta `dispatchKeyEvent(ACTION_DOWN + ACTION_UP)` en el hilo principal (`runOnUiThread`) junto con una microvibración en el móvil (`18 ms`).
   * Si se mantiene pulsada la cruceta (`UP`, `DOWN`, `LEFT`, `RIGHT`), una corrutina espera **300 ms** y luego repite la pulsación cada **120 ms** con vibración suave (`14 ms`) hasta soltar el dedo.

3. **Botón Menú desde el móvil (`onMenu`)**:
   * Si `isPlayingGame == true`, invoca `MainActivity.requestExitEmulator` para cerrar el emulador y regresar a la biblioteca.

4. **Mandos físicos Bluetooth/USB y Mando a distancia de la TV (`EmulatorScreen.kt`)**:
   * El contenedor raíz de `EmulatorScreen` captura teclas con `.onKeyEvent` y `SUPPORTED_GAMEPAD_KEYS` (incluidos `DPAD_CENTER` y `ENTER`, que se mapean a `KEYCODE_BUTTON_B` / botón de acción para poder jugar incluso con el mando simple de la TV).
   * Además, `MainActivity.dispatchKeyEvent()` intercepta `KEYCODE_BACK` durante el juego para salir limpiamente del emulador.

---

## 10. Modo Speedrun (`SpeedrunManager.kt`, `SpeedrunOverlay.kt`)

Diseñado específicamente alrededor de **Super Mario Bros (Mundo 1-1)** con el récord a batir de **"Rey Leo" (`48320 ms` = `00:48.32`)**:

1. **Inicio directo a la partida**:
   * Al lanzar desde el banner de Biblioteca o desde el botón `⚡ Reto 1-1` del diálogo del juego, carga `Super Mario Bros` en `EmulatorScreen` con `isSpeedrunMode = true`.
   * Cuando `GLRetroView` termina de cargar, espera 400 ms e intenta restaurar el archivo binario `filesDir/speedrun_smb_1_1.state` mediante `retroView.unserializeState(bytes)`.
   * Si el usuario aún no ha guardado su propio punto de inicio, espera 800 ms y pulsa automáticamente `KEYCODE_BUTTON_START` durante 120 ms para saltar la pantalla de título y entrar en el Mundo 1-1.
2. **Guardado de punto exacto (`PUNTO 1-1`)**:
   * El botón `💾 PUNTO 1-1` llama a `retroView.serializeState()` y persiste los bytes en `filesDir/speedrun_smb_1_1.state`. A partir de ese instante, tanto el arranque como **`REINTENTAR`** recargan ese snapshot instantáneamente sin reiniciar la ROM.
3. **HUD en pantalla (`SpeedrunOverlay.kt`)**:
   * **Tarjeta superior izquierda**: cronómetro en tiempo real actualizado cada `30 ms` (`MM:SS.cc`), marca del rey (`00:48.32`) y delta en segundos (`por delante` en verde o `por detrás` en rojo) calculado sobre una duración base estimada de 45 s (`progress = elapsedMs / 45000f`).
   * **Píldora central**: indicador dinámico *"Vas por delante del rey"* / *"Aviso: Vas por detrás del rey"*.
   * **Tarjeta superior derecha**: indicador `1 VIDA` y número de intento actual (persistido por PIN en `insert_coins_speedrun_prefs`).
   * **Barra inferior**: barra de progreso del nivel 1-1 con icono de corona al 75%, botones `Abandonar`, `Pausa`, `🏁 META` (marca la carrera como completada) y `💾 PUNTO 1-1`.
4. **Victoria y Reto a Amigos**:
   * Al completar, `SpeedrunManager.savePersonalBest()` compara y guarda el mejor tiempo en `SharedPreferences` y lo sincroniza con `UserProfileManager` (y Supabase).
   * Permite **Reintentar** (incrementa intento y recarga el save state), **Salir al Menú** o **Retar a un amigo** generando un código aleatorio tipo `SMB1-XXXX` copiable al portapapeles.

---

## 11. Guía Paso a Paso para Reconstruir el Sistema Desde Cero

Si deseas volver a crear este proyecto desde cero en Android Studio o en otro repositorio, debes seguir exactamente estos pasos:

1. **Configuración Gradle y JitPack**:
   * Añade `maven { url = uri("https://jitpack.io") }` en `settings.gradle.kts`.
   * Incluye en `app/build.gradle.kts`: `LibretroDroid:0.13.1`, `ktor-server-cio`, `ktor-server-websockets`, `okhttp`, `commons-compress`, `tukaani-xz`, `zxing:core`, `coil-compose`, `androidx.tv:tv-material` y `tv-foundation`.
2. **Permisos y Manifiesto**:
   * Declara `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`.
   * Añade `<uses-feature android.software.leanback required="false"/>` y `android.hardware.touchscreen required="false"`.
   * Activa `android:usesCleartextTraffic="true"` y `android:largeHeap="true"`, y registra `LEANBACK_LAUNCHER` junto a `LAUNCHER`.
3. **Binarios nativos (`.so`)**:
   * Coloca las librerías compiladas `libfceumm_libretro_android.so`, `libsnes9x_libretro_android.so` y `libpcsx_rearmed_libretro_android.so` en `app/src/main/jniLibs/arm64-v8a/` (para TVs/móviles reales) y `app/src/main/jniLibs/x86_64/` (para emulador de PC). *(Como respaldo, `CoreManager` puede descargarlas de `buildbot.libretro.com` si faltaran).*
4. **Base de datos Supabase (opcional pero recomendada)**:
   * Crea un proyecto Supabase con tabla `games` (campos: `id`, `slug`, `title`, `platform`, `year`, `developer`, `genre`, `description`, `language`, `cover_url`, `rom_url`, `file_size`, `file_format`, `source_url`) y tabla `profiles` (clave `id`, `pin`, `username`, `avatar_emoji`, `avatar_url`, `title`, `level`, `games_played`, `speedrun_record_ms`, `speedrun_attempts`, `updated_at`), además de un bucket público `roms` si hospedas ROMs propias.
   * Mantén una lista fallback local en código (`SUPABASE_INITIAL_GAMES`) para garantizar funcionamiento offline o si las tablas no responden.
5. **Gestor de ROMs (`RomManager`)**:
   * Implementa el pipeline: *scraping HTML/JSON/iframe → candidatos por slug/extensión → descarga OkHttp ignorando respuestas HTML/JSON → inspección de magic bytes (`GZIP`, `7z`, `ZIP`, `PBP`, `CHD`, `ISO`, `BIN+CUE`) → caché en `filesDir/roms` con puntero `.rompath`*.
6. **Servidor de Mandos (`PadServer` + `assets/pad/pad-nes.html` + `InputBridge`)**:
   * Levanta Ktor CIO en `0.0.0.0:8080` sirviendo el HTML multi-touch en `/pad` y el WebSocket en `/ws` para 4 jugadores.
   * Detecta la IP LAN prioritaria (`NetworkUtils`), muestra el QR (`QrCodeHelper`) y conecta los eventos JSON `btn`/`menu` con `GLRetroView.sendKeyEvent` (con swap A↔B y X↔Y para RetroPad) y con `dispatchKeyEvent` cuando estés en los menús.
7. **Interfaz Compose + TV (`HomeScreen`, `LibraryScreen`, `EmulatorScreen`)**:
   * Añade gestión de foco (`focusable()`, `onFocusChanged`, `FocusRequester`) en todos los elementos navegables para que el D-Pad de la TV y el mando móvil funcionen en cada botón y diálogo.
   * Oculta los botones táctiles en pantalla cuando `UiModeManager` / `PackageManager` detecten modo TV.
