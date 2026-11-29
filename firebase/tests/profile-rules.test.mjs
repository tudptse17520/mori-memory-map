// 2026-11-16 profile photo and birthday for friends: emulator tests for users/{uid}.avatar, avatarAt and birthday
// (project demo-mori-profile on the Firestore emulator 127.0.0.1:8080; no app data).
//   MORI_RULES=<repo>/firebase/firestore.rules MORI_OUT=<file>.json node --test profile-rules.test.mjs
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, updateDoc, serverTimestamp, deleteField, Bytes } = require('firebase/firestore');

let env;
const results = [];
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-profile',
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
  results.push({ rule: 'users profile', name, expect, pass });
  if (!pass) throw new Error(`expected ${expect}: ${name}`);
}
const allow = (...a) => check('allow', ...a);
const deny = (...a) => check('deny', ...a);

const A = 'alice', B = 'bob', C = 'carol';
const user = (uid) => env.authenticatedContext(uid, { firebase: { sign_in_provider: 'google.com' } }).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data));
const jpeg = (n) => Bytes.fromUint8Array(new Uint8Array(n).fill(7));
const profile = () => seed(`users/${A}`, { displayName: 'Alice', createdAt: new Date(), updatedAt: new Date() });

test('a profile photo of my own', async () => {
  await profile();
  const me = doc(user(A), `users/${A}`);
  await allow('set my photo', () => updateDoc(me, { avatar: jpeg(30000), avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await allow('largest photo (40 KB)', () => updateDoc(me, { avatar: jpeg(40960), avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await deny('photo over 40 KB', () => updateDoc(me, { avatar: jpeg(40961), avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await deny('photo that is not bytes', () => updateDoc(me, { avatar: 'data:image/jpeg', avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await deny('photo without its time', () => updateDoc(me, { avatar: jpeg(100), avatarAt: deleteField(), updatedAt: serverTimestamp() }));
  await allow('remove my photo', () => updateDoc(me, { avatar: deleteField(), avatarAt: deleteField(), updatedAt: serverTimestamp() }));
  await deny('someone else sets my photo', () => updateDoc(doc(user(B), `users/${A}`), { avatar: jpeg(100), avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
});

test('a birthday shown to friends: day and month only', async () => {
  await profile();
  const me = doc(user(A), `users/${A}`);
  await allow('12-11', () => updateDoc(me, { birthday: '11-12', updatedAt: serverTimestamp() }));
  await allow('29 February', () => updateDoc(me, { birthday: '02-29', updatedAt: serverTimestamp() }));
  await deny('with the year', () => updateDoc(me, { birthday: '2006-11-12', updatedAt: serverTimestamp() }));
  await deny('month 13', () => updateDoc(me, { birthday: '13-01', updatedAt: serverTimestamp() }));
  await deny('day 32', () => updateDoc(me, { birthday: '01-32', updatedAt: serverTimestamp() }));
  await deny('a number', () => updateDoc(me, { birthday: 1112, updatedAt: serverTimestamp() }));
  await allow('stop showing it', () => updateDoc(me, { birthday: deleteField(), updatedAt: serverTimestamp() }));
});

test('who reads the photo and birthday', async () => {
  await seed(`users/${A}`, { displayName: 'Alice', createdAt: new Date(), updatedAt: new Date(), avatar: jpeg(100), avatarAt: new Date(), birthday: '11-12' });
  await seed('friendships/alice_bob', { uids: [A, B], status: 'accepted' });
  await seed('friendships/alice_carol', { uids: [A, C], status: 'pending' });
  await allow('an accepted friend', () => getDoc(doc(user(B), `users/${A}`)));
  await deny('a pending request', () => getDoc(doc(user(C), `users/${A}`)));
  await deny('a stranger', () => getDoc(doc(user('dave'), `users/${A}`)));
  await deny('signed out', () => getDoc(doc(env.unauthenticatedContext().firestore(), `users/${A}`)));
  await deny('anonymous', () => getDoc(doc(env.authenticatedContext('anon', { firebase: { sign_in_provider: 'anonymous' } }).firestore(), `users/${A}`)));
});
