# Insert Coins · Versión Navegador (PC y Smart TV)

Versión web independiente alojada en `/web_tv/` (sin modificar la app Android de `/app/` ni las APKs de `/apk/`), con el mismo diseño visual del dashboard original, conexión en tiempo real a tu catálogo de **Supabase**, emulación en navegador con **EmulatorJS** y **mandos móviles por código QR + WebSocket**.

---

## Consolas jugables directamente en el navegador
- **NES** (`fceumm`)
- **Super Nintendo** (`snes9x`)
- **Game Boy / Game Boy Color** (`gambatte`)
- **Game Boy Advance** (`mgba`)
- **Sega Mega Drive / Genesis** (`genesis_plus_gx`)
- **NeoGeo Pocket** (`mednafen_ngp`)

Las consolas pesadas (PS1, PS2, PS3, PS4, PS5, Nintendo 64, PSP, Wii, Switch, Arcade, Dreamcast, etc.) muestran el catálogo y redirigen al aviso de **App Android / Versión Avanzada** para que puedas ofrecer la versión web gratis y derivar las consolas exigentes a la APK nativa.

---

## 1. Probarlo en local (PC / red Wi-Fi de casa)

Requisitos: **Node.js 18 o superior** (opcionalmente `p7zip` si usas ROMs en `.7z`; los `.zip` y ROMs sin comprimir funcionan sin extras).

```bash
cd web_tv
npm install
npm start
```

Abre en el navegador:
- **Televisor / PC:** `http://localhost:3000` (o `http://TU_IP_LOCAL:3000` desde la Smart TV de tu Wi-Fi)
- **PINs de acceso demo:** `11111`, `22222`, `33333` o `12345`
- **Mandos móviles:** pulsa **MANDOS** arriba y escanea el código QR con tu móvil (conectado al mismo Wi-Fi).

---

## 2. Subirlo a tu servidor VPS con HTTPS (Docker + Caddy)

El archivo `docker-compose.yml` levanta la aplicación Node + `p7zip` y **Caddy** como proxy inverso con certificado SSL automático (HTTPS obligatorio para funciones avanzadas de navegador/cámara y WebSockets seguros `wss://`).

1. Apunta tu dominio (ej. `play.tudominio.com`) a la IP pública de tu VPS (`Registro A`).
2. Copia `web_tv/` a tu servidor y crea `.env` a partir de `.env.example` si deseas cambiar `SUPABASE_URL`, `SUPABASE_KEY` o `PORT`.
3. Edita `web_tv/Caddyfile` sustituyendo `:80` por tu dominio real:
   ```caddy
   play.tudominio.com {
       reverse_proxy app:3000
   }
   ```
4. Arranca en segundo plano:
   ```bash
   cd web_tv
   docker compose up -d --build
   ```

---

## Estructura de `/web_tv`

- `server.js` — Servidor Express, API proxy a Supabase (`/api/games`), extractor/caché de ROMs `.zip`/`.7z` (`/api/rom`) y relay WebSocket `/ws` entre la TV y los mandos móviles.
- `public/index.html`, `public/styles.css`, `public/app.js` — Dashboard web 1:1 (Intro PIN + 12 universos, Home, Hub por consola, Retos, Overlay de lanzamiento y visor EmulatorJS).
- `public/pad.html` — Mando virtual táctil (skins NES, SNES y PS1) para el móvil.
- `public/qr.js` — Generador QR SVG offline sin dependencias externas.
- `public/assets/` y `public/fonts/` — Recursos gráficos y tipografías (`Dosis`, `Nunito`, `Press Start 2P`).
