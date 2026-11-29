// UI22 C: who reads the profile photo and the birthday shown to friends — both options the owner can choose.
//   "giữ" (APPLIED, the current firebase/firestore.rules): the fields stay in users/{uid}; Mori Admin can technically
//        read them (it reads users/ for names and dates) but never shows them (admin/src/privacy.test.ts).
//   "tách" (NOT APPLIED): firebase/options/friend-profiles.rules.part — the fields live in friendProfiles/{uid}, read
//        only by the person and accepted friends. This file builds that variant from the current rules and tests it.
// Firestore emulator 127.0.0.1:8080, projects demo-mori-keep / demo-mori-split; no app data.
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, getDoc, getDocs, collection, setDoc, updateDoc, serverTimestamp, Bytes } = require('firebase/firestore');

const current = readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8');
const part = readFileSync(new URL('../options/friend-profiles.rules.part', import.meta.url), 'utf8');

/** The "tách" variant: the block above users/{uid}, and validUser without the photo and birthday. Fails loudly if the
 * current rules no longer have the shape this patch expects. */
export function splitRules(rules) {
  const steps = [
    ["return d.keys().hasOnly(['displayName', 'createdAt', 'updatedAt', 'plusBadge', 'activeDays', 'avatar', 'avatarAt', 'birthday'])",
     "return d.keys().hasOnly(['displayName', 'createdAt', 'updatedAt', 'plusBadge', 'activeDays'])"],
    [/\n\s*&& \(!\('avatar' in d\) \|\| \(d\.avatar is bytes[^\n]*/, ''],
    [/\n\s*&& \(!\('avatarAt' in d\) \|\| d\.avatarAt is timestamp\)/, ''],
    [/\n\s*&& \(!\('birthday' in d\) \|\| \(d\.birthday is string[^\n]*/, ''],
    [/^    match \/users\/\{uid\} \{\r?\n/m, part + '    match /users/{uid} {\n'],
  ];
  let out = rules;
  for (const [from, to] of steps) {
    const next = out.replace(from, () => to);  // a function: the rules contain "$'" (a replace pattern)
    if (next === out) throw new Error('the rules changed shape; update the "tách" patch: ' + String(from).slice(0, 60));
    out = next;
  }
  return out;
}

const results = [];
let keep, split;
before(async () => {
  keep = await initializeTestEnvironment({ projectId: 'demo-mori-keep', firestore: { rules: current, host: '127.0.0.1', port: 8080 } });
  split = await initializeTestEnvironment({ projectId: 'demo-mori-split', firestore: { rules: splitRules(current), host: '127.0.0.1', port: 8080 } });
});
after(async () => {
  await keep.cleanup(); await split.cleanup();
  const failed = results.filter((r) => !r.pass).length;
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify({ cases: results.length, failed, results }, null, 1));
});
beforeEach(async () => { await keep.clearFirestore(); await split.clearFirestore(); });

async function check(option, expect, name, op) {
  let pass = true;
  try { await (expect === 'allow' ? assertSucceeds(op()) : assertFails(op())); } catch { pass = false; }
  results.push({ rule: 'profile photo/birthday: ' + option, name, expect, pass });
  if (!pass) throw new Error(`${option}: expected ${expect}: ${name}`);
}

const A = 'alice', B = 'bob', ADMIN = 'owner';
const jpeg = (n) => Bytes.fromUint8Array(new Uint8Array(n).fill(7));
const as = (env, uid) => env.authenticatedContext(uid, { firebase: { sign_in_provider: 'google.com' } }).firestore();
const seed = (env, path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data));
async function people(env) {
  await seed(env, `admins/${ADMIN}`, { note: 'test' });
  await seed(env, 'friendships/alice_bob', { uids: [A, B], status: 'accepted' });
}

test('giữ (applied): admins can read the fields in users/{uid}; friends can; strangers cannot', async () => {
  await people(keep);
  await seed(keep, `users/${A}`, { displayName: 'Alice', createdAt: new Date(), updatedAt: new Date(), avatar: jpeg(100), avatarAt: new Date(), birthday: '11-12' });
  const o = 'giữ';
  await check(o, 'allow', 'an admin reads the profile, photo and birthday included', async () => {
    const d = await getDoc(doc(as(keep, ADMIN), `users/${A}`));
    if (!d.data().avatar || d.data().birthday !== '11-12') throw new Error('fields not returned');
  });
  await check(o, 'allow', 'an admin lists profiles', () => getDocs(collection(as(keep, ADMIN), 'users')));
  await check(o, 'allow', 'an accepted friend reads them', () => getDoc(doc(as(keep, B), `users/${A}`)));
  await check(o, 'deny', 'a stranger cannot', () => getDoc(doc(as(keep, 'dave'), `users/${A}`)));
});

test('tách (not applied): only the person and accepted friends read friendProfiles/{uid}; never an admin', async () => {
  await people(split);
  await seed(split, `users/${A}`, { displayName: 'Alice', createdAt: new Date(), updatedAt: new Date() });
  const o = 'tách';
  await check(o, 'allow', 'the person writes their photo and birthday', () =>
    setDoc(doc(as(split, A), `friendProfiles/${A}`), { avatar: jpeg(100), avatarAt: serverTimestamp(), birthday: '11-12', updatedAt: serverTimestamp() }));
  await check(o, 'allow', 'an accepted friend reads them', () => getDoc(doc(as(split, B), `friendProfiles/${A}`)));
  await check(o, 'deny', 'an admin cannot read them', () => getDoc(doc(as(split, ADMIN), `friendProfiles/${A}`)));
  await check(o, 'deny', 'nobody lists them, not even an admin', () => getDocs(collection(as(split, ADMIN), 'friendProfiles')));
  await check(o, 'deny', 'a stranger cannot', () => getDoc(doc(as(split, 'dave'), `friendProfiles/${A}`)));
  await check(o, 'deny', 'someone else cannot write them', () =>
    setDoc(doc(as(split, B), `friendProfiles/${A}`), { birthday: '01-01', updatedAt: serverTimestamp() }));
  await check(o, 'deny', 'a photo over 40 KB', () =>
    setDoc(doc(as(split, A), `friendProfiles/${A}`), { avatar: jpeg(40961), avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await check(o, 'deny', 'users/{uid} no longer takes a photo', () =>
    updateDoc(doc(as(split, A), `users/${A}`), { avatar: jpeg(100), avatarAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await check(o, 'deny', 'users/{uid} no longer takes a birthday', () =>
    updateDoc(doc(as(split, A), `users/${A}`), { birthday: '11-12', updatedAt: serverTimestamp() }));
  await check(o, 'allow', 'an admin still reads names and dates in users/{uid}', () => getDoc(doc(as(split, ADMIN), `users/${A}`)));
});
