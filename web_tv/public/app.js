'use strict';

(function () {
  const SUPABASE_BASE_URL = 'https://jncqbrijyptefsgljwjx.supabase.co';
  const SUPABASE_REST_URL = `${SUPABASE_BASE_URL}/rest/v1`;
  const SUPABASE_STORAGE_PUBLIC = `${SUPABASE_BASE_URL}/storage/v1/object/public`;
  const SUPABASE_KEY = 'sb_publishable_sDt_KaaLFQwIRcGOTqjHiA_3WIxRQV3';

  const BROWSER_CORES = {
    nes: { core: 'fceumm', padSys: 'nes', label: 'Nintendo NES' },
    snes: { core: 'snes9x', padSys: 'snes', label: 'Super Nintendo' },
    gbc: { core: 'gambatte', padSys: 'nes', label: 'Game Boy / Color' },
    gba: { core: 'mgba', padSys: 'snes', label: 'Game Boy Advance' },
    genesis: { core: 'genesis_plus_gx', padSys: 'snes', label: 'Mega Drive' },
    ngp: { core: 'mednafen_ngp', padSys: 'nes', label: 'NeoGeo Pocket' }
  };

  const DEFAULT_PROFILES = {
    '11111': { pin: '11111', username: 'PixelGamer_11111', avatarEmoji: '👾', title: 'Maestro Retro 8-Bits', level: 42 },
    '22222': { pin: '22222', username: 'SpeedRunner_22222', avatarEmoji: '⚡', title: 'Especialista en Retos', level: 28 },
    '33333': { pin: '33333', username: 'ArcadeKing_33333', avatarEmoji: '🕹️', title: 'Campeón de Torneos', level: 35 },
    '12345': { pin: '12345', username: 'Invitado', avatarEmoji: '🎮', title: 'Jugador Retro', level: 10 }
  };

  const UNIVERSES = [
    { name: 'Mario', subtitle: 'Castillo Peach', avatarKey: 'mario', c1: '#1F5FC4', c2: '#0C2552' },
    { name: 'Zelda', subtitle: 'Hyrule', avatarKey: 'zelda', c1: '#1C9B66', c2: '#0B4A36' },
    { name: 'Pokémon', subtitle: 'Kanto', avatarKey: 'poke', c1: '#6B5A1C', c2: '#2E2A14' },
    { name: 'Animal Crossing', subtitle: 'Cafetería', avatarKey: 'ac', c1: '#169660', c2: '#0B3F30' },
    { name: 'Donkey Kong', subtitle: 'Isla DK', avatarKey: 'dk', c1: '#7A3F1C', c2: '#3A1C12' },
    { name: 'Kirby', subtitle: 'Dream Land', avatarKey: 'kirby', c1: '#8A2F6A', c2: '#3F1636' },
    { name: 'Metroid', subtitle: 'Tallon IV', avatarKey: 'metroid', c1: '#8A3A1C', c2: '#3A1A10' },
    { name: 'Splatoon', subtitle: 'Inkópolis', avatarKey: 'splat', c1: '#4C2B9A', c2: '#1E1248' },
    { name: 'Star Fox', subtitle: 'Corneria', avatarKey: 'fox', c1: '#164E9E', c2: '#0A2150' },
    { name: 'Xenoblade', subtitle: 'Aionios', avatarKey: 'xeno', c1: '#2A2A6A', c2: '#14143A' },
    { name: 'Sonic', subtitle: 'Green Hill', avatarKey: 'sonic', c1: '#1456B0', c2: '#0A2650' },
    { name: 'PlayStation', subtitle: 'Especial', avatarKey: 'ps', c1: '#1F4A9A', c2: '#0A1F4E' }
  ];

  const CAROUSEL_CONSOLES = [
    { label: 'NES', iconKey: 'nes', consoleKey: 'nes' },
    { label: 'Super Nintendo', iconKey: 'snes', consoleKey: 'snes' },
    { label: 'Nintendo 64', iconKey: 'n64', consoleKey: 'n64' },
    { label: 'Game Boy', iconKey: 'gb', consoleKey: 'gbc' },
    { label: 'PS1', iconKey: 'psx', consoleKey: 'psx' },
    { label: 'PS2', iconKey: 'ps2', consoleKey: 'ps2' },
    { label: 'Arcade', iconKey: 'arcade', consoleKey: 'arcade' },
    { label: 'Switch', iconKey: 'sw1', consoleKey: 'switch' },
    { label: 'Nintendo DS', iconKey: 'ds', consoleKey: 'ds' },
    { label: '3DS', iconKey: '3ds', consoleKey: '3ds' },
    { label: 'Wii', iconKey: 'wii', consoleKey: 'wii' },
    { label: 'Wii U', iconKey: 'wiiu', consoleKey: 'wiiu' },
    { label: 'Game Boy Advance', iconKey: 'gba', consoleKey: 'gba' },
    { label: 'GameCube', iconKey: 'gc', consoleKey: 'gc' },
    { label: 'PSP', iconKey: 'psp', consoleKey: 'psp' },
    { label: 'PS Vita', iconKey: 'vita', consoleKey: 'psvita' },
    { label: 'PS3', iconKey: 'ps3', consoleKey: 'ps3' },
    { label: 'PS4', iconKey: 'ps4', consoleKey: 'ps4' },
    { label: 'PS5', iconKey: 'ps5', consoleKey: 'ps5' },
    { label: 'Xbox 360', iconKey: 'x360', consoleKey: 'xbox-360' },
    { label: 'Xbox One', iconKey: 'xone', consoleKey: 'xbox-one' },
    { label: 'Dreamcast', iconKey: 'dc', consoleKey: 'dreamcast' },
    { label: 'Mega Drive', iconKey: 'md', consoleKey: 'genesis' }
  ];

  const GLOBAL_CHALLENGES = [
    { imgKey: 'mario', title: 'Any% · Mundo 1', kind: 'Speedrun', meta: '2:14 · Nico', big: '2d 4h', small: '1.284 jugadores' },
    { imgKey: 'kirby', title: 'Aguanta 10 oleadas', kind: 'Survival', meta: 'Mejor 9 · Lucía', big: '5d', small: '612 jugadores' },
    { imgKey: 'sonic', title: 'Green Hill · Zona 1', kind: 'Time attack', meta: '0:41 · Dani', big: '12h', small: '894 jugadores' }
  ];

  const FRIENDS_CHALLENGES = [
    { imgKey: 'zelda', title: 'Boss Rush sin daño', kind: '1 vs 1', meta: 'Dani te ha retado', big: 'Aceptar', small: 'termina en 3d' },
    { imgKey: 'dk', title: 'Barriles · puntos', kind: 'Arcade', meta: 'Tú 12k · Lucía 16k', big: '−3.500', small: 'para superarla' },
    { imgKey: 'metroid', title: 'Tallon IV · 100%', kind: 'Speedrun', meta: 'Tú 19:40 · Nico 18:02', big: '+1:38', small: 'de diferencia' }
  ];

  const RES_ASSET_MAP = {
    'res:arcade': '/assets/res/arcade.jpg',
    'res:arcade_disc': '/assets/res/arcade_disc.jpg',
    'res:arcade_fighter': '/assets/res/arcade_fighter.jpg',
    'res:arcade_hero': '/assets/res/arcade_hero.jpg',
    'res:arcade_metal': '/assets/res/arcade_metal.jpg',
    'res:arcade_poster': '/assets/res/arcade_poster.png'
  };

  const $ = (sel) => document.querySelector(sel);
  const $$ = (sel) => Array.from(document.querySelectorAll(sel));

  const state = {
    pinCode: '',
    profile: null,
    universe: UNIVERSES[0],
    themeDark: localStorage.getItem('ic_dark') === '1',
    palette: Number(localStorage.getItem('ic_palette') || 3),
    dashboardData: null,
    consolesByKey: new Map(),
    games: [],
    supabaseConnected: null,
    filterMode: 'playable',
    searchQuery: '',
    visibleLimit: 24,
    currentConsoleKey: null,
    selectedGame: null,
    roomCode: '',
    padSys: 'snes',
    players: new Map() // cid -> { cid, player, sys, manual }
  };

  function resolveAssetUrl(raw) {
    if (!raw) return '';
    if (RES_ASSET_MAP[raw]) return RES_ASSET_MAP[raw];
    if (/^https?:\/\//i.test(raw)) return raw;
    return `/assets/${raw.replace(/^\/+/, '')}`;
  }

  function cleanStr(val, fallback = '') {
    if (val === null || val === undefined) return fallback;
    const s = String(val).trim();
    return !s || s.toLowerCase() === 'null' ? fallback : s;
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
    if (['GBA', 'GAME BOY ADVANCE'].includes(up)) return { system: 'Game Boy Advance', key: 'gba' };
    if (['GB', 'GBC', 'GAME BOY', 'GAME BOY COLOR'].includes(up)) return { system: 'Game Boy', key: 'gbc' };
    if (['MEGADRIVE', 'MEGA DRIVE', 'GENESIS', 'SEGA GENESIS', 'SEGA MEGA DRIVE', 'MD'].includes(up)) return { system: 'Mega Drive', key: 'genesis' };
    if (['NDS', 'DS', 'NINTENDO DS'].includes(up)) return { system: 'Nintendo DS', key: 'ds' };
    if (['3DS', 'NINTENDO 3DS'].includes(up)) return { system: 'Nintendo 3DS', key: '3ds' };
    if (['GC', 'GAMECUBE', 'NINTENDO GAMECUBE'].includes(up)) return { system: 'GameCube', key: 'gc' };
    if (['WII', 'NINTENDO WII'].includes(up)) return { system: 'Wii', key: 'wii' };
    if (['WII U', 'WIIU'].includes(up)) return { system: 'Wii U', key: 'wiiu' };
    if (['SWITCH', 'NINTENDO SWITCH'].includes(up)) return { system: 'Nintendo Switch', key: 'switch' };
    if (['PS2', 'PLAYSTATION 2'].includes(up)) return { system: 'PlayStation 2', key: 'ps2' };
    if (['PS3', 'PLAYSTATION 3'].includes(up)) return { system: 'PlayStation 3', key: 'ps3' };
    if (['PS4', 'PLAYSTATION 4'].includes(up)) return { system: 'PlayStation 4', key: 'ps4' };
    if (['PS5', 'PLAYSTATION 5'].includes(up)) return { system: 'PlayStation 5', key: 'ps5' };
    if (['PSVITA', 'PS VITA', 'VITA'].includes(up)) return { system: 'PS Vita', key: 'psvita' };
    if (['XBOX 360', 'X360'].includes(up)) return { system: 'Xbox 360', key: 'xbox-360' };
    if (['XBOX ONE', 'XONE'].includes(up)) return { system: 'Xbox One', key: 'xbox-one' };
    return { system: emulatorRaw || 'Retro', key: (emulatorRaw || 'retro').toLowerCase() };
  }

  function buildStorageCandidates(storagePath = '') {
    const clean = cleanStr(storagePath).replace(/^\/+/, '').replace(/ /g, '%20');
    if (!clean) return [];
    if (/^https?:\/\//i.test(clean)) return [clean];
    const out = [`${SUPABASE_STORAGE_PUBLIC}/${clean}`];
    if (!/^games\//i.test(clean)) out.push(`${SUPABASE_STORAGE_PUBLIC}/games/${clean}`);
    if (!/^roms\//i.test(clean)) out.push(`${SUPABASE_STORAGE_PUBLIC}/roms/${clean}`);
    return [...new Set(out)];
  }

  function formatByteSize(bytes) {
    if (!bytes || bytes <= 0) return 'Desconocido';
    if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
    if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${bytes} B`;
  }

  // ==================== THEME & PROFILE ====================
  function applyTheme() {
    document.body.classList.toggle('theme-dark', state.themeDark);
    document.body.classList.toggle('theme-light', !state.themeDark);
    for (let i = 0; i < 4; i++) {
      document.body.classList.toggle(`palette-${i}`, state.palette === i);
    }
    localStorage.setItem('ic_dark', state.themeDark ? '1' : '0');
    localStorage.setItem('ic_palette', String(state.palette));

    $('#toggleLightBtn')?.classList.toggle('active', !state.themeDark);
    $('#toggleDarkBtn')?.classList.toggle('active', state.themeDark);
    $$('.palette-dot').forEach((dot) => {
      dot.classList.toggle('active', Number(dot.dataset.pal) === state.palette);
    });
  }

  function renderProfileUI() {
    const p = state.profile || DEFAULT_PROFILES['12345'];
    $('#topAvatar').textContent = p.avatarEmoji || '👾';
    $('#topUsername').textContent = p.username || 'Jugador';
    $('#pmAvatar').textContent = p.avatarEmoji || '👾';
    $('#pmName').textContent = p.username || 'Jugador';
    $('#pmMeta').textContent = `PIN ${p.pin} · ${p.title || 'Jugador Retro'} · Nivel ${p.level || 1}`;

    const u = state.universe || UNIVERSES[0];
    $('#heroUniverseBadge').textContent = `UNIVERSO ${u.name.toUpperCase()}`;
    $('#heroTitle').textContent = `Hola, ${p.username}`;
    $('#heroAvatarImg').src = `/assets/i2/a_${u.avatarKey}.webp`;
  }

  // ==================== INTRO (PIN + UNIVERSES) ====================
  function renderPinDots(isError = false) {
    const dots = $$('#pinDots .dot');
    dots.forEach((d, idx) => d.classList.toggle('filled', idx < state.pinCode.length));
    const wrap = $('#pinDots');
    if (isError) {
      wrap.classList.remove('err');
      void wrap.offsetWidth;
      wrap.classList.add('err');
    }
  }

  async function submitPin(pin) {
    const baseProfile = DEFAULT_PROFILES[pin];
    if (!baseProfile) {
      $('#pinFeedback').className = 'pin-feedback';
      $('#pinFeedback').textContent = 'PIN incorrecto. Usa 11111, 22222, 33333 o 12345.';
      renderPinDots(true);
      setTimeout(() => {
        state.pinCode = '';
        renderPinDots(false);
      }, 450);
      return;
    }

    $('#pinFeedback').className = 'pin-feedback ok';
    $('#pinFeedback').textContent = `✓ Bienvenido, ${baseProfile.username}`;
    state.profile = { ...baseProfile };
    localStorage.setItem('ic_pin', pin);

    // Sync optional profile metadata from Supabase without blocking entry
    fetch(`${SUPABASE_REST_URL}/profiles?pin=eq.${encodeURIComponent(pin)}&select=*`, {
      headers: { apikey: SUPABASE_KEY, Authorization: `Bearer ${SUPABASE_KEY}` }
    })
      .then((r) => (r.ok ? r.json() : []))
      .then((rows) => {
        if (Array.isArray(rows) && rows[0]) {
          state.profile = {
            ...state.profile,
            username: cleanStr(rows[0].username, state.profile.username),
            avatarEmoji: cleanStr(rows[0].avatar_emoji, state.profile.avatarEmoji),
            title: cleanStr(rows[0].title, state.profile.title),
            level: Number(rows[0].level || state.profile.level)
          };
          renderProfileUI();
        }
      })
      .catch(() => {});

    setTimeout(() => {
      $('#pinStep').classList.add('hidden');
      $('#universeStep').classList.remove('hidden');
    }, 260);
  }

  function handlePinKey(key) {
    if (key === 'clear') {
      state.pinCode = '';
      $('#pinFeedback').textContent = '';
      renderPinDots();
      return;
    }
    if (key === 'back') {
      state.pinCode = state.pinCode.slice(0, -1);
      $('#pinFeedback').textContent = '';
      renderPinDots();
      return;
    }
    if (/^\d$/.test(key) && state.pinCode.length < 5) {
      state.pinCode += key;
      $('#pinFeedback').textContent = '';
      renderPinDots();
      if (state.pinCode.length === 5) submitPin(state.pinCode);
    }
  }

  function renderUniverses() {
    const grid = $('#universeGrid');
    grid.innerHTML = UNIVERSES.map((u, idx) => `
      <button class="uni-btn" data-uni="${idx}" style="background:linear-gradient(135deg,${u.c1},${u.c2})">
        <img src="/assets/i2/a_${u.avatarKey}.webp" alt="${u.name}">
        <div>
          <strong>${u.name}</strong>
          <span>${u.subtitle}</span>
        </div>
      </button>
    `).join('');

    grid.querySelectorAll('.uni-btn').forEach((btn) => {
      btn.onclick = () => {
        state.universe = UNIVERSES[Number(btn.dataset.uni)] || UNIVERSES[0];
        localStorage.setItem('ic_universe', state.universe.name);
        enterDashboard();
      };
    });
  }

  function enterDashboard() {
    $('#introScreen').classList.add('hidden');
    $('#mainShell').classList.remove('hidden');
    renderProfileUI();
    showView('home');
    ensureRoomStarted();
  }

  // ==================== SUPABASE DATA ====================
  async function loadDashboardData() {
    try {
      const resp = await fetch('/assets/dashboard_data.json');
      if (!resp.ok) return;
      const data = await resp.json();
      state.dashboardData = data;
      for (const c of data.consoles || []) {
        state.consolesByKey.set(c.k, c);
      }
    } catch (e) {
      console.warn('No se pudo cargar dashboard_data.json', e);
    }
  }

  async function loadGamesFromSupabase() {
    const badge = $('#supabaseStatusBadge');
    const txt = $('#supabaseStatusText');
    badge.className = 'status-badge connecting';
    txt.textContent = 'CARGANDO SUPABASE…';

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
          }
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

      state.games = allRows.map((obj, idx) => {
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
          description = obj.long_description.map((x) => cleanStr(x)).filter(Boolean).join('\n\n');
        }

        const imageUrlRaw = cleanStr(obj.image_url) || cleanStr(obj.cover_url);
        const storageCoverPath = cleanStr(obj.storage_cover_path);
        const coverUrl = imageUrlRaw || buildStorageCandidates(storageCoverPath)[0] || '';

        const romUrlRaw = cleanStr(obj.rom_url);
        const storageRomPath = cleanStr(obj.storage_rom_path);
        const storageRomSize = Number(obj.storage_rom_size || 0);
        const variantUrls = Array.isArray(obj.rom_variants)
          ? obj.rom_variants
              .map((v) => cleanStr(v?.url) || cleanStr(v?.rom_url) || buildStorageCandidates(v?.storage_rom_path)[0] || '')
              .filter(Boolean)
          : [];

        const romCandidates = [
          ...buildStorageCandidates(storageRomPath),
          ...(romUrlRaw ? [romUrlRaw] : []),
          ...variantUrls
        ].filter((v, i, a) => v && a.indexOf(v) === i);

        const rawFileSize = cleanStr(obj.file_size);
        const fileSize = rawFileSize && rawFileSize !== 'Desconocido' && rawFileSize !== 'Original'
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

      state.supabaseConnected = true;
      badge.className = 'status-badge ok';
      txt.textContent = `● SUPABASE (${state.games.length})`;
    } catch (err) {
      console.error('Supabase error:', err);
      state.supabaseConnected = false;
      badge.className = 'status-badge err';
      txt.textContent = '⚠ SIN SUPABASE';
    }

    renderHomeCatalog();
    if (state.currentConsoleKey) {
      renderConsoleHub(state.currentConsoleKey);
    }
  }

  // ==================== VIEWS ====================
  function showView(viewName) {
    $('#homeView').classList.toggle('hidden', viewName !== 'home');
    $('#consoleView').classList.toggle('hidden', viewName !== 'console');
    $('#challengesView').classList.toggle('hidden', viewName !== 'challenges');
    $('#btnNavHome').classList.toggle('active', viewName === 'home');
    $('#btnNavChallenges').classList.toggle('active', viewName === 'challenges');
    if (viewName === 'challenges') renderChallenges();
  }

  function renderCarousel() {
    const el = $('#consoleCarousel');
    el.innerHTML = CAROUSEL_CONSOLES.map((c) => {
      const isWeb = Boolean(BROWSER_CORES[c.consoleKey]);
      const iconPath = c.iconKey === 'arcade'
        ? '/assets/res/arcade.jpg'
        : `/assets/img/${c.iconKey}.webp`;
      return `
        <button class="console-tile ${isWeb ? 'playable' : ''}" data-console="${c.consoleKey}">
          <span class="tile-badge">${isWeb ? 'WEB' : 'APK'}</span>
          <img src="${iconPath}" alt="${c.label}" loading="lazy">
          <strong>${c.label}</strong>
        </button>
      `;
    }).join('');

    el.querySelectorAll('.console-tile').forEach((tile) => {
      tile.onclick = () => openConsoleHub(tile.dataset.console);
    });
  }

  function gameCardHtml(g, idx) {
    const isWeb = Boolean(g.webPlayable);
    const meta = [g.system, g.year, g.fileSize !== 'Desconocido' ? g.fileSize : ''].filter(Boolean).join(' · ');
    return `
      <button class="game-card" data-game-id="${g.id}" data-game-idx="${idx}">
        <div class="game-cover-wrap">
          <div class="game-cover-fallback">${escapeHtml(g.title)}</div>
          ${g.coverUrl ? `<img src="${escapeHtml(g.coverUrl)}" alt="${escapeHtml(g.title)}" loading="lazy" decoding="async" onerror="this.remove()">` : ''}
          <span class="game-pill ${isWeb ? 'web' : ''}">${isWeb ? '▶ WEB' : '📺 APK'}</span>
        </div>
        <div class="game-card-body">
          <h3>${escapeHtml(g.title)}</h3>
          <p>${escapeHtml(meta)}</p>
        </div>
      </button>
    `;
  }

  function renderPaginatedGrid(grid, list, rerenderFn) {
    const shown = list.slice(0, state.visibleLimit);
    const remaining = list.length - shown.length;
    grid.innerHTML = shown.map((g, i) => gameCardHtml(g, i)).join('') + (remaining > 0
      ? `<div class="load-more-wrap"><button class="secondary-btn load-more-btn">Mostrar más juegos (${remaining} restantes)</button></div>`
      : '');
    bindGameCards(grid, shown);
    const moreBtn = grid.querySelector('.load-more-btn');
    if (moreBtn) {
      moreBtn.onclick = () => {
        state.visibleLimit += 24;
        rerenderFn();
      };
    }
  }

  function renderHomeCatalog() {
    const q = state.searchQuery.trim().toLowerCase();
    let list = state.games;
    if (state.filterMode === 'playable' && !q) {
      list = list.filter((g) => g.webPlayable);
    }
    if (q) {
      list = list.filter((g) =>
        g.title.toLowerCase().includes(q) ||
        g.system.toLowerCase().includes(q) ||
        g.genre.toLowerCase().includes(q)
      );
    }

    const titleEl = $('#catalogTitle');
    titleEl.textContent = q
      ? `Resultados para "${state.searchQuery}"`
      : (state.filterMode === 'playable' ? 'Juegos jugables en navegador' : 'Todo el catálogo Supabase');
    $('#catalogCount').textContent = `${list.length} ${list.length === 1 ? 'juego' : 'juegos'}`;

    const grid = $('#gamesGrid');
    if (list.length === 0) {
      grid.innerHTML = `
        <div class="empty-box">
          ${state.supabaseConnected === false
            ? 'No se pudo conectar con Supabase. Pulsa el indicador superior para reintentar.'
            : 'No hay juegos que coincidan con el filtro actual.'}
        </div>
      `;
      return;
    }

    renderPaginatedGrid(grid, list, renderHomeCatalog);
  }

  function bindGameCards(container, list) {
    container.querySelectorAll('.game-card').forEach((card) => {
      card.onclick = () => {
        const g = list.find((item) => item.id === card.dataset.gameId) || list[Number(card.dataset.gameIdx)];
        if (g) openGameModal(g);
      };
    });
  }

  function openConsoleHub(consoleKey) {
    state.currentConsoleKey = consoleKey;
    state.visibleLimit = 24;
    showView('console');
    renderConsoleHub(consoleKey);
  }

  function renderConsoleHub(consoleKey) {
    const meta = state.consolesByKey.get(consoleKey);
    const isWeb = Boolean(BROWSER_CORES[consoleKey]);
    const fallbackLabel = CAROUSEL_CONSOLES.find((c) => c.consoleKey === consoleKey)?.label || consoleKey.toUpperCase();

    const header = $('#consoleHubHeader');
    const bgStyle = meta?.bg
      ? meta.bg
      : (meta?.s?.length >= 2 ? `linear-gradient(135deg, ${meta.s[0]}, ${meta.s[1]})` : 'linear-gradient(135deg, #1f3a8a, #0f172a)');
    header.style.background = bgStyle;

    $('#hubBadge').textContent = isWeb ? 'JUGABLE EN NAVEGADOR' : 'DISPONIBLE EN APP ANDROID TV';
    $('#hubTitle').textContent = meta?.n || fallbackLabel;
    $('#hubTagline').textContent = meta?.tg || 'Catálogo conectado en tiempo real con Supabase.';
    $('#hubStats').innerHTML = [
      meta?.mk ? `<span>${meta.mk}</span>` : '',
      meta?.y ? `<span>Año ${meta.y}</span>` : '',
      meta?.sz ? `<span>Colección ${meta.sz}</span>` : ''
    ].join('');

    const charEl = $('#hubCharImg');
    const charSrc = resolveAssetUrl(meta?.c_asset || meta?.c || '');
    if (charSrc) {
      charEl.src = charSrc;
      charEl.style.display = 'block';
    } else {
      charEl.style.display = 'none';
    }

    const consoleGames = state.games.filter((g) => g.consoleKey === consoleKey);
    $('#hubGamesCount').textContent = `${consoleGames.length} juegos en Supabase`;

    const grid = $('#hubGamesGrid');
    if (consoleGames.length > 0) {
      renderPaginatedGrid(grid, consoleGames, () => renderConsoleHub(consoleKey));
      return;
    }

    // Fallback to featured games from dashboard_data.json when console has 0 Supabase rows
    const topGames = meta?.G || [];
    if (topGames.length > 0) {
      grid.innerHTML = topGames.map((tg) => {
        const cov = resolveAssetUrl(tg.i_asset || tg.i || '');
        return `
          <button class="game-card" data-top-title="${escapeHtml(tg.t)}">
            <div class="game-cover-wrap">
              <div class="game-cover-fallback">${escapeHtml(tg.t)}</div>
              ${cov ? `<img src="${escapeHtml(cov)}" alt="${escapeHtml(tg.t)}" loading="lazy" onerror="this.remove()">` : ''}
              <span class="game-pill">📺 APK</span>
            </div>
            <div class="game-card-body">
              <h3>${escapeHtml(tg.t)}</h3>
              <p>${escapeHtml([tg.y, tg.g].filter(Boolean).join(' · '))}</p>
            </div>
          </button>
        `;
      }).join('');
      grid.querySelectorAll('.game-card').forEach((card) => {
        card.onclick = () => openApkNotice(meta?.n || fallbackLabel, card.dataset.topTitle);
      });
    } else {
      grid.innerHTML = `<div class="empty-box">No hay juegos registrados todavía en Supabase para ${escapeHtml(meta?.n || fallbackLabel)}.</div>`;
    }
  }

  function renderChallenges() {
    const renderList = (items) => items.map((c) => `
      <div class="challenge-card">
        <img src="/assets/i2/a_${c.imgKey}.webp" alt="${c.title}">
        <div>
          <span class="hero-tag">${c.kind}</span>
          <strong>${c.title}</strong>
          <small>${c.meta}</small>
        </div>
        <div class="ch-right">
          <b>${c.big}</b>
          <small>${c.small}</small>
        </div>
      </div>
    `).join('');

    $('#globalChallengesGrid').innerHTML = renderList(GLOBAL_CHALLENGES);
    $('#friendsChallengesGrid').innerHTML = renderList(FRIENDS_CHALLENGES);
  }

  // ==================== GAME LAUNCH & EMULATORJS ====================
  function openGameModal(game) {
    state.selectedGame = game;
    if (!game.webPlayable) {
      openApkNotice(game.system, game.title);
      return;
    }

    state.padSys = game.padSys || 'snes';
    broadcastPadSkin(state.padSys);

    $('#gmSystemBadge').textContent = game.system.toUpperCase();
    $('#gmTitle').textContent = game.title;
    $('#gmCover').src = game.coverUrl || '/assets/img/logo.webp';
    $('#gmSub').textContent = [game.developer, game.year, game.genre, game.fileSize].filter(Boolean).join(' · ');
    $('#gmDesc').textContent = game.description || 'Listo para jugar directamente en tu navegador con teclado o mando móvil QR.';
    $('#gmStatusMsg').classList.add('hidden');
    $('#gmStatusMsg').classList.remove('err');
    $('#gmDetailBody').classList.remove('hidden');
    $('#gmPlayerBody').classList.add('hidden');
    $('#ejsFrame').srcdoc = '';
    $('#gameModal').classList.remove('hidden');
  }

  function openApkNotice(systemName, gameTitle) {
    $('#apkModalText').innerHTML = `<strong>${escapeHtml(gameTitle || systemName)}</strong> (${escapeHtml(systemName)}) utiliza emulación nativa de alto rendimiento disponible en la app <strong>Insert Coins para Android / Android TV</strong>. En el navegador web puedes jugar directamente NES, Super Nintendo, Game Boy / Color, GBA, Mega Drive y NeoGeo Pocket.`;
    $('#apkModal').classList.remove('hidden');
  }

  async function probeRomUrl(url, headers) {
    const opts = { method: 'HEAD' };
    if (headers) opts.headers = headers;
    const resp = await fetch(url, opts);
    if (!resp.ok) {
      if (resp.status === 413) {
        throw new Error('La ROM supera el límite de 4.5 MB del proxy Vercel. Habilita CORS en Supabase para cargarla directo.');
      }
      throw new Error(`HTTP ${resp.status}`);
    }
    const ct = (resp.headers.get('content-type') || '').toLowerCase();
    if (ct.includes('text/html') || ct.includes('application/json')) {
      throw new Error('La URL devolvió HTML/JSON en lugar de una ROM binaria.');
    }
    return url;
  }

  async function resolvePlayableRomUrl(game) {
    const candidates = game.romCandidates && game.romCandidates.length ? game.romCandidates : [game.romUrl];
    const sysKey = encodeURIComponent(game.consoleKey || 'nes');
    let lastError = 'No se encontró ninguna URL de ROM válida.';

    for (const candidate of candidates) {
      if (!candidate) continue;
      const is7z = /\.7z($|\?)/i.test(candidate);
      const isZip = /\.zip($|\?)/i.test(candidate);
      const proxyUrl = `/api/rom?url=${encodeURIComponent(candidate)}&system=${sysKey}`;

      // Si es .zip o .7z, intentamos primero el endpoint /api/rom (en servidor local Node descomprime .zip y .7z; en Vercel descomprime .zip)
      if (isZip || is7z) {
        try {
          return await probeRomUrl(proxyUrl);
        } catch (zipErr) {
          if (is7z) {
            lastError = zipErr?.message || 'La ROM está comprimida en .7z. Súbela en .zip o sin comprimir.';
            continue;
          }
          lastError = zipErr?.message || lastError;
        }
      }

      // Intento directo (zero-RAM HEAD check; si hay CORS funciona con cualquier tamaño)
      try {
        const isPublicSupabase = candidate.includes('/storage/v1/object/public/');
        const headers = (!isPublicSupabase && candidate.includes('supabase.co'))
          ? { apikey: SUPABASE_KEY, Authorization: `Bearer ${SUPABASE_KEY}` }
          : undefined;
        return await probeRomUrl(candidate, headers);
      } catch (directErr) {
        lastError = directErr?.message || 'Bloqueo CORS';
      }

      // Fallback automático por proxy (/api/rom) mismo origen
      try {
        return await probeRomUrl(proxyUrl);
      } catch (proxyErr) {
        lastError = `Error al verificar ROM (${proxyErr?.message || lastError})`;
      }
    }

    throw new Error(lastError);
  }

  async function launchSelectedGame() {
    const game = state.selectedGame;
    if (!game) return;
    const status = $('#gmStatusMsg');
    const playBtn = $('#gmPlayBtn');

    playBtn.disabled = true;
    playBtn.textContent = '⏳ PREPARANDO JUEGO…';
    status.className = 'gm-status';
    status.textContent = 'Verificando ROM y liberando memoria del navegador…';
    status.classList.remove('hidden');

    try {
      const romUrl = await resolvePlayableRomUrl(game);
      const roomCode = state.roomCode || generateRoomCode();
      const cfg = {
        title: game.title,
        core: game.ejsCore || 'fceumm',
        consoleKey: game.consoleKey || 'nes',
        romUrl,
        padSys: game.padSys || 'snes',
        roomCode
      };

      try {
        sessionStorage.setItem('ic_play_cfg', JSON.stringify(cfg));
      } catch (_e) {}

      const qs = new URLSearchParams({
        room: cfg.roomCode,
        core: cfg.core,
        ck: cfg.consoleKey,
        sys: cfg.padSys,
        title: cfg.title,
        rom: cfg.romUrl
      });
      window.location.href = `/play?${qs.toString()}`;
    } catch (err) {
      status.className = 'gm-status err';
      status.textContent = `⚠ ${err.message}`;
      status.classList.remove('hidden');
      playBtn.disabled = false;
      playBtn.textContent = '▶ JUGAR EN NAVEGADOR';
    }
  }

  function closeModal(id) {
    $(`#${id}`)?.classList.add('hidden');
  }

  // ==================== SUPABASE REALTIME GAMEPADS ====================
  let rtWs = null;
  let rtConnected = false;
  let rtRef = 1;
  let rtHbTimer = null;
  let rtReconnectTimer = null;

  function generateRoomCode() {
    const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
    let out = '';
    for (let i = 0; i < 6; i++) out += chars[Math.floor(Math.random() * chars.length)];
    return out;
  }

  function getPadUrl() {
    return `${location.origin}/pad?room=${encodeURIComponent(state.roomCode)}&sys=${encodeURIComponent(state.padSys)}`;
  }

  function updatePadsModalUI() {
    $('#roomCodeLabel').textContent = state.roomCode || '------';
    const url = getPadUrl();
    $('#padUrlInput').value = url;
    if (window.InsertCoinsQR) {
      $('#qrSvgWrap').innerHTML = window.InsertCoinsQR.renderSvg(url, { margin: 2 });
    }

    const rtDot = $('#rtDot');
    const rtLabel = $('#rtStatusLabel');
    if (rtConnected) {
      rtDot.className = 'status-dot ok';
      rtLabel.textContent = `Conectado a Supabase Realtime (Sala ${state.roomCode})`;
    } else {
      rtDot.className = 'status-dot';
      rtLabel.textContent = 'Conectando a Supabase Realtime…';
    }

    const activePlayers = [...state.players.values()];
    const countBadge = $('#padsCountBadge');
    countBadge.textContent = String(activePlayers.length);
    countBadge.classList.toggle('hidden', activePlayers.length === 0);

    const slotsHtml = [1, 2, 3, 4].map((pNum) => {
      const found = activePlayers.find((p) => p.player === pNum);
      return `<div class="player-slot ${found ? 'on' : ''}">
        ${found ? `🟢 Jugador ${pNum} (${found.sys.toUpperCase()})` : `⚪ Jugador ${pNum} · Libre`}
      </div>`;
    }).join('');
    $('#playersList').innerHTML = slotsHtml;
  }

  function sendPadBroadcast(payload) {
    if (!rtWs || rtWs.readyState !== 1 || !rtConnected || !state.roomCode) return;
    rtWs.send(JSON.stringify({
      topic: `realtime:pad:${state.roomCode}`,
      event: 'broadcast',
      payload: { type: 'broadcast', event: 'pad_event', payload },
      ref: String(rtRef++)
    }));
  }

  function broadcastPadSkin(sys) {
    state.padSys = sys;
    for (const p of state.players.values()) {
      if (!p.manual) {
        sendPadBroadcast({ t: 'skin', cid: p.cid, sys });
      }
    }
    if (!$('#padsModal').classList.contains('hidden')) {
      updatePadsModalUI();
    }
  }

  function nextFreePlayer() {
    const used = new Set([...state.players.values()].map((p) => p.player));
    for (let i = 1; i <= 4; i++) {
      if (!used.has(i)) return i;
    }
    return 0;
  }

  function handlePadEvent(m) {
    if (!m || !m.t) return;
    const cid = m.cid;

    if ((m.t === 'join' || (m.t === 'ping' && !state.players.has(cid))) && cid) {
      const existing = state.players.get(cid);
      const player = existing ? existing.player : nextFreePlayer();
      if (!player) {
        sendPadBroadcast({ t: 'bye', cid, reason: 'Sala completa (máx 4 mandos)' });
        return;
      }
      state.players.set(cid, {
        cid,
        player,
        sys: m.sys || state.padSys,
        manual: Boolean(m.manual)
      });
      sendPadBroadcast({ t: 'hello', cid, player, sys: state.padSys, cam: false });
      updatePadsModalUI();
      return;
    }

    if (m.t === 'leave' && cid) {
      state.players.delete(cid);
      updatePadsModalUI();
    }
  }

  function connectRealtimeRoom(roomCode) {
    if (rtReconnectTimer) clearTimeout(rtReconnectTimer);
    if (rtHbTimer) clearInterval(rtHbTimer);
    if (rtWs) {
      try { rtWs.close(); } catch (_e) {}
      rtWs = null;
    }

    rtConnected = false;
    state.roomCode = roomCode;
    try { sessionStorage.setItem('ic_room_code', roomCode); } catch (_e) {}
    state.players.clear();
    updatePadsModalUI();

    const wsBase = SUPABASE_BASE_URL.replace(/^https:\/\//i, 'wss://');
    const url = `${wsBase}/realtime/v1/websocket?apikey=${encodeURIComponent(SUPABASE_KEY)}&vsn=1.0.0`;
    const sock = new WebSocket(url);
    rtWs = sock;
    const topic = `realtime:pad:${roomCode}`;

    sock.onopen = () => {
      if (rtWs !== sock) return;
      sock.send(JSON.stringify({
        topic,
        event: 'phx_join',
        payload: { config: { broadcast: { self: false, ack: false } } },
        ref: String(rtRef++)
      }));
      rtHbTimer = setInterval(() => {
        if (sock.readyState === 1) {
          sock.send(JSON.stringify({ topic: 'phoenix', event: 'heartbeat', payload: {}, ref: `hb_${rtRef++}` }));
        }
      }, 20000);
    };

    sock.onmessage = (e) => {
      if (rtWs !== sock) return;
      let msg;
      try { msg = JSON.parse(e.data); } catch (_err) { return; }
      if (msg.event === 'phx_reply' && msg.topic === topic && msg.payload?.status === 'ok') {
        rtConnected = true;
        sendPadBroadcast({ t: 'tv_ping' });
        updatePadsModalUI();
      } else if (msg.event === 'broadcast' && msg.payload?.event === 'pad_event') {
        handlePadEvent(msg.payload.payload);
      }
    };

    sock.onclose = () => {
      if (rtWs !== sock) return;
      rtConnected = false;
      if (rtHbTimer) clearInterval(rtHbTimer);
      updatePadsModalUI();
      rtReconnectTimer = setTimeout(() => {
        if (state.roomCode === roomCode) connectRealtimeRoom(roomCode);
      }, 2500);
    };
  }

  function ensureRoomStarted() {
    if (!state.roomCode) {
      let savedRoom = '';
      try { savedRoom = sessionStorage.getItem('ic_room_code') || ''; } catch (_e) {}
      connectRealtimeRoom(savedRoom || generateRoomCode());
    }
  }

  function escapeHtml(str) {
    return String(str || '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  // ==================== EVENTS & INIT ====================
  function bindEvents() {
    $$('.key-btn').forEach((btn) => {
      btn.onclick = () => handlePinKey(btn.dataset.key);
    });
    $$('[data-quick-pin]').forEach((btn) => {
      btn.onclick = () => {
        state.pinCode = btn.dataset.quickPin;
        renderPinDots();
        submitPin(state.pinCode);
      };
    });
    document.addEventListener('keydown', (e) => {
      if (!$('#introScreen').classList.contains('hidden') && !$('#pinStep').classList.contains('hidden')) {
        if (/^\d$/.test(e.key)) handlePinKey(e.key);
        else if (e.key === 'Backspace') handlePinKey('back');
        else if (e.key === 'Escape') handlePinKey('clear');
      } else if (e.key === 'Escape') {
        ['padsModal', 'profileModal', 'apkModal', 'gameModal'].forEach((id) => {
          if (!$(`#${id}`).classList.contains('hidden')) closeModal(id);
        });
      }
    });

    $('#backToPinBtn').onclick = () => {
      state.pinCode = '';
      renderPinDots();
      $('#universeStep').classList.add('hidden');
      $('#pinStep').classList.remove('hidden');
    };

    $('#brandHomeBtn').onclick = () => showView('home');
    $('#btnNavHome').onclick = () => showView('home');
    $('#btnNavChallenges').onclick = () => showView('challenges');
    $('#consoleBackBtn').onclick = () => {
      state.currentConsoleKey = null;
      showView('home');
    };
    $('#challengesBackBtn').onclick = () => showView('home');

    $('#supabaseStatusBadge').onclick = () => loadGamesFromSupabase();

    let searchTimer = null;
    $('#searchInput').addEventListener('input', (e) => {
      const val = e.target.value;
      clearTimeout(searchTimer);
      searchTimer = setTimeout(() => {
        state.searchQuery = val;
        state.visibleLimit = 24;
        showView('home');
        renderHomeCatalog();
      }, 180);
    });

    $$('.filter-chip').forEach((chip) => {
      chip.onclick = () => {
        $$('.filter-chip').forEach((c) => c.classList.remove('active'));
        chip.classList.add('active');
        state.filterMode = chip.dataset.filter;
        state.visibleLimit = 24;
        renderHomeCatalog();
      };
    });

    $('#heroPlayBtn').onclick = () => {
      $('#catalogSection').scrollIntoView({ behavior: 'smooth' });
    };
    $('#heroPadsBtn').onclick = () => {
      updatePadsModalUI();
      $('#padsModal').classList.remove('hidden');
    };
    $('#btnOpenPads').onclick = () => {
      updatePadsModalUI();
      $('#padsModal').classList.remove('hidden');
    };
    $('#gmPadsBtn').onclick = () => {
      updatePadsModalUI();
      $('#padsModal').classList.remove('hidden');
    };
    $('#playerPadsBtn').onclick = () => {
      updatePadsModalUI();
      $('#padsModal').classList.remove('hidden');
    };

    $('#regenRoomBtn').onclick = () => connectRealtimeRoom(generateRoomCode());
    $('#copyPadUrlBtn').onclick = async () => {
      const inp = $('#padUrlInput');
      try {
        await navigator.clipboard.writeText(inp.value);
        $('#copyPadUrlBtn').textContent = '✓ Copiado';
        setTimeout(() => { $('#copyPadUrlBtn').textContent = 'Copiar'; }, 1600);
      } catch (_e) {
        inp.select();
        document.execCommand('copy');
      }
    };

    $('#gmPlayBtn').onclick = () => launchSelectedGame();

    $('#btnProfile').onclick = () => $('#profileModal').classList.remove('hidden');
    $('#toggleLightBtn').onclick = () => { state.themeDark = false; applyTheme(); };
    $('#toggleDarkBtn').onclick = () => { state.themeDark = true; applyTheme(); };
    $$('.palette-dot').forEach((dot) => {
      dot.onclick = () => { state.palette = Number(dot.dataset.pal); applyTheme(); };
    });
    $('#changePinBtn').onclick = () => {
      closeModal('profileModal');
      $('#mainShell').classList.add('hidden');
      $('#introScreen').classList.remove('hidden');
      $('#universeStep').classList.add('hidden');
      $('#pinStep').classList.remove('hidden');
      state.pinCode = '';
      renderPinDots();
    };

    $$('[data-close]').forEach((btn) => {
      btn.onclick = () => closeModal(btn.dataset.close);
    });
    $$('.modal-backdrop').forEach((bd) => {
      bd.addEventListener('click', (e) => {
        if (e.target === bd) closeModal(bd.id);
      });
    });
  }

  async function init() {
    applyTheme();
    renderUniverses();
    renderCarousel();
    bindEvents();

    const savedPin = localStorage.getItem('ic_pin');
    const savedUni = localStorage.getItem('ic_universe');
    if (savedPin && DEFAULT_PROFILES[savedPin]) {
      state.profile = { ...DEFAULT_PROFILES[savedPin] };
      if (savedUni) {
        const found = UNIVERSES.find((u) => u.name === savedUni);
        if (found) state.universe = found;
      }
      enterDashboard();
    }

    await loadDashboardData();
    if (state.currentConsoleKey) renderConsoleHub(state.currentConsoleKey);
    await loadGamesFromSupabase();
  }

  init();
})();
