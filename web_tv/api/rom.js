'use strict';

const path = require('path');
const zlib = require('zlib');

const SUPABASE_KEY = process.env.SUPABASE_KEY || 'sb_publishable_sDt_KaaLFQwIRcGOTqjHiA_3WIxRQV3';

const ROM_EXTENSIONS = new Set([
  '.nes', '.fds', '.unif',
  '.smc', '.sfc', '.fig', '.swc',
  '.gb', '.gbc', '.sgb',
  '.gba',
  '.md', '.gen', '.smd', '.bin',
  '.ngp', '.ngc',
  '.rom'
]);

const PREFERRED_EXT_BY_SYS = {
  nes: '.nes',
  snes: '.sfc',
  gbc: '.gbc',
  gb: '.gb',
  gba: '.gba',
  genesis: '.md',
  ngp: '.ngc'
};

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

function buildHeaders(targetUrl) {
  const headers = {
    'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36',
    Accept: '*/*'
  };
  const low = targetUrl.toLowerCase();
  if (low.includes('romsgames.net')) {
    headers.Referer = 'https://www.romsgames.net/';
    headers.Origin = 'https://www.romsgames.net';
  } else if (low.includes('supabase.co') && !low.includes('/storage/v1/object/public/')) {
    headers.apikey = SUPABASE_KEY;
    headers.Authorization = `Bearer ${SUPABASE_KEY}`;
  }
  return headers;
}

function scoreEntry(name, uncompSize, expectedExt) {
  if (!name || name.endsWith('/')) return -9999;
  const ext = path.extname(name).toLowerCase();
  let score = 0;
  if (expectedExt && ext === expectedExt) score += 100;
  if (ROM_EXTENSIONS.has(ext)) score += 50;
  if (/readme|\.txt$|\.nfo$|\.diz$|\.png$|\.jpg$|\.jpeg$|\.xml$/i.test(name)) score -= 200;
  if (uncompSize > 0) score += Math.min(20, Math.log10(uncompSize));
  return score;
}

function extractBestRomFromZip(buf, systemKey) {
  const expectedExt = PREFERRED_EXT_BY_SYS[String(systemKey || '').toLowerCase()] || '';
  const minEocd = Math.max(0, buf.length - 65557);
  let eocdPos = -1;
  for (let i = buf.length - 22; i >= minEocd; i--) {
    if (buf.readUInt32LE(i) === 0x06054b50) {
      eocdPos = i;
      break;
    }
  }

  const entries = [];
  if (eocdPos !== -1) {
    const cdCount = buf.readUInt16LE(eocdPos + 10);
    let pos = buf.readUInt32LE(eocdPos + 16);
    for (let i = 0; i < cdCount && pos + 46 <= buf.length; i++) {
      if (buf.readUInt32LE(pos) !== 0x02014b50) break;
      const method = buf.readUInt16LE(pos + 10);
      const compSize = buf.readUInt32LE(pos + 20);
      const uncompSize = buf.readUInt32LE(pos + 24);
      const nameLen = buf.readUInt16LE(pos + 28);
      const extraLen = buf.readUInt16LE(pos + 30);
      const commentLen = buf.readUInt16LE(pos + 32);
      const localOffset = buf.readUInt32LE(pos + 42);
      const name = buf.subarray(pos + 46, pos + 46 + nameLen).toString('utf8');
      entries.push({
        name,
        method,
        compSize,
        uncompSize,
        localOffset,
        score: scoreEntry(name, uncompSize, expectedExt)
      });
      pos += 46 + nameLen + extraLen + commentLen;
    }
  }

  if (!entries.length) {
    return null;
  }

  entries.sort((a, b) => (b.score - a.score) || (b.uncompSize - a.uncompSize));
  const best = entries[0];
  if (!best || best.score < 0) return null;

  const lh = best.localOffset;
  if (lh + 30 > buf.length || buf.readUInt32LE(lh) !== 0x04034b50) {
    return null;
  }
  const lNameLen = buf.readUInt16LE(lh + 26);
  const lExtraLen = buf.readUInt16LE(lh + 28);
  const dataStart = lh + 30 + lNameLen + lExtraLen;
  const dataEnd = dataStart + best.compSize;
  if (dataEnd > buf.length) return null;

  const compressed = buf.subarray(dataStart, dataEnd);
  let outBuf;
  if (best.method === 0) {
    outBuf = Buffer.from(compressed);
  } else if (best.method === 8) {
    outBuf = zlib.inflateRawSync(compressed);
  } else {
    throw new Error(`Método de compresión ZIP no soportado (${best.method})`);
  }

  return {
    buffer: outBuf,
    filename: path.basename(best.name)
  };
}

module.exports = async function handler(req, res) {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, HEAD, OPTIONS');
  if (req.method === 'OPTIONS') {
    return res.status(204).end();
  }

  const targetUrl = typeof req.query?.url === 'string' ? req.query.url.trim() : '';
  const systemKey = typeof req.query?.system === 'string' ? req.query.system.trim().toLowerCase() : '';
  if (!targetUrl || !isSafeExternalUrl(targetUrl)) {
    return res.status(400).json({ error: 'URL de ROM inválida' });
  }

  const isHead = req.method === 'HEAD';

  try {
    let upstream = await fetch(targetUrl, {
      method: isHead ? 'HEAD' : 'GET',
      headers: buildHeaders(targetUrl),
      redirect: 'follow',
      signal: AbortSignal.timeout(25000)
    });

    if (isHead && upstream.status === 405) {
      upstream = await fetch(targetUrl, {
        method: 'GET',
        headers: { ...buildHeaders(targetUrl), Range: 'bytes=0-127' },
        redirect: 'follow',
        signal: AbortSignal.timeout(15000)
      });
    }

    if (!upstream.ok) {
      return res.status(upstream.status).json({ error: `Origen devolvió HTTP ${upstream.status}` });
    }

    const ct = (upstream.headers.get('content-type') || '').toLowerCase();
    if (ct.includes('text/html')) {
      return res.status(502).json({ error: 'El servidor origen devolvió HTML en lugar de una ROM.' });
    }

    if (isHead) {
      const cl = Number(upstream.headers.get('content-length') || 0);
      try { await upstream.body?.cancel(); } catch (_e) {}
      if (cl > 4.4 * 1024 * 1024) {
        return res.status(413).json({
          error: `La ROM pesa ${(cl / (1024 * 1024)).toFixed(2)} MB y supera el límite de 4.5 MB del proxy Vercel.`
        });
      }
      res.setHeader('Content-Type', 'application/octet-stream');
      return res.status(200).end();
    }

    const arrayBuf = await upstream.arrayBuffer();
    let buf = Buffer.from(arrayBuf);
    if (buf.length < 64) {
      return res.status(502).json({ error: 'El archivo ROM recibido está vacío o dañado.' });
    }

    const urlPath = new URL(targetUrl).pathname;
    let filename = decodeURIComponent(urlPath.split('/').pop() || 'rom.bin').replace(/["\r\n]/g, '');

    // Detect .7z (not natively extractable without native binary on Vercel)
    if (buf.length >= 6 && buf[0] === 0x37 && buf[1] === 0x7a && buf[2] === 0xbc && buf[3] === 0xaf) {
      return res.status(415).json({
        error: 'La ROM está comprimida en .7z. Súbela en .zip o sin comprimir (.nes/.gb/.sfc) para cargarla directo.'
      });
    }

    // Extract .zip server-side so Smart TV browsers receive raw ROM bytes directly
    if (buf.length >= 4 && buf[0] === 0x50 && buf[1] === 0x4b && buf[2] === 0x03 && buf[3] === 0x04) {
      const extracted = extractBestRomFromZip(buf, systemKey);
      if (extracted && extracted.buffer && extracted.buffer.length >= 64) {
        buf = extracted.buffer;
        filename = extracted.filename.replace(/["\r\n]/g, '') || filename;
      }
    }

    // Vercel serverless response payload limit (~4.5 MB)
    if (buf.length > 4.4 * 1024 * 1024) {
      return res.status(413).json({
        error: `La ROM pesa ${(buf.length / (1024 * 1024)).toFixed(2)} MB y supera el límite de 4.5 MB del proxy Vercel. Habilita CORS en el bucket de Supabase para cargarla directo.`
      });
    }

    res.setHeader('Content-Type', 'application/octet-stream');
    res.setHeader('Content-Disposition', `inline; filename="${filename}"`);
    res.setHeader('Cache-Control', 'public, max-age=86400, s-maxage=86400');
    return res.status(200).send(buf);
  } catch (err) {
    return res.status(502).json({ error: err?.message || 'No se pudo descargar la ROM desde el proxy.' });
  }
};
