// Journey map matching (owner decision 2026-12-03). Vietmap is faked: no network, no key.
const {test} = require('node:test');
const assert = require('node:assert/strict');
const {decodeLines, encodeLines, chunks, matchLines, matchJourney, QUIET_MILLIS} = require('./journey-match');

// Two points in Ho Chi Minh City, then a second line, as the app writes them (with times after ",").
const line = [[106.70001, 10.77002], [106.70503, 10.77405], [106.71007, 10.77809]];

test('the text format reads what the app writes and round-trips', () => {
  const text = encodeLines([line, [[106.6, 10.8], [106.61, 10.81]]]);
  const back = decodeLines(text + ',?A?');
  assert.equal(back.length, 2);
  back[0].forEach(([lng, lat], i) => {
    assert.ok(Math.abs(lng - line[i][0]) < 1e-5 && Math.abs(lat - line[i][1]) < 1e-5);
  });
  assert.deepEqual(decodeLines('not polyline \u0001'), []);
  assert.deepEqual(decodeLines(''), []);
});

test('pieces overlap by one point so snapped pieces join', () => {
  const long = Array.from({length: 250}, (_, i) => [106 + i / 1e4, 10]);
  const parts = chunks(long, 100);
  assert.equal(parts.length, 3);
  assert.deepEqual(parts[0].at(-1), parts[1][0]);
  assert.equal(parts.reduce((n, p) => n + p.length, 0) - (parts.length - 1), 250);
});

test('each piece is snapped; a failed piece keeps the phone line; the request count is capped', async () => {
  const calls = [];
  const fetcher = async (url, init) => {
    calls.push({url, body: JSON.parse(init.body)});
    if (calls.length === 2) return {ok: false};
    return {ok: true, json: async () => ({distance: 1, path: JSON.parse(init.body).map(([a, b]) => [a + 0.00001, b]), tolls: []})};
  };
  const long = Array.from({length: 199}, (_, i) => [106 + i / 1e4, 10]);
  const out = await matchLines([long, line], 'k e y', fetcher, 2);
  assert.equal(calls.length, 2);
  assert.match(calls[0].url, /match-tolls\?api-version=1\.1&apikey=k%20e%20y&vehicle=1$/);
  assert.equal(out[0][0][0], 106.00001);          // first piece snapped
  assert.equal(out[0].at(-1)[0], long.at(-1)[0]);  // second piece failed: unchanged
  assert.deepEqual(out[1], line);                  // over the cap: unchanged
});

function store(existing) {
  const writes = [];
  return {writes, db: {doc: path => ({
    get: async () => ({exists: existing != null, get: k => existing?.[k]}),
    set: async value => writes.push({path, value}),
    delete: async () => writes.push({path, deleted: true}),
  })}};
}

test('a written day is snapped once per version, quietly while it grows, and removed with the day', async () => {
  const path = encodeLines([line]);
  const fetcher = async (_, init) => ({ok: true, json: async () => ({path: JSON.parse(init.body)})});
  let s = store(null);
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: '2026-12-03', before: null, after: {path, endedAt: 5}, key: 'k', now: 1e9, fetcher}), 'matched');
  assert.equal(s.writes[0].path, 'users/u/journeyMatches/2026-12-03');
  assert.equal(s.writes[0].value.from, 5);
  assert.deepEqual(decodeLines(s.writes[0].value.path)[0].length, 3);

  s = store({from: 5, at: 0});
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: 'd', before: null, after: {path, endedAt: 5}, key: 'k', fetcher}), 'quiet');
  s = store({from: 4, at: 1e9});
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: 'd', before: null, after: {path, endedAt: 6}, key: 'k', now: 1e9 + 1000, fetcher}), 'quiet');
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: 'd', before: null, after: {path, endedAt: 6}, key: 'k', now: 1e9 + QUIET_MILLIS, fetcher}), 'matched');
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: 'd', before: null, after: {path, endedAt: 6}, key: '', fetcher}), 'no-key');
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: 'd', before: {path, endedAt: 6}, after: {path, endedAt: 6}, key: 'k', fetcher}), 'unchanged');
  s = store({from: 6});
  assert.equal(await matchJourney({db: s.db, uid: 'u', day: 'd', before: {path, endedAt: 6}, after: null, key: 'k', fetcher}), 'deleted');
  assert.equal(s.writes[0].deleted, true);
});
