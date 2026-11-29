// UI21 H1: Anonymous sign-in is on (for linking the Mori Admin watch). An anonymous account made with the public web
// key must not pass any rule meant for Mori users; only the watch-linking paths, and a watch an admin linked, may use
// it. Local Firebase Emulator only, isolated demo namespace, no account identifiers.
import { test, before, beforeEach, after } from 'node:test';
import { createRequire } from 'node:module';
import { readFileSync, writeFileSync } from 'node:fs';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, collection, setDoc, getDoc, getDocs, updateDoc, deleteDoc, serverTimestamp, setLogLevel, query, where } = require('firebase/firestore');
setLogLevel('silent');
let env;
const cases = [];
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-mori-anon',
    firestore: { host: '127.0.0.1', port: 8080, rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') } });
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed('admins/owner', { note: 'console' });
  await seed('users/alice', { displayName: 'Alice', createdAt: new Date(), updatedAt: new Date() });
  await seed('invites/ABCDEFGHJKLM', { inviterUid: 'alice', inviterName: 'Alice', createdAt: new Date(), expiresAt: new Date(Date.now() + 86_400_000), used: false, usedBy: null });
  await seed('reports/bob_alice', { reporterUid: 'bob', targetUid: 'alice', shareId: null, reason: 'spam', createdAt: new Date() });
  await seed('tickets/tkalice0001', { uid: 'alice', name: 'Alice', kind: 'support', category: 'bug', subject: 's', status: 'open', createdAt: new Date(), updatedAt: new Date(), lastFrom: 'user', appVersion: '0.18.0' });
});
after(async () => {
  if (env) { await env.clearFirestore(); await env.cleanup(); }
  const result = { cases: cases.length, failed: cases.filter(c => !c.pass).length, results: cases };
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify(result, null, 2));
  console.log(JSON.stringify({ cases: result.cases, failed: result.failed }));
});
const anon = (uid = 'anon1') => env.authenticatedContext(uid, { firebase: { sign_in_provider: 'anonymous' } }).firestore();
const google = (uid) => env.authenticatedContext(uid, { firebase: { sign_in_provider: 'google.com' } }).firestore();
const seed = (path, value) => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(), path), value));
async function check(allowed, name, action) {
  let pass = true;
  try { await (allowed ? assertSucceeds(action()) : assertFails(action())); } catch { pass = false; }
  cases.push({ name, expect: allowed ? 'allow' : 'deny', pass });
  if (!pass) throw new Error('Rule expectation failed: ' + name);
}
const allow = (n, f) => check(true, n, f), deny = (n, f) => check(false, n, f);
const now = () => serverTimestamp();

test('an anonymous account is not a Mori user', async () => {
  const a = anon();
  await deny('no profile', () => setDoc(doc(a, 'users/anon1'), { displayName: 'X', createdAt: now(), updatedAt: now() }));
  await deny('no reading a profile', () => getDoc(doc(a, 'users/alice')));
  await deny('no memories', () => setDoc(doc(a, 'users/anon1/memories/m1'), { title: null, note: null, capturedAt: 1, placeName: null, photoCount: 1, coverPhotoId: 'c', version: 1, localUpdatedAt: 1, updatedAt: now() }));
  await deny('no reading an invite by its code', () => getDoc(doc(a, 'invites/ABCDEFGHJKLM')));
  await deny('no creating invites', () => setDoc(doc(a, 'invites/ZZZZZZZZZZZZ'), { inviterUid: 'anon1', inviterName: 'X', createdAt: now(), expiresAt: new Date(Date.now() + 3_600_000), used: false, usedBy: null }));
  await deny('no friendship requests', () => setDoc(doc(a, 'friendships/alice_anon1'), { uids: ['alice', 'anon1'], status: 'pending', requestedBy: 'anon1', createdAt: now(), updatedAt: now() }));
  await deny('no shares', () => getDocs(query(collection(a, 'shares'), where('toUid', '==', 'anon1'))));
  await deny('no chat', () => getDocs(collection(a, 'conversations/alice_anon1/messages')));
  await deny('no reports', () => setDoc(doc(a, 'reports/anon1_alice'), { reporterUid: 'anon1', targetUid: 'alice', shareId: null, reason: 'spam', createdAt: now() }));
  await deny('no support tickets', () => setDoc(doc(a, 'tickets/tkanon000001'), { uid: 'anon1', name: 'X', kind: 'support', category: 'bug', subject: 's', status: 'open', createdAt: now(), updatedAt: now(), lastFrom: 'user', appVersion: '0' }));
  await deny('no signals', () => setDoc(doc(a, 'signals/anon1'), { updatedAt: now() }));
  await deny('no blocks', () => setDoc(doc(a, 'users/anon1/blocks/alice'), { at: now() }));
  await deny('no live location', () => getDoc(doc(a, 'liveShares/alice_anon1')));
  await deny('no admin data', () => getDocs(collection(a, 'users')));
  await deny('no admin log', () => getDocs(collection(a, 'adminLog')));
  await deny('no app control', () => setDoc(doc(a, 'config/app'), { maintenance: true }));
  await allow('app control is public to read', () => getDoc(doc(a, 'config/app')));
});

test('the watch keeps what it needs', async () => {
  const w = anon('watch1');
  const soon = new Date(Date.now() + 5 * 60_000);
  await allow('offers a link code', () => setDoc(doc(w, 'watchLinks/K7M24Q'), { watchUid: 'watch1', model: 'Galaxy Watch8', createdAt: now(), expiresAt: soon }));
  await allow('reads its own code', () => getDoc(doc(w, 'watchLinks/K7M24Q')));
  await allow('asks whether it is linked', () => getDoc(doc(w, 'watchAdmins/watch1')));
  await allow('drops its code', () => deleteDoc(doc(w, 'watchLinks/K7M24Q')));
  await seed('watchLinks/K7M24R', { watchUid: 'watch1', model: 'Galaxy Watch8', createdAt: new Date(), expiresAt: soon });
  await allow('a person admin links it', () => setDoc(doc(google('owner'), 'watchAdmins/watch1'), { linkedBy: 'owner', linkedAt: now(), code: 'K7M24R', model: 'Galaxy Watch8' }));
  await allow('linked: reads profiles', () => getDocs(collection(w, 'users')));
  await allow('linked: reads one profile', () => getDoc(doc(w, 'users/alice')));
  await allow('linked: reads reports', () => getDocs(collection(w, 'reports')));
  await allow('linked: decides a report', () => updateDoc(doc(w, 'reports/bob_alice'), { status: 'resolved', handledAt: now(), handledBy: 'watch1' }));
  await allow('linked: reads tickets', () => getDoc(doc(w, 'tickets/tkalice0001')));
  await allow('linked: writes the admin log', () => setDoc(doc(w, 'adminLog/l1'), { at: now(), by: 'watch1', what: 'x', area: 'control', target: 'app' }));
  await deny('linked: still no profile of its own', () => setDoc(doc(w, 'users/watch1'), { displayName: 'W', createdAt: now(), updatedAt: now() }));
  await deny('linked: still no invites', () => getDoc(doc(w, 'invites/ABCDEFGHJKLM')));
  await deny('another anonymous account reads nothing', () => getDocs(collection(anon('anon2'), 'users')));
  await allow('the watch unlinks itself', () => deleteDoc(doc(w, 'watchAdmins/watch1')));
  await deny('after that it reads nothing', () => getDocs(collection(w, 'users')));
});

test('retired game rooms remain denied even when legacy documents exist', async () => {
  const room = 'retired-room';
  const paths = [
    `quanRooms/${room}`,
    `quanInvites/${room}_bob`,
    `quanRooms/${room}/members/alice`,
    `quanRooms/${room}/live/state`,
    `quanRooms/${room}/actions/old-action`,
    `quanRooms/${room}/voice/old-clip`,
    `quanRooms/${room}/signals/old-signal`,
  ];
  for (const path of paths) {
    await seed(path, { owner: 'alice', uid: 'bob', room, from: 'alice', to: 'bob' });
  }
  for (const uid of ['alice', 'bob']) {
    for (const path of paths) {
      await deny(`${uid} cannot read retired data: ${path}`, () => getDoc(doc(google(uid), path)));
      await deny(`${uid} cannot write retired data: ${path}`, () => setDoc(doc(google(uid), path), { owner: uid }));
    }
  }
});

test('a Google account keeps working', async () => {
  const g = google('carol');
  await allow('creates a profile', () => setDoc(doc(g, 'users/carol'), { displayName: 'Carol', createdAt: now(), updatedAt: now() }));
  await allow('reads an invite by code', () => getDoc(doc(g, 'invites/ABCDEFGHJKLM')));
  await allow('writes signals', () => setDoc(doc(g, 'signals/carol'), { updatedAt: now() }));
});
