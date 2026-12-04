// Journey recording rules (owner request and decisions 2026-12-03): the user's own road, the server's snapped copy,
// and the days shown to friends (all friends or close friends only).
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  collection, deleteDoc, doc, getDocFromServer, getDocsFromServer, query, serverTimestamp, setDoc, updateDoc, where,
} from 'firebase/firestore';

const A = 'alice';
const B = 'bob';
const C = 'carol';
const day = '2026-12-03';
let env;
const db = uid => uid ? env.authenticatedContext(uid).firestore() : env.unauthenticatedContext().firestore();
const seed = (path, value) => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(), path), value));
const unseed = path => env.withSecurityRulesDisabled(c => deleteDoc(doc(c.firestore(), path)));

const journey = (extra = {}) => ({
  path: '_p~iF~ps|U_ulLnnqC,?A', points: 120, metres: 5300, startedAt: 1764720000000, endedAt: 1764730000000,
  version: 1, updatedAt: serverTimestamp(), ...extra,
});
const share = (extra = {}) => ({
  viewers: [B], name: 'Alice', path: '_p~iF~ps|U_ulLnnqC,?A', metres: 5300,
  startedAt: 1764720000000, endedAt: 1764730000000, updatedAt: serverTimestamp(), ...extra,
});
const friendship = (a, b, status = 'accepted') => ({
  uids: [a, b].sort(), inviterUid: a, inviteeUid: b, inviterName: 'A', inviteeName: 'B', inviteCode: 'x',
  status, createdAt: new Date(), updatedAt: new Date(),
});

before(async () => {
  const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8080').split(':');
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-journeys', firestore: { host, port: Number(port),
      rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => { await env?.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  await seed(`friendships/${A}_${B}`, friendship(A, B));
});

test('only the user writes and reads their own recorded days, in the exact shape', async () => {
  const own = doc(db(A), `users/${A}/journeys/${day}`);
  await assertSucceeds(setDoc(own, journey()));
  await assertSucceeds(getDocFromServer(own));
  await assertSucceeds(updateDoc(own, { ...journey(), points: 200, metres: 6000 }));
  await assertFails(getDocFromServer(doc(db(B), `users/${A}/journeys/${day}`)));
  await assertFails(setDoc(doc(db(B), `users/${A}/journeys/${day}`), journey()));
  await assertFails(setDoc(doc(db(null), `users/${A}/journeys/${day}`), journey()));
  await assertFails(setDoc(doc(db(A), `users/${A}/journeys/today`), journey()));
  await assertFails(setDoc(own, journey({ extra: true })));
  await assertFails(setDoc(own, journey({ startedAt: 2, endedAt: 1 })));
  await assertFails(setDoc(own, journey({ path: 'x'.repeat(300001) })));
  await assertFails(setDoc(own, journey({ updatedAt: new Date(0) })));
  await assertSucceeds(deleteDoc(own));
});

test('the snapped road is written by the server only; the user reads and deletes it', async () => {
  await seed(`users/${A}/journeyMatches/${day}`, { path: 'abc', from: 1764730000000 });
  await assertSucceeds(getDocFromServer(doc(db(A), `users/${A}/journeyMatches/${day}`)));
  await assertFails(getDocFromServer(doc(db(B), `users/${A}/journeyMatches/${day}`)));
  await assertFails(setDoc(doc(db(A), `users/${A}/journeyMatches/${day}`), { path: 'x', from: 1 }));
  await assertSucceeds(deleteDoc(doc(db(A), `users/${A}/journeyMatches/${day}`)));
});

test('a shared day is seen by the listed accepted friends only', async () => {
  const mine = doc(db(A), `journeyShares/${A}/friends/${day}`);
  await assertSucceeds(setDoc(mine, share()));
  await assertSucceeds(getDocFromServer(mine));
  await assertSucceeds(getDocFromServer(doc(db(B), `journeyShares/${A}/friends/${day}`)));
  await assertSucceeds(getDocsFromServer(query(collection(db(B), `journeyShares/${A}/friends`), where('viewers', 'array-contains', B))));
  // Not listed, or no longer a friend: nothing.
  await assertFails(getDocFromServer(doc(db(C), `journeyShares/${A}/friends/${day}`)));
  await unseed(`friendships/${A}_${B}`);
  await assertFails(getDocFromServer(doc(db(B), `journeyShares/${A}/friends/${day}`)));
  // Only the owner writes; the owner is never a viewer; the shape is exact.
  await assertFails(setDoc(doc(db(B), `journeyShares/${A}/friends/${day}`), share()));
  await assertFails(setDoc(mine, share({ viewers: [A] })));
  await assertFails(setDoc(mine, share({ viewers: [] })));
  await assertFails(setDoc(doc(db(A), `journeyShares/${A}/everyone/${day}`), share()));
  await assertFails(setDoc(mine, share({ extra: 1 })));
  await assertSucceeds(deleteDoc(mine));
});

test('a close-friends day needs the close-friend mark', async () => {
  await assertSucceeds(setDoc(doc(db(A), `journeyShares/${A}/close/${day}`), share()));
  await assertFails(getDocFromServer(doc(db(B), `journeyShares/${A}/close/${day}`)));
  await seed(`users/${A}/closeFriends/${B}`, { at: new Date() });
  await assertSucceeds(getDocFromServer(doc(db(B), `journeyShares/${A}/close/${day}`)));
  await assertSucceeds(getDocsFromServer(query(collection(db(B), `journeyShares/${A}/close`), where('viewers', 'array-contains', B))));
});
