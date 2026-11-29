// 2026-11-16 chat themes, quick reactions and word effects: emulator tests for conversations/{pairId}
// (project demo-mori-style on the Firestore emulator 127.0.0.1:8080; no app data).
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, deleteDoc, serverTimestamp, Bytes } = require('firebase/firestore');

let env;
const results = [];
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-style',
    firestore: { rules: readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(async () => {
  await env.cleanup();
  const failed = results.filter((r) => !r.pass).length;
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify({ cases: results.length, failed, results }, null, 1));
});
beforeEach(async () => { await env.clearFirestore(); });

async function check(expect, name, op) {
  let pass = true;
  try { await (expect === 'allow' ? assertSucceeds(op()) : assertFails(op())); } catch (e) { pass = false; }
  results.push({ rule: 'chat style', name, expect, pass });
  if (!pass) throw new Error(`expected ${expect}: ${name}`);
}
const allow = (...a) => check('allow', ...a);
const deny = (...a) => check('deny', ...a);
const A = 'alice', B = 'bob', C = 'carol';
const user = (uid) => env.authenticatedContext(uid, { firebase: { sign_in_provider: 'google.com' } }).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data));
const style = (uid, extra = {}) => ({ theme: 'dalat_sunset', quick: ['❤️', '😂'], effects: [{ word: 'yêu', emoji: '❤️' },
  { word: 'mori', icon: Bytes.fromUint8Array(new Uint8Array(100)) }], updatedAt: serverTimestamp(), updatedBy: uid, ...extra });

test('the two friends share the chat look', async () => {
  await seed('friendships/alice_bob', { uids: [A, B], status: 'accepted' });
  const mine = doc(user(A), 'conversations/alice_bob');
  await allow('set a theme, reactions and effects', () => setDoc(mine, style(A)));
  await allow('the friend reads it', () => getDoc(doc(user(B), 'conversations/alice_bob')));
  await allow('the friend changes it', () => setDoc(doc(user(B), 'conversations/alice_bob'), style(B, { theme: 'hoian_lantern' })));
  await deny('in the other one\'s name', () => setDoc(mine, style(B)));
  await deny('a theme id with spaces', () => setDoc(mine, style(A, { theme: 'Đà Lạt' })));
  await deny('nine quick reactions', () => setDoc(mine, style(A, { quick: ['1', '2', '3', '4', '5', '6', '7', '8', '9'] })));
  await deny('twenty-one effects', () => setDoc(mine, style(A, { effects: Array.from({ length: 21 }, (_, i) => ({ word: 'w' + i, emoji: '✨' })) })));
  await deny('another field', () => setDoc(mine, style(A, { note: 'x' })));
  await deny('client time', () => setDoc(mine, { theme: 'mori', updatedAt: new Date(), updatedBy: A }));
  await allow('restore a chat-streak day', () => setDoc(mine, style(A, { recovered: ['2026-11-15'] })));
  await deny('more than 400 restored days', () => setDoc(mine, style(A, { recovered: Array.from({ length: 401 }, (_, i) => 'd' + i) })));
  await allow('remove it', () => deleteDoc(mine));
});

test('nobody else', async () => {
  await seed('friendships/alice_carol', { uids: [A, C], status: 'pending' });
  await seed('friendships/alice_bob', { uids: [A, B], status: 'accepted' });
  await seed('conversations/alice_bob', { theme: 'mori', updatedAt: new Date(), updatedBy: A });
  await deny('a stranger reads', () => getDoc(doc(user(C), 'conversations/alice_bob')));
  await deny('a stranger writes', () => setDoc(doc(user(C), 'conversations/alice_bob'), style(C)));
  await deny('a pending pair writes', () => setDoc(doc(user(A), 'conversations/alice_carol'), style(A)));
  await deny('signed out', () => getDoc(doc(env.unauthenticatedContext().firestore(), 'conversations/alice_bob')));
});
