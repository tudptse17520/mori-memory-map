// Journey map matching (owner decision 2026-12-03: "Cả 2" — smoothed on the phone and snapped to the streets by a
// map-matching service). Vietmap's Map Matching ("match-tolls") takes [lng, lat] pairs in time order and answers the
// matched route as `path` ([lng, lat] pairs). Vietmap requires calls from a backend with a services key, so it runs here:
// the key is the secret VIETMAP_SERVICES_KEY (never in the app). Docs: https://maps.vietmap.vn/docs/map-api/overview
//
// Text format shared with the app (JourneyTrack.kt): a line is Google's encoded polyline (1e-5 degrees), optionally
// followed by "," and the seconds between points; lines are joined by ";".

const ENDPOINT = 'https://maps.vietmap.vn/api/match-tolls';
const CHUNK = 100;          // points per request (Vietmap states no limit for this API; kept small and safe)
const MAX_REQUESTS = 40;    // per day and run: a day of driving at 4 m simplification fits; more stays unsnapped
const QUIET_MILLIS = 30 * 60 * 1000; // a growing day is matched again at most every 30 minutes

function readVarints(text) {
  const values = [];
  let i = 0;
  while (i < text.length) {
    let result = 0n, shift = 0n, b;
    do {
      if (i >= text.length) return null;
      b = text.charCodeAt(i++) - 63;
      if (b < 0 || b > 0x3f) return null;
      result |= BigInt(b & 0x1f) << shift;
      shift += 5n;
    } while (b >= 0x20);
    values.push(Number((result & 1n) ? ~(result >> 1n) : (result >> 1n)));
  }
  return values;
}

function writeVarint(value) {
  let v = value < 0 ? ~(BigInt(value) << 1n) : BigInt(value) << 1n;
  let out = '';
  while (v >= 0x20n) {
    out += String.fromCharCode(Number((0x20n | (v & 0x1fn)) + 63n));
    v >>= 5n;
  }
  return out + String.fromCharCode(Number(v + 63n));
}

/** The lines of a day's text as arrays of [lng, lat]; broken pieces are left out. */
function decodeLines(text) {
  if (typeof text !== 'string' || !text) return [];
  return text.split(';').map(piece => {
    const values = readVarints(piece.split(',')[0]);
    if (!values || values.length % 2) return null;
    const line = [];
    let lat = 0, lon = 0;
    for (let i = 0; i < values.length; i += 2) {
      lat += values[i]; lon += values[i + 1];
      line.push([lon / 1e5, lat / 1e5]);
    }
    return line.length >= 2 ? line : null;
  }).filter(Boolean);
}

/** [lng, lat] lines back to text (no times). */
function encodeLines(lines) {
  return lines.filter(line => line.length >= 2).map(line => {
    let lastLat = 0, lastLon = 0, out = '';
    for (const [lng, lat] of line) {
      const la = Math.round(lat * 1e5), lo = Math.round(lng * 1e5);
      out += writeVarint(la - lastLat) + writeVarint(lo - lastLon);
      lastLat = la; lastLon = lo;
    }
    return out;
  }).join(';');
}

/** Pieces of at most `size` points that overlap by one, so the snapped pieces join. */
function chunks(line, size = CHUNK) {
  const out = [];
  for (let start = 0; start < line.length - 1; start += size - 1) out.push(line.slice(start, start + size));
  return out;
}

/** One request; null when Vietmap does not answer a usable path. */
async function snap(points, key, fetcher = fetch) {
  const url = `${ENDPOINT}?api-version=1.1&apikey=${encodeURIComponent(key)}&vehicle=1`;
  const response = await fetcher(url, {method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(points)});
  if (!response.ok) return null;
  const body = await response.json();
  const path = Array.isArray(body?.path) ? body.path.filter(p => Array.isArray(p) && p.length >= 2 &&
    Number.isFinite(p[0]) && Number.isFinite(p[1]) && Math.abs(p[0]) <= 180 && Math.abs(p[1]) <= 90) : [];
  return path.length >= 2 ? path.map(([lng, lat]) => [lng, lat]) : null;
}

/** Every line snapped piece by piece; a piece Vietmap cannot snap keeps the phone's line. */
async function matchLines(lines, key, fetcher = fetch, limit = MAX_REQUESTS) {
  let requests = 0;
  const out = [];
  for (const line of lines) {
    const joined = [];
    for (const piece of chunks(line)) {
      const snapped = requests < limit ? (requests++, await snap(piece, key, fetcher).catch(() => null)) : null;
      const part = snapped ?? piece;
      joined.push(...(joined.length ? part.slice(1) : part));
    }
    out.push(joined);
  }
  return out;
}

/**
 * users/{uid}/journeys/{day} was written: snap it into users/{uid}/journeyMatches/{day} ({path, from: endedAt, at}).
 * Deleted: the snapped copy goes too. Unchanged, recently matched, or no key: nothing.
 */
async function matchJourney({db, uid, day, before, after, key, now = Date.now(), fetcher = fetch}) {
  const target = db.doc(`users/${uid}/journeyMatches/${day}`);
  if (!after) { await target.delete(); return 'deleted'; }
  if (!key) return 'no-key';
  const endedAt = after.endedAt;
  if (typeof endedAt !== 'number' || (before && before.endedAt === endedAt && before.path === after.path)) return 'unchanged';
  const existing = await target.get();
  if (existing.exists && (existing.get('from') === endedAt || now - (existing.get('at') ?? 0) < QUIET_MILLIS)) return 'quiet';
  const lines = decodeLines(after.path);
  if (!lines.length) return 'empty';
  const matched = encodeLines(await matchLines(lines, key, fetcher));
  if (matched.length > 300000) return 'too-long';
  await target.set({path: matched, from: endedAt, at: now});
  return 'matched';
}

module.exports = {decodeLines, encodeLines, chunks, snap, matchLines, matchJourney, QUIET_MILLIS};
