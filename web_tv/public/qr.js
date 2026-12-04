/* Offline pure-JS QR Code (Byte mode, ECC Level L) -> SVG generator */
(function (global) {
  'use strict';

  const EXP = new Uint8Array(512);
  const LOG = new Uint8Array(256);
  let v = 1;
  for (let i = 0; i < 255; i++) {
    EXP[i] = v;
    LOG[v] = i;
    v <<= 1;
    if (v & 256) v ^= 0x11d;
  }
  for (let i = 255; i < 512; i++) EXP[i] = EXP[i - 255];

  function gfMul(a, b) {
    if (a === 0 || b === 0) return 0;
    return EXP[LOG[a] + LOG[b]];
  }

  function rsGenerator(degree) {
    let poly = [1];
    for (let i = 0; i < degree; i++) {
      const next = new Array(poly.length + 1).fill(0);
      const factor = EXP[i];
      for (let j = 0; j < poly.length; j++) {
        next[j] ^= poly[j];
        next[j + 1] ^= gfMul(poly[j], factor);
      }
      poly = next;
    }
    return poly;
  }

  function rsCompute(data, ecLen) {
    const gen = rsGenerator(ecLen);
    const res = new Uint8Array(data.length + ecLen);
    res.set(data);
    for (let i = 0; i < data.length; i++) {
      const coef = res[i];
      if (coef !== 0) {
        for (let j = 0; j < gen.length; j++) {
          res[i + j] ^= gfMul(gen[j], coef);
        }
      }
    }
    return res.slice(data.length);
  }

  // Version tables (1..10, ECC-L): [totalDataCodewords, ecPerBlock, blocksG1, dataG1, blocksG2, dataG2, alignCoords]
  const VERSIONS = {
    1:  [19,  7,  1, 19, 0,  0, []],
    2:  [34,  10, 1, 34, 0,  0, [6, 18]],
    3:  [55,  15, 1, 55, 0,  0, [6, 22]],
    4:  [80,  20, 1, 80, 0,  0, [6, 26]],
    5:  [108, 26, 1, 108, 0, 0, [6, 30]],
    6:  [136, 18, 2, 68, 0,  0, [6, 34]],
    7:  [156, 20, 2, 78, 0,  0, [6, 22, 38]],
    8:  [194, 24, 2, 97, 0,  0, [6, 24, 42]],
    9:  [232, 30, 2, 116, 0, 0, [6, 26, 46]],
    10: [274, 18, 2, 68, 2, 69, [6, 28, 50]]
  };

  function chooseVersion(byteLen) {
    for (let ver = 1; ver <= 10; ver++) {
      const capBits = VERSIONS[ver][0] * 8;
      const countBits = ver < 10 ? 8 : 16;
      if (4 + countBits + byteLen * 8 <= capBits) return ver;
    }
    throw new Error('URL demasiado larga para QR');
  }

  function encodeData(bytes, ver) {
    const [totalData, ecPerBlock, b1, d1, b2, d2] = VERSIONS[ver];
    const bits = [];
    const pushBits = (val, len) => {
      for (let i = len - 1; i >= 0; i--) bits.push((val >> i) & 1);
    };

    pushBits(0b0100, 4); // Byte mode
    pushBits(bytes.length, ver < 10 ? 8 : 16);
    for (const b of bytes) pushBits(b, 8);

    const maxBits = totalData * 8;
    const termLen = Math.min(4, maxBits - bits.length);
    pushBits(0, termLen);
    while (bits.length % 8 !== 0) bits.push(0);

    const codewords = [];
    for (let i = 0; i < bits.length; i += 8) {
      let cw = 0;
      for (let j = 0; j < 8; j++) cw = (cw << 1) | bits[i + j];
      codewords.push(cw);
    }
    const pads = [0xec, 0x11];
    let p = 0;
    while (codewords.length < totalData) {
      codewords.push(pads[p++ % 2]);
    }

    const dataBlocks = [];
    const ecBlocks = [];
    let offset = 0;
    for (let i = 0; i < b1; i++) {
      const blk = Uint8Array.from(codewords.slice(offset, offset + d1));
      offset += d1;
      dataBlocks.push(blk);
      ecBlocks.push(rsCompute(blk, ecPerBlock));
    }
    for (let i = 0; i < b2; i++) {
      const blk = Uint8Array.from(codewords.slice(offset, offset + d2));
      offset += d2;
      dataBlocks.push(blk);
      ecBlocks.push(rsCompute(blk, ecPerBlock));
    }

    const out = [];
    const maxD = Math.max(d1, d2);
    for (let i = 0; i < maxD; i++) {
      for (const blk of dataBlocks) if (i < blk.length) out.push(blk[i]);
    }
    for (let i = 0; i < ecPerBlock; i++) {
      for (const ec of ecBlocks) out.push(ec[i]);
    }
    return out;
  }

  function makeMatrix(ver) {
    const size = ver * 4 + 17;
    const mat = Array.from({ length: size }, () => new Int8Array(size).fill(-1));
    const fixed = Array.from({ length: size }, () => new Uint8Array(size));

    const setMod = (r, c, val, isFixed = true) => {
      if (r < 0 || c < 0 || r >= size || c >= size) return;
      mat[r][c] = val ? 1 : 0;
      if (isFixed) fixed[r][c] = 1;
    };

    const placeFinder = (tr, tc) => {
      for (let dr = -1; dr <= 7; dr++) {
        for (let dc = -1; dc <= 7; dc++) {
          const r = tr + dr, c = tc + dc;
          if (r < 0 || c < 0 || r >= size || c >= size) continue;
          const inOuter = dr >= 0 && dr <= 6 && dc >= 0 && dc <= 6;
          const border = dr === 0 || dr === 6 || dc === 0 || dc === 6;
          const inner = dr >= 2 && dr <= 4 && dc >= 2 && dc <= 4;
          setMod(r, c, inOuter && (border || inner));
        }
      }
    };

    placeFinder(0, 0);
    placeFinder(0, size - 7);
    placeFinder(size - 7, 0);

    for (let i = 8; i < size - 8; i++) {
      setMod(6, i, i % 2 === 0);
      setMod(i, 6, i % 2 === 0);
    }

    const align = VERSIONS[ver][6];
    for (const r of align) {
      for (const c of align) {
        if (fixed[r][c]) continue;
        for (let dr = -2; dr <= 2; dr++) {
          for (let dc = -2; dc <= 2; dc++) {
            const on = Math.max(Math.abs(dr), Math.abs(dc)) !== 1;
            setMod(r + dr, c + dc, on);
          }
        }
      }
    }

    // Reserve format info + dark module
    for (let i = 0; i < 9; i++) {
      if (i !== 6) {
        fixed[8][i] = 1;
        fixed[i][8] = 1;
      }
    }
    for (let i = 0; i < 8; i++) {
      fixed[8][size - 1 - i] = 1;
      fixed[size - 1 - i][8] = 1;
    }
    setMod(size - 8, 8, 1);

    // Reserve version info for ver >= 7
    if (ver >= 7) {
      let rem = ver;
      for (let i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1f25);
      const vbits = (ver << 12) | rem;
      for (let i = 0; i < 18; i++) {
        const bit = (vbits >>> i) & 1;
        const a = Math.floor(i / 3);
        const b = size - 11 + (i % 3);
        setMod(a, b, bit);
        setMod(b, a, bit);
      }
    }

    return { size, mat, fixed };
  }

  function applyDataAndMask(ver, codewords) {
    const { size, mat, fixed } = makeMatrix(ver);
    const bits = [];
    for (const cw of codewords) {
      for (let i = 7; i >= 0; i--) bits.push((cw >> i) & 1);
    }

    let bitIdx = 0;
    let up = true;
    for (let right = size - 1; right >= 1; right -= 2) {
      if (right === 6) right = 5;
      for (let step = 0; step < size; step++) {
        const r = up ? size - 1 - step : step;
        for (let dx = 0; dx < 2; dx++) {
          const c = right - dx;
          if (!fixed[r][c]) {
            mat[r][c] = bitIdx < bits.length ? bits[bitIdx++] : 0;
          }
        }
      }
      up = !up;
    }

    const maskFns = [
      (r, c) => (r + c) % 2 === 0,
      (r) => r % 2 === 0,
      (_r, c) => c % 3 === 0,
      (r, c) => (r + c) % 3 === 0,
      (r, c) => (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0,
      (r, c) => ((r * c) % 2) + ((r * c) % 3) === 0,
      (r, c) => (((r * c) % 2) + ((r * c) % 3)) % 2 === 0,
      (r, c) => (((r + c) % 2) + ((r * c) % 3)) % 2 === 0
    ];

    const writeFormat = (grid, maskId) => {
      // ECC L = 01
      const data = (0b01 << 3) | maskId;
      let rem = data;
      for (let i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
      const fmt = ((data << 10) | rem) ^ 0x5412;
      for (let i = 0; i < 15; i++) {
        const bit = (fmt >>> i) & 1;
        if (i < 6) grid[i][8] = bit;
        else if (i < 8) grid[i + 1][8] = bit;
        else grid[size - 15 + i][8] = bit;

        if (i < 8) grid[8][size - 1 - i] = bit;
        else if (i < 9) grid[8][15 - i] = bit;
        else grid[8][15 - i - 1] = bit;
      }
    };

    const penalty = (grid) => {
      let score = 0;
      for (let r = 0; r < size; r++) {
        let run = 1;
        for (let c = 1; c < size; c++) {
          if (grid[r][c] === grid[r][c - 1]) {
            run++;
            if (run === 5) score += 3;
            else if (run > 5) score += 1;
          } else run = 1;
        }
      }
      for (let c = 0; c < size; c++) {
        let run = 1;
        for (let r = 1; r < size; r++) {
          if (grid[r][c] === grid[r - 1][c]) {
            run++;
            if (run === 5) score += 3;
            else if (run > 5) score += 1;
          } else run = 1;
        }
      }
      for (let r = 0; r < size - 1; r++) {
        for (let c = 0; c < size - 1; c++) {
          const s = grid[r][c] + grid[r][c + 1] + grid[r + 1][c] + grid[r + 1][c + 1];
          if (s === 0 || s === 4) score += 3;
        }
      }
      return score;
    };

    let bestGrid = null;
    let bestScore = Infinity;
    for (let m = 0; m < 8; m++) {
      const g = mat.map((row, r) => row.map((val, c) => (fixed[r][c] ? val : (maskFns[m](r, c) ? val ^ 1 : val))));
      writeFormat(g, m);
      const sc = penalty(g);
      if (sc < bestScore) {
        bestScore = sc;
        bestGrid = g;
      }
    }
    return { size, grid: bestGrid };
  }

  function renderQrSvg(text, opts = {}) {
    const bytes = new TextEncoder().encode(String(text || ''));
    const ver = chooseVersion(bytes.length);
    const codewords = encodeData(bytes, ver);
    const { size, grid } = applyDataAndMask(ver, codewords);
    const margin = opts.margin ?? 2;
    const total = size + margin * 2;
    const fg = opts.fg || '#111116';
    const bg = opts.bg || '#ffffff';
    let paths = '';
    for (let r = 0; r < size; r++) {
      for (let c = 0; c < size; c++) {
        if (grid[r][c]) {
          paths += `M${c + margin},${r + margin}h1v1h-1z`;
        }
      }
    }
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${total} ${total}" shape-rendering="crispEdges"><rect width="${total}" height="${total}" fill="${bg}"/><path d="${paths}" fill="${fg}"/></svg>`;
  }

  global.InsertCoinsQR = { renderSvg: renderQrSvg };
})(window);
