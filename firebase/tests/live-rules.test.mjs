// 2026-11-12 live location: emulator tests for liveShares/{pairId} and its positions in firebase/firestore.rules
// (project demo-mori-live, Firestore emulator 127.0.0.1:8080). MORI_RULES=<rules> node --test live-rules.test.mjs
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, updateDoc, deleteDoc, serverTimestamp, Timestamp, deleteField } = require('firebase/firestore');

let env;
const results = [];
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-mori-live',
    firestore: { host: '127.0.0.1', port: 8080, rules: readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8') } });
});
beforeEach(async () => env.clearFirestore());
after(async () => {
  await env.cleanup();
  console.log(JSON.stringify({ cases: results.length, failed: results.filter(r => !r.pass).length,
    failures: results.filter(r => !r.pass).map(r => r.name) }));
});
const A = 'alice', B = 'bob', C = 'carol', AB = 'alice_bob';
const db = uid => env.authenticatedContext(uid).firestore();
const seed = (path, value) => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(), path), value));
const friends = (status = 'accepted') => seed('friendships/' + AB, { uids: [A, B], inviterUid: A, inviteeUid: B, status });
const hours = h => Timestamp.fromMillis(Date.now() + h * 3600_000);
async function check(allowed, name, fn) {
  let pass = true;
  try { await (allowed ? assertSucceeds(fn()) : assertFails(fn())); } catch { pass = false; }
  results.push({ name, pass });
  if (!pass) throw new Error('failed: ' + name);
}
const allow = (n, f) => check(true, n, f), deny = (n, f) => check(false, n, f);
const pos = () => ({ lat: 11.94, lon: 108.45, accuracy: 8, speed: 1.5, at: serverTimestamp() });

test('consent: only accepted friends, each only their own', async () => {
  await friends();
  await allow('alice starts sharing with bob', () => setDoc(doc(db(A), 'liveShares/' + AB), { uids: [A, B], until: { [A]: hours(1) } }));
  await allow('bob reads the share', () => getDoc(doc(db(B), 'liveShares/' + AB)));
  await deny('carol reads the share', () => getDoc(doc(db(C), 'liveShares/' + AB)));
  await allow('bob agrees too', () => setDoc(doc(db(B), 'liveShares/' + AB), { uids: [A, B], until: { [B]: hours(8) } }, { merge: true }));
  await deny('bob changes alice\'s consent', () => updateDoc(doc(db(B), 'liveShares/' + AB), { [`until.${A}`]: hours(100) }));
  await deny('alice consents for more than ten years', () => updateDoc(doc(db(A), 'liveShares/' + AB), { [`until.${A}`]: Timestamp.fromMillis(Date.now() + 4000 * 86400_000) }));
  await deny('alice adds a stranger', () => updateDoc(doc(db(A), 'liveShares/' + AB), { uids: [A, C] }));
  await allow('alice withdraws', () => updateDoc(doc(db(A), 'liveShares/' + AB), { [`until.${A}`]: deleteField() }));
});

test('consent: no share without an accepted friendship', async () => {
  await friends('pending');
  await deny('pending friends cannot start', () => setDoc(doc(db(A), 'liveShares/' + AB), { uids: [A, B], until: { [A]: hours(1) } }));
  await deny('a stranger cannot start one for a pair', () => setDoc(doc(db(C), 'liveShares/' + AB), { uids: [A, B], until: { [C]: hours(1) } }));
});

test('positions: written by their owner while sharing, read only both ways', async () => {
  await friends();
  await seed('liveShares/' + AB, { uids: [A, B], until: { [A]: hours(1) } });
  await allow('alice writes her position', () => setDoc(doc(db(A), `liveShares/${AB}/positions/${A}`), pos()));
  await deny('bob cannot read it: he has not agreed', () => getDoc(doc(db(B), `liveShares/${AB}/positions/${A}`)));
  await deny('bob cannot write alice\'s position', () => setDoc(doc(db(B), `liveShares/${AB}/positions/${A}`), pos()));
  await deny('bob cannot write his own: he has not agreed', () => setDoc(doc(db(B), `liveShares/${AB}/positions/${B}`), pos()));
  await seed('liveShares/' + AB, { uids: [A, B], until: { [A]: hours(1), [B]: hours(1) } });
  await allow('bob reads alice once both agree', () => getDoc(doc(db(B), `liveShares/${AB}/positions/${A}`)));
  await deny('carol never reads it', () => getDoc(doc(db(C), `liveShares/${AB}/positions/${A}`)));
  await deny('a position with a client time', () => setDoc(doc(db(A), `liveShares/${AB}/positions/${A}`), { ...pos(), at: Timestamp.now() }));
  await deny('a position with extra fields', () => setDoc(doc(db(A), `liveShares/${AB}/positions/${A}`), { ...pos(), note: 'x' }));
  await deny('a latitude out of range', () => setDoc(doc(db(A), `liveShares/${AB}/positions/${A}`), { ...pos(), lat: 120 }));
  await seed('liveShares/' + AB, { uids: [A, B], until: { [A]: Timestamp.fromMillis(Date.now() - 1000), [B]: hours(1) } });
  await deny('an expired consent reads nothing', () => getDoc(doc(db(A), `liveShares/${AB}/positions/${B}`)));
  await deny('an expired consent writes nothing', () => setDoc(doc(db(A), `liveShares/${AB}/positions/${A}`), pos()));
  await allow('alice deletes her position any time', () => deleteDoc(doc(db(A), `liveShares/${AB}/positions/${A}`)));
});

test('positions: a block or a removed friendship stops everything', async () => {
  await friends();
  await seed('liveShares/' + AB, { uids: [A, B], until: { [A]: hours(1), [B]: hours(1) } });
  await seed(`liveShares/${AB}/positions/${A}`, { lat: 1, lon: 1, accuracy: 1, at: Timestamp.now() });
  await seed(`users/${B}/blocks/${A}`, { createdAt: Timestamp.now(), displayName: 'x' });
  await deny('blocked: bob reads nothing', () => getDoc(doc(db(B), `liveShares/${AB}/positions/${A}`)));
  await env.withSecurityRulesDisabled(c => deleteDoc(doc(c.firestore(), `users/${B}/blocks/${A}`)));
  await env.withSecurityRulesDisabled(c => deleteDoc(doc(c.firestore(), 'friendships/' + AB)));
  await deny('unfriended: bob reads nothing', () => getDoc(doc(db(B), `liveShares/${AB}/positions/${A}`)));
});

test('place notes: a lock always carries the exact point', async () => {
  await friends();
  const base = { fromUid: A, toUid: B, pairId: AB, fromName: 'Alice', title: 'Ở đây', note: null, capturedAt: 1,
    placeName: null, hidden: false, createdAt: serverTimestamp() };
  await allow('a note locked to its place', () => setDoc(doc(db(A), 'shares/d1'), { ...base, location: { lat: 11.94, lon: 108.45 }, placeLock: true }));
  await deny('a lock without a place', () => setDoc(doc(db(A), 'shares/d2'), { ...base, placeLock: true }));
  await deny('a lock that is not true', () => setDoc(doc(db(A), 'shares/d3'), { ...base, location: { lat: 1, lon: 1 }, placeLock: 'yes' }));
  await allow('an ordinary share still works', () => setDoc(doc(db(A), 'shares/d4'), base));
});
