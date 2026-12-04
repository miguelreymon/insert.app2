'use strict';

const fs = require('fs');
const path = require('path');
const http = require('http');
const os = require('os');
const crypto = require('crypto');
const { execFile } = require('child_process');
const express = require('express');
const { WebSocketServer } = require('ws');
const AdmZip = require('adm-zip');

// Load optional .env without extra dependencies
(function loadDotEnv() {
  const envPath = path.join(__dirname, '.env');
  if (!fs.existsSync(envPath)) return;
  const lines = fs.readFileSync(envPath, 'utf8').split(/\r?\n/);
  for (const line of lines) {
    const trimmed = line.trim();
    if (!trimmed || trimmed.startsWith('#')) continue;
    const eq = trimmed.indexOf('=');
    if (eq === -1) continue;
    const key = trimmed.slice(0, eq).trim();
    const val = trimmed.slice(eq + 1).trim().replace(/^["']|["']$/g, '');
    if (key && !(key in process.env)) {
      process.env[key] = val;
    }
  }
})();

const PORT = Number(process.env.PORT || 3000);
const SUPABASE_BASE_URL = (process.env.SUPABASE_URL || 'https://jncqbrijyptefsgljwjx.supabase.co').replace(/\/+$/, '');
const SUPABASE_REST_URL = `${SUPABASE_BASE_URL}/rest/v1`;
const SUPABASE_STORAGE_PUBLIC = `${SUPABASE_BASE_URL}/storage/v1/object/public`;
const SUPABASE_KEY = process.env.SUPABASE_KEY || 'sb_publishable_sDt_KaaLFQwIRcGOTqjHiA_3WIxRQV3';
const ROM_CACHE_DIR = process.env.ROM_CACHE_DIR || path.join(os.tmpdir(), 'insertcoins-rom-cache');
const ROM_CACHE_MAX_FILES = Number(process.env.ROM_CACHE_MAX_FILES || 60);

fs.mkdirSync(ROM_CACHE_DIR, { recursive: true });

const BROWSER_CORES = {
  nes: { core: 'fceumm', padSys: 'nes', label: 'Nintendo NES' },
  snes: { core: 'snes9x', padSys: 'snes', label: 'Super Nintendo' },
  gbc: { core: 'gambatte', padSys: 'nes', label: 'Game Boy / Color' },
  gba: { core: 'mgba', padSys: 'snes', label: 'Game Boy Advance' },
  genesis: { core: 'genesis_plus_gx', padSys: 'snes', label: 'Mega Drive' },
  ngp: { core: 'mednafen_ngp', padSys: 'nes', label: 'NeoGeo Pocket' }
};

const ROM_EXTENSIONS = new Set([
  '.nes', '.fds', '.unif',
  '.smc', '.sfc', '.fig', '.swc',
  '.gb', '.gbc', '.sgb',
  '.gba',
  '.md', '.gen', '.smd', '.bin',
  '.ngp', '.ngc',
  '.rom'
]);

function normalizeKey(raw = '') {
  return raw
    .toLowerCase()
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^a-z0-9]/g, '');
}

function mapSystem(emulatorRaw = '') {
  const up = String(emulatorRaw || '').trim().toUpperCase();
  if (['NES', 'NINTENDO NES', 'FC', 'FAMICOM'].includes(up)) return { system: 'Nintendo NES', key: 'nes' };
  if (['SNES', 'SUPER NINTENDO', 'SFC', 'SUPER FAMICOM'].includes(up)) return { system: 'Super Nintendo', key: 'snes' };
  if (['PSP', 'PLAYSTATION PORTABLE', 'SONY PSP', 'PPSSPP'].includes(up)) return { system: 'PSP', key: 'psp' };
  if (['DREAMCAST', 'SEGA DREAMCAST', 'DC', 'FLYCAST'].includes(up)) return { system: 'Dreamcast', key: 'dreamcast' };
  if (['PS', 'PS1', 'PSX', 'PLAYSTATION', 'PLAYSTATION 1'].includes(up)) return { system: 'PlayStation 1', key: 'psx' };
  if (['N64', 'NINTENDO 64'].includes(up)) return { system: 'Nintendo 64', key: 'n64' };
  if (['ARCADE', 'MAME', 'FBNEO', 'NEO GEO', 'NEOGEO'].includes(up)) return { system: 'Arcade', key: 'arcade' };
  if (['NGP', 'NEOGEO POCKET', 'NEO GEO POCKET', 'NEOGEO POCKET COLOR'].includes(up)) return { system: 'NeoGeo Pocket', key: 'ngp' };
  if (['VIRTUAL BOY', 'VB', 'VIRTUAL_BOY', 'VBOY'].includes(up)) return { system: 'Virtual Boy', key: 'vb' };
  if (['GBA', 'GAME BOY ADVANCE'].includes(up)) return { system: 'Game Boy Advance', key: 'gba' };
  if (['GB', 'GBC', 'GAME BOY', 'GAME BOY COLOR'].includes(up)) return { system: 'Game Boy', key: 'gbc' };
  if (['MD', 'MEGADRIVE', 'MEGA DRIVE', 'GENESIS', 'SEGA'].includes(up)) return { system: 'Mega Drive', key: 'genesis' };

  const norm = normalizeKey(emulatorRaw);
  const byNorm = {
    nes: 'nes', nintendones: 'nes', famicom: 'nes',
    snes: 'snes', supernintendo: 'snes', supernes: 'snes', superfamicom: 'snes',
    n64: 'n64', nintendo64: 'n64',
    gba: 'gba', gameboyadvance: 'gba',
    gb: 'gbc', gbc: 'gbc', gameboy: 'gbc', gameboycolor: 'gbc',
    md: 'genesis', megadrive: 'genesis', genesis: 'genesis', segagenesis: 'genesis', segamegadrive: 'genesis',
    ngp: 'ngp', neogeopocket: 'ngp', neogeopocketcolor: 'ngp',
    psx: 'psx', ps1: 'psx', playstation: 'psx', playstation1: 'psx',
    ps2: 'ps2', playstation2: 'ps2',
    ps3: 'ps3', ps4: 'ps4', ps5: 'ps5',
    psp: 'psp', psvita: 'psvita', vita: 'psvita',
    dreamcast: 'dreamcast', dc: 'dreamcast',
    gc: 'gc', gamecube: 'gc', ds: 'ds', '3ds': '3ds', wii: 'wii', wiiu: 'wiiu', switch: 'switch',
    xbox360: 'xbox-360', xboxone: 'xbox-one'
  };
  const key = byNorm[norm] || (norm.includes('arcade') || norm.includes('mame') || norm.includes('fbneo') ? 'arcade' : norm || 'nes');
  return { system: emulatorRaw || 'Nintendo NES', key };
}

function buildStorageCandidates(storagePath) {
  const clean = String(storagePath || '').trim().replace(/^\/+/, '').replace(/ /g, '%20');
  if (!clean) return [];
  if (/^https?:\/\//i.test(clean)) return [clean];
  const out = [
    `${SUPABASE_STORAGE_PUBLIC}/${clean}`,
    `${SUPABASE_BASE_URL}/storage/v1/object/${clean}`
  ];
  if (!clean.toLowerCase().startsWith('games/')) out.push(`${SUPABASE_STORAGE_PUBLIC}/games/${clean}`);
  if (!clean.toLowerCase().startsWith('roms/')) out.push(`${SUPABASE_STORAGE_PUBLIC}/roms/${clean}`);
  return [...new Set(out)];
}

function cleanStr(val, fallback = '') {
  if (val === null || val === undefined) return fallback;
  const s = String(val).trim();
  return (!s || s.toLowerCase() === 'null') ? fallback : s;
}

function formatByteSize(bytes) {
  if (!bytes || bytes <= 0) return 'Desconocido';
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${bytes} B`;
}

let cachedCatalog = { ts: 0, games: [], connected: null, error: null };

async function fetchCatalogFromSupabase(force = false) {
  const now = Date.now();
  if (!force && cachedCatalog.games.length > 0 && now - cachedCatalog.ts < 5 * 60 * 1000) {
    return cachedCatalog;
  }

  try {
    const pageSize = 1000;
    let offset = 0;
    const allRows = [];

    while (true) {
      const resp = await fetch(`${SUPABASE_REST_URL}/games?select=*`, {
        headers: {
          apikey: SUPABASE_KEY,
          Authorization: `Bearer ${SUPABASE_KEY}`,
          Accept: 'application/json',
          Range: `${offset}-${offset + pageSize - 1}`
        },
        signal: AbortSignal.timeout(15000)
      });

      if (!resp.ok) {
        if (offset === 0) throw new Error(`HTTP ${resp.status}`);
        break;
      }

      const arr = await resp.json();
      if (!Array.isArray(arr) || arr.length === 0) break;
      allRows.push(...arr);
      if (arr.length < pageSize) break;
      offset += pageSize;
    }

    const games = allRows.map((obj, idx) => {
      const id = cleanStr(obj.id, String(idx));
      const slug = cleanStr(obj.slug, id);
      const title = cleanStr(obj.title, slug || 'Sin título');
      const emulatorRaw = cleanStr(obj.emulator) || cleanStr(obj.platform);
      const { system, key: consoleKey } = mapSystem(emulatorRaw);
      const year = cleanStr(obj.year);
      const developer = cleanStr(obj.developer) || cleanStr(obj.publisher);
      const genre = cleanStr(obj.genre, 'Retro');
      const language = cleanStr(obj.language);

      let description = cleanStr(obj.description);
      if (!description && Array.isArray(obj.long_description)) {
        description = obj.long_description.map(x => cleanStr(x)).filter(Boolean).join('\n\n');
      }

      const imageUrlRaw = cleanStr(obj.image_url) || cleanStr(obj.cover_url);
      const storageCoverPath = cleanStr(obj.storage_cover_path);
      const coverUrl = imageUrlRaw || buildStorageCandidates(storageCoverPath)[0] || '';

      const romUrlRaw = cleanStr(obj.rom_url);
      const storageRomPath = cleanStr(obj.storage_rom_path);
      const storageRomSize = Number(obj.storage_rom_size || 0);
      const variantUrls = Array.isArray(obj.rom_variants)
        ? obj.rom_variants
            .map(v => cleanStr(v?.url) || cleanStr(v?.rom_url) || buildStorageCandidates(v?.storage_rom_path)[0] || '')
            .filter(Boolean)
        : [];

      const romCandidates = [
        ...buildStorageCandidates(storageRomPath),
        ...(romUrlRaw ? [romUrlRaw] : []),
        ...variantUrls
      ].filter((v, i, a) => v && a.indexOf(v) === i);

      const rawFileSize = cleanStr(obj.file_size);
      const fileSize = (rawFileSize && rawFileSize !== 'Desconocido' && rawFileSize !== 'Original')
        ? rawFileSize
        : (storageRomSize > 0 ? formatByteSize(storageRomSize) : 'Desconocido');

      const browserInfo = BROWSER_CORES[consoleKey] || null;

      return {
        id,
        slug,
        title,
        system,
        consoleKey,
        year,
        developer,
        genre,
        language,
        fileSize,
        description,
        coverUrl,
        romUrl: romCandidates[0] || '',
        romCandidates,
        webPlayable: Boolean(browserInfo && romCandidates.length > 0),
        ejsCore: browserInfo ? browserInfo.core : null,
        padSys: browserInfo ? browserInfo.padSys : 'snes'
      };
    });

    cachedCatalog = { ts: now, games, connected: true, error: null };
  } catch (err) {
    cachedCatalog = {
      ts: now,
      games: cachedCatalog.games,
      connected: cachedCatalog.games.length > 0 ? true : false,
      error: err.message || 'Error conectando a Supabase'
    };
  }
  return cachedCatalog;
}

function isSafeExternalUrl(rawUrl) {
  let u;
  try {
    u = new URL(rawUrl);
  } catch {
    return false;
  }
  if (u.protocol !== 'http:' && u.protocol !== 'https:') return false;
  const host = u.hostname.toLowerCase();
  if (
    host === 'localhost' ||
    host === '0.0.0.0' ||
    host === '::1' ||
    host.endsWith('.local') ||
    /^127\./.test(host) ||
    /^10\./.test(host) ||
    /^192\.168\./.test(host) ||
    /^169\.254\./.test(host) ||
    /^172\.(1[6-9]|2\d|3[01])\./.test(host)
  ) {
    return false;
  }
  return true;
}

function buildFetchHeaders(targetUrl) {
  const headers = {
    'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36',
    Accept: '*/*'
  };
  const low = targetUrl.toLowerCase();
  if (low.includes('romsgames.net')) {
    headers.Referer = 'https://www.romsgames.net/';
    headers.Origin = 'https://www.romsgames.net';
  } else if (low.includes('supabase.co')) {
    headers.apikey = SUPABASE_KEY;
    headers.Authorization = `Bearer ${SUPABASE_KEY}`;
  }
  return headers;
}

function find7zBinary() {
  const candidates = ['7z', '7za', '7zz'];
  return new Promise(resolve => {
    let idx = 0;
    const next = () => {
      if (idx >= candidates.length) return resolve(null);
      const bin = candidates[idx++];
      execFile(bin, ['--help'], { timeout: 2000 }, err => {
        if (!err || (err.code !== 'ENOENT')) resolve(bin);
        else next();
      });
    };
    next();
  });
}

function pickBestRomFile(dir, expectedExt = '') {
  const files = [];
  const walk = cur => {
    for (const entry of fs.readdirSync(cur, { withFileTypes: true })) {
      const full = path.join(cur, entry.name);
      if (entry.isDirectory()) walk(full);
      else if (entry.isFile()) files.push(full);
    }
  };
  walk(dir);
  if (!files.length) return null;

  const exp = expectedExt ? `.${expectedExt.replace(/^\./, '').toLowerCase()}` : '';
  const scored = files.map(f => {
    const ext = path.extname(f).toLowerCase();
    const stat = fs.statSync(f);
    let score = 0;
    if (exp && ext === exp) score += 100;
    if (ROM_EXTENSIONS.has(ext)) score += 50;
    if (/readme|\.txt$|\.nfo$|\.diz$|\.png$|\.jpg$/i.test(f)) score -= 100;
    return { f, score, size: stat.size };
  });
  scored.sort((a, b) => (b.score - a.score) || (b.size - a.size));
  return scored[0]?.f || null;
}

function pruneRomCache() {
  try {
    const entries = fs.readdirSync(ROM_CACHE_DIR)
      .map(name => {
        const p = path.join(ROM_CACHE_DIR, name);
        const st = fs.statSync(p);
        return { p, mtime: st.mtimeMs, isFile: st.isFile() };
      })
      .filter(x => x.isFile)
      .sort((a, b) => b.mtime - a.mtime);

    for (let i = ROM_CACHE_MAX_FILES; i < entries.length; i++) {
      fs.unlinkSync(entries[i].p);
    }
  } catch {}
}

function getPreferredExtForConsole(consoleKey) {
  switch (consoleKey) {
    case 'nes': return '.nes';
    case 'snes': return '.sfc';
    case 'gbc': return '.gbc';
    case 'gba': return '.gba';
    case 'genesis': return '.md';
    case 'ngp': return '.ngc';
    default: return '.rom';
  }
}

async function resolveAndCacheRom(candidates, consoleKey) {
  const keyHash = crypto.createHash('sha1').update(`${consoleKey}:${candidates.join('|')}`).digest('hex');
  const existing = fs.readdirSync(ROM_CACHE_DIR).find(f => f.startsWith(`${keyHash}.`));
  if (existing) {
    const full = path.join(ROM_CACHE_DIR, existing);
    fs.utimesSync(full, new Date(), new Date());
    return full;
  }

  let downloadedBuf = null;
  let downloadedUrl = '';
  let lastError = 'No se pudo descargar la ROM';

  for (const url of candidates) {
    if (!isSafeExternalUrl(url)) {
      lastError = 'URL de ROM no permitida';
      continue;
    }
    try {
      const resp = await fetch(url, {
        headers: buildFetchHeaders(url),
        redirect: 'follow',
        signal: AbortSignal.timeout(45000)
      });
      if (!resp.ok) {
        lastError = `HTTP ${resp.status}`;
        continue;
      }
      const arrBuf = await resp.arrayBuffer();
      if (arrBuf.byteLength < 64) {
        lastError = 'Archivo ROM vacío o inválido';
        continue;
      }
      const headText = Buffer.from(arrBuf.slice(0, 256)).toString('utf8').toLowerCase();
      if (headText.includes('<!doctype html') || headText.includes('<html')) {
        lastError = 'El origen devolvió HTML en lugar de la ROM';
        continue;
      }
      downloadedBuf = Buffer.from(arrBuf);
      downloadedUrl = url;
      break;
    } catch (err) {
      lastError = err.message || 'Error de red';
    }
  }

  if (!downloadedBuf) {
    throw new Error(lastError);
  }

  const isZip = downloadedBuf.length >= 4 && downloadedBuf[0] === 0x50 && downloadedBuf[1] === 0x4b && downloadedBuf[2] === 0x03 && downloadedBuf[3] === 0x04;
  const is7z = downloadedBuf.length >= 6 && downloadedBuf[0] === 0x37 && downloadedBuf[1] === 0x7a && downloadedBuf[2] === 0xbc && downloadedBuf[3] === 0xaf;

  let finalBuf = downloadedBuf;
  let finalExt = path.extname(downloadedUrl.split('?')[0]).toLowerCase();
  if (!finalExt || finalExt === '.zip' || finalExt === '.7z') {
    finalExt = getPreferredExtForConsole(consoleKey);
  }

  if (isZip) {
    const tempDir = fs.mkdtempSync(path.join(os.tmpdir(), 'ic-zip-'));
    try {
      const zip = new AdmZip(downloadedBuf);
      zip.extractAllTo(tempDir, true);
      const picked = pickBestRomFile(tempDir, finalExt);
      if (!picked) throw new Error('El archivo ZIP no contiene ninguna ROM válida');
      finalBuf = fs.readFileSync(picked);
      finalExt = path.extname(picked).toLowerCase() || finalExt;
    } finally {
      fs.rmSync(tempDir, { recursive: true, force: true });
    }
  } else if (is7z) {
    const bin = await find7zBinary();
    if (!bin) {
      throw new Error('La ROM está en .7z y falta p7zip en el servidor (usa Docker o instala p7zip)');
    }
    const tempDir = fs.mkdtempSync(path.join(os.tmpdir(), 'ic-7z-'));
    const archivePath = path.join(tempDir, 'rom.7z');
    try {
      fs.writeFileSync(archivePath, downloadedBuf);
      await new Promise((resolve, reject) => {
        execFile(bin, ['x', '-y', `-o${tempDir}`, archivePath], { timeout: 30000 }, (err) => {
          if (err) reject(err);
          else resolve();
        });
      });
      fs.unlinkSync(archivePath);
      const picked = pickBestRomFile(tempDir, finalExt);
      if (!picked) throw new Error('El archivo 7z no contiene ninguna ROM válida');
      finalBuf = fs.readFileSync(picked);
      finalExt = path.extname(picked).toLowerCase() || finalExt;
    } finally {
      fs.rmSync(tempDir, { recursive: true, force: true });
    }
  }

  const outFile = path.join(ROM_CACHE_DIR, `${keyHash}${finalExt}`);
  fs.writeFileSync(outFile, finalBuf);
  pruneRomCache();
  return outFile;
}

function getLanIps() {
  const nets = os.networkInterfaces();
  const out = [];
  for (const name of Object.keys(nets)) {
    for (const net of nets[name] || []) {
      if (net.family === 'IPv4' && !net.internal) {
        out.push({ iface: name, ip: net.address });
      }
    }
  }
  return out;
}

const app = express();
app.disable('x-powered-by');
app.use(express.json({ limit: '256kb' }));

app.use('/assets', express.static(path.join(__dirname, 'public/assets'), { maxAge: '7d' }));
app.use('/fonts', express.static(path.join(__dirname, 'public/fonts'), { maxAge: '30d' }));
app.use(express.static(path.join(__dirname, 'public'), { maxAge: '1h' }));

app.get('/pad', (_req, res) => {
  res.sendFile(path.join(__dirname, 'public/pad.html'));
});

app.get('/api/health', (_req, res) => {
  res.json({ ok: true, uptime: Math.round(process.uptime()) });
});

app.get('/api/config', async (_req, res) => {
  const cat = await fetchCatalogFromSupabase(false);
  res.json({
    port: PORT,
    lanIps: getLanIps(),
    playableConsoles: Object.keys(BROWSER_CORES),
    supabaseConnected: cat.connected,
    gamesCount: cat.games.length
  });
});

app.get('/api/games', async (req, res) => {
  const force = req.query.refresh === '1';
  const cat = await fetchCatalogFromSupabase(force);
  res.json({
    connected: cat.connected,
    error: cat.error,
    count: cat.games.length,
    games: cat.games
  });
});

app.get('/api/rom', async (req, res) => {
  try {
    const consoleKey = String(req.query.system || 'nes').toLowerCase();
    const rawUrls = req.query.urls
      ? JSON.parse(String(req.query.urls))
      : (req.query.url ? [String(req.query.url)] : []);

    if (!Array.isArray(rawUrls) || rawUrls.length === 0) {
      return res.status(400).json({ error: 'Falta la URL de la ROM' });
    }

    const romPath = await resolveAndCacheRom(rawUrls, consoleKey);
    res.setHeader('Content-Type', 'application/octet-stream');
    res.setHeader('Content-Disposition', `inline; filename="${path.basename(romPath)}"`);
    res.setHeader('Cache-Control', 'public, max-age=86400');
    fs.createReadStream(romPath).pipe(res);
  } catch (err) {
    res.status(502).json({ error: err.message || 'No se pudo cargar la ROM' });
  }
});

// ================= WebSocket Relay for TV <-> Mobile Pads =================
const server = http.createServer(app);
const wss = new WebSocketServer({ server, path: '/ws' });

/**
 * rooms: Map<roomCode, { tv: Set<WebSocket>, pads: Map<string, { ws, cid, player, sys, manual }>, sys: string }>
 */
const rooms = new Map();

function getOrCreateRoom(code) {
  const clean = String(code || '').trim().toUpperCase().replace(/[^A-Z0-9]/g, '').slice(0, 10);
  if (!clean) return null;
  if (!rooms.has(clean)) {
    rooms.set(clean, { code: clean, tv: new Set(), pads: new Map(), sys: 'snes' });
  }
  return rooms.get(clean);
}

function nextFreePlayer(room) {
  const used = new Set([...room.pads.values()].map(p => p.player));
  for (let p = 1; p <= 4; p++) {
    if (!used.has(p)) return p;
  }
  return 0;
}

function broadcastToTvs(room, payload) {
  const msg = JSON.stringify(payload);
  for (const tvWs of room.tv) {
    if (tvWs.readyState === 1) tvWs.send(msg);
  }
}

function sendToPad(ws, payload) {
  if (ws && ws.readyState === 1) ws.send(JSON.stringify(payload));
}

function notifyTvPlayers(room) {
  const players = [...room.pads.values()].map(p => ({ player: p.player, cid: p.cid, sys: p.sys }));
  broadcastToTvs(room, { t: 'players', room: room.code, players });
}

wss.on('connection', (ws) => {
  ws._role = null;
  ws._room = null;
  ws._cid = null;

  ws.on('message', (raw) => {
    let m;
    try {
      m = JSON.parse(raw.toString('utf8'));
    } catch {
      return;
    }
    if (!m || !m.t) return;

    if (m.t === 'tv_join') {
      const room = getOrCreateRoom(m.room);
      if (!room) return;
      if (ws._room && ws._room !== room) ws._room.tv.delete(ws);
      ws._role = 'tv';
      ws._room = room;
      if (m.sys) room.sys = m.sys;
      room.tv.add(ws);
      notifyTvPlayers(room);
      for (const p of room.pads.values()) {
        sendToPad(p.ws, { t: 'skin', cid: p.cid, sys: room.sys });
      }
      return;
    }

    if (m.t === 'tv_sys' && ws._room) {
      ws._room.sys = m.sys || ws._room.sys;
      for (const p of ws._room.pads.values()) {
        sendToPad(p.ws, { t: 'skin', cid: p.cid, sys: ws._room.sys });
      }
      return;
    }

    if (m.t === 'tv_cam' && ws._room) {
      for (const p of ws._room.pads.values()) {
        sendToPad(p.ws, { t: 'cam', cid: p.cid, on: !!m.on });
      }
      return;
    }

    if (m.t === 'join') {
      const room = getOrCreateRoom(m.room);
      if (!room) return;
      const cid = String(m.cid || crypto.randomUUID());
      ws._role = 'pad';
      ws._room = room;
      ws._cid = cid;

      let existing = room.pads.get(cid);
      let player = existing ? existing.player : nextFreePlayer(room);
      if (!player) {
        sendToPad(ws, { t: 'bye', cid, reason: 'Sala completa (máx 4 mandos)' });
        return;
      }
      room.pads.set(cid, {
        ws,
        cid,
        player,
        sys: m.sys || room.sys,
        manual: !!m.manual
      });
      sendToPad(ws, {
        t: 'hello',
        cid,
        player,
        sys: room.sys,
        cam: false
      });
      notifyTvPlayers(room);
      return;
    }

    const room = ws._room;
    if (!room) return;

    if (m.t === 'leave' && ws._role === 'pad' && ws._cid) {
      room.pads.delete(ws._cid);
      notifyTvPlayers(room);
      return;
    }

    if (ws._role === 'pad') {
      const pad = room.pads.get(ws._cid);
      if (!pad) return;
      broadcastToTvs(room, { ...m, player: pad.player, cid: pad.cid });
    }
  });

  ws.on('close', () => {
    const room = ws._room;
    if (!room) return;
    if (ws._role === 'tv') {
      room.tv.delete(ws);
    } else if (ws._role === 'pad' && ws._cid) {
      const cur = room.pads.get(ws._cid);
      if (cur && cur.ws === ws) {
        room.pads.delete(ws._cid);
        notifyTvPlayers(room);
      }
    }
    if (room.tv.size === 0 && room.pads.size === 0) {
      rooms.delete(room.code);
    }
  });
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`Insert Coins Web TV listo en http://0.0.0.0:${PORT}`);
});
