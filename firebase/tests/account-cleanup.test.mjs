// UI21 B15: the account deletion sequence of the app (CloudAccountData.deleteAll), run as the leaving user against
// firebase/firestore.rules on the Firestore emulator (project demo-mori-cleanup, 127.0.0.1:8080; no app data).
// Every read and delete it makes must be allowed, and afterwards none of the user's reactions, live position or
// pair consent may remain, while the friend's own position stays theirs.
//   MORI_RULES=<repo>/firebase/firestore.rules MORI_OUT=<file>.json node --test account-cleanup.test.mjs
import { test, before, after, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertSucceeds, assertFails } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, deleteDoc, collection, collectionGroup, query, where, getDocs, writeBatch } = require('firebase/firestore');

let env;
const results = [];
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-cleanup',
    firestore: { rules: readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(async () => {
  await env.cleanup();
  const failed = results.filter((r) => !r.pass).length;
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify({ cases: results.length, failed, results }, null, 1));
});
beforeEach(async () => { await env.clearFirestore(); });

async function allow(name, op) {
  let pass = true, value;
  try { value = await assertSucceeds(op()); } catch (e) { pass = false; }
  results.push({ rule: 'account cleanup', name, expect: 'allow', pass });
  if (!pass) throw new Error(`expected allow: ${name}`);
  return value;
}

const A = 'alice', B = 'bob', C = 'carol';
const AB = 'alice_bob', AC = 'alice_carol';
const seed = (path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data));
const exists = async (path) => {
  let found;
  await env.withSecurityRulesDisabled(async (ctx) => { found = (await getDoc(doc(ctx.firestore(), path))).exists(); });
  return found;
};
const share = (id, from, to, pairId) => seed(`shares/${id}`, { fromUid: from, toUid: to, pairId, fromName: from,
  title: null, note: null, capturedAt: 1, placeName: null, hidden: false, createdAt: new Date() });
const reaction = (uid) => ({ fromUid: uid, emoji: '❤️', createdAt: new Date() });
const until = new Date(Date.now() + 3600_000);
const position = { lat: 11.94, lon: 108.44, accuracy: 10, at: new Date() };

test('account deletion removes reactions and live location, as the app runs it', async () => {
  await seed(`friendships/${AB}`, { uids: [A, B], status: 'accepted' });
  await seed(`friendships/${AC}`, { uids: [A, C], status: 'pending' });
  await share('s1', A, B, AB);
  await seed('shares/s1/reactions/bob', reaction(B));
  await share('s2', B, A, AB);
  await seed('shares/s2/reactions/alice', reaction(A));
  await seed(`liveShares/${AB}`, { uids: [A, B], until: { alice: until, bob: until } });
  await seed(`liveShares/${AB}/positions/alice`, position);
  await seed(`liveShares/${AB}/positions/bob`, position);
  await seed(`conversations/${AB}`, { theme: 'mori', updatedAt: new Date(), updatedBy: A });

  const db = env.authenticatedContext(A, { firebase: { sign_in_provider: 'google.com' } }).firestore();
  const myShares = await allow('my shares', () => getDocs(query(collection(db, 'shares'), where('fromUid', '==', A))));
  const pairs = await allow('my friendships', () => getDocs(query(collection(db, 'friendships'), where('uids', 'array-contains', A))));
  const accepted = pairs.docs.filter((p) => p.get('status') === 'accepted');
  const refs = [];
  for (const s of myShares.docs) {
    const r = await allow(`reactions on my share ${s.id}`, () => getDocs(collection(db, `shares/${s.id}/reactions`)));
    refs.push(...r.docs.map((d) => d.ref));
  }
  for (const p of accepted) {
    const got = await allow(`shares sent to me in ${p.id}`, () =>
      getDocs(query(collection(db, 'shares'), where('toUid', '==', A), where('pairId', '==', p.id))));
    refs.push(...got.docs.map((d) => doc(db, `shares/${d.id}/reactions/${A}`)));
  }
  assert.equal(refs.length, 2);
  await allow('delete the reactions', () => { const b = writeBatch(db); refs.forEach((r) => b.delete(r)); return b.commit(); });
  await allow('delete my live position and the pair consent, every friendship', () => {
    const b = writeBatch(db);
    pairs.docs.forEach((p) => { b.delete(doc(db, `liveShares/${p.id}/positions/${A}`)); b.delete(doc(db, `liveShares/${p.id}`));
      b.delete(doc(db, `conversations/${p.id}`)); });
    return b.commit();
  });
  await allow('delete my shares and friendships', () => {
    const b = writeBatch(db);
    [...myShares.docs, ...pairs.docs].forEach((d) => b.delete(d.ref));
    return b.commit();
  });

  assert.equal(await exists('shares/s1/reactions/bob'), false, 'friend reaction on my share');
  assert.equal(await exists('shares/s2/reactions/alice'), false, 'my reaction on a friend share');
  assert.equal(await exists(`liveShares/${AB}/positions/alice`), false, 'my last live position');
  assert.equal(await exists(`liveShares/${AB}`), false, 'the pair consent');
  assert.equal(await exists(`conversations/${AB}`), false, 'the chat look');
  assert.equal(await exists(`liveShares/${AB}/positions/bob`), true, 'the friend keeps their own position');
  assert.equal(await exists('shares/s2'), true, 'the friend keeps their share');
});

test('a friend cannot use the same path to remove my position', async () => {
  await seed(`friendships/${AB}`, { uids: [A, B], status: 'accepted' });
  await seed(`liveShares/${AB}/positions/alice`, position);
  const db = env.authenticatedContext(B, { firebase: { sign_in_provider: 'google.com' } }).firestore();
  let denied = false;
  try { await deleteDoc(doc(db, `liveShares/${AB}/positions/${A}`)); } catch { denied = true; }
  results.push({ rule: 'account cleanup', name: 'a friend deletes my position', expect: 'deny', pass: denied });
  assert.equal(denied, true);
});

test('account cleanup only lists and removes messages from the signed-in account', async () => {
  const sent = `conversations/${AB}/messages/sent`;
  const received = `conversations/${AB}/messages/received`;
  await seed(sent, { fromUid: A, text: 'old photo', createdAt: new Date() });
  await seed(received, { fromUid: B, text: 'reply', createdAt: new Date() });
  const db = env.authenticatedContext(A).firestore();
  const mine = await allow('my messages after removing a friend', () =>
    getDocs(query(collectionGroup(db, 'messages'), where('fromUid', '==', A))));
  assert.equal(mine.size, 1);
  await assertFails(getDocs(query(collectionGroup(db, 'messages'), where('fromUid', '==', B))));
  await assertFails(deleteDoc(doc(db, received)));
  await allow('delete messages I sent', () => deleteDoc(mine.docs[0].ref));
  assert.equal(await exists(sent), false);
  assert.equal(await exists(received), true);
});
