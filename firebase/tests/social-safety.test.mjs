// Local Firebase Suite only. Uses an isolated demo namespace; no account identifiers or credentials in output.
import { test, before, beforeEach, after } from 'node:test';
import { createRequire } from 'node:module';
import { readFileSync, writeFileSync } from 'node:fs';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, collection, collectionGroup, query, where, setDoc, getDoc, getDocs, updateDoc, deleteDoc,
  writeBatch, serverTimestamp, setLogLevel } = require('firebase/firestore');
setLogLevel('silent');
let env;
const cases = [];
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-mori-ui20-safety',
    firestore: { host: '127.0.0.1', port: 8080, rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') } });
});
beforeEach(async () => env.clearFirestore());
after(async () => {
  if (env) { await env.clearFirestore(); await env.cleanup(); }
  const result = { cases: cases.length, failed: cases.filter(c => !c.pass).length, results: cases };
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify(result, null, 2));
  console.log(JSON.stringify({ cases: result.cases, failed: result.failed }));
});
const A = 'alice', B = 'bob', C = 'carol', AB = 'alice_bob';
const db = uid => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const seed = (path, value) => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(), path), value));
const friend = () => seed('friendships/'+AB, { uids: [A, B], inviterUid: A, inviteeUid: B, status: 'accepted' });
async function check(allowed, name, action) {
  let pass = true;
  try { await (allowed ? assertSucceeds(action()) : assertFails(action())); } catch { pass = false; }
  cases.push({ name, expect: allowed ? 'allow' : 'deny', pass });
  if (!pass) throw new Error('Rule expectation failed: '+name);
}
const allow = (name, fn) => check(true, name, fn), deny = (name, fn) => check(false, name, fn);
const now = () => ({ createdAt: serverTimestamp() });
test('private blocks', async () => {
  const path = `users/${A}/blocks/${B}`;
  await allow('owner creates a block with a private name snapshot', () => setDoc(doc(db(A), path), { ...now(), displayName: 'Test' }));
  await allow('owner reads blocks', () => getDocs(collection(db(A), `users/${A}/blocks`)));
  await deny('blocked user cannot read the private record', () => getDoc(doc(db(B), path)));
  await deny('outsider cannot list blocks', () => getDocs(collection(db(C), `users/${A}/blocks`)));
  await deny('outsider cannot write blocks', () => setDoc(doc(db(B), `users/${A}/blocks/${C}`), now()));
  await deny('no self block', () => setDoc(doc(db(A), `users/${A}/blocks/${A}`), now()));
  await deny('no extra personal fields', () => setDoc(doc(db(A), `users/${A}/blocks/${C}`), { ...now(), note: 'x' }));
  await deny('bounded name snapshot', () => setDoc(doc(db(A), `users/${A}/blocks/${C}`), { ...now(), displayName: 'x'.repeat(61) }));
  await deny('server timestamp required', () => setDoc(doc(db(A), `users/${A}/blocks/${C}`), { createdAt: new Date(0) }));
  await deny('records are immutable', () => updateDoc(doc(db(A), path), { displayName: 'Changed' }));
  await deny('other person cannot unblock', () => deleteDoc(doc(db(B), path)));
  await allow('owner unblocks', () => deleteDoc(doc(db(A), path)));
});
test('close friends are private, acknowledged and require an unblocked accepted pair', async () => {
  await friend();
  const path = `users/${A}/closeFriends/${B}`;
  await allow('accepted friend may be selected', () => setDoc(doc(db(A), path), now()));
  await allow('owner reads close list', () => getDocs(collection(db(A), `users/${A}/closeFriends`)));
  await deny('friend cannot read the list', () => getDoc(doc(db(B), path)));
  await deny('other account cannot select for me', () => setDoc(doc(db(B), `users/${A}/closeFriends/${C}`), now()));
  await deny('stranger cannot be close friend', () => setDoc(doc(db(A), `users/${A}/closeFriends/${C}`), now()));
  await deny('no self selection', () => setDoc(doc(db(A), `users/${A}/closeFriends/${A}`), now()));
  await deny('no extra close list fields', () => updateDoc(doc(db(A), path), { public: true }));
  await allow('owner removes a close friend', () => deleteDoc(doc(db(A), path)));
  await seed(`users/${B}/blocks/${A}`, { createdAt: new Date() });
  await deny('cannot add close friend after either side blocked', () => setDoc(doc(db(A), path), now()));
});
test('block rules cannot be bypassed by keeping the friendship in a modified client', async () => {
  await friend();
  await seed(`users/${A}/blocks/${B}`, { createdAt: new Date() });
  for (const [sender, recipient] of [[A, B], [B, A]]) {
    await deny('no chat from either side of a block', () => setDoc(doc(db(sender), `conversations/${AB}/messages/m1`),
      { fromUid: sender, text: 'Test', createdAt: serverTimestamp() }));
    await deny('no share from either side of a block', () => setDoc(doc(db(sender), 'shares/s1'),
      { fromUid: sender, toUid: recipient, pairId: AB, fromName: 'Test', title: null, note: null, capturedAt: 1,
        placeName: null, hidden: false, createdAt: serverTimestamp() }));
  }
  await seed('users/'+B, { displayName: 'Test' });
  await deny('blocked friend profile cannot be read', () => getDoc(doc(db(A), 'users/'+B)));
  await seed('friendships/'+AB, { uids: [A, B], inviterUid: A, inviteeUid: B, status: 'pending' });
  await deny('pending request cannot be accepted after a block', () => updateDoc(doc(db(A), 'friendships/'+AB),
    { status: 'accepted', updatedAt: serverTimestamp() }));
});
test('blocking is one batch and unblocking never restores a friendship', async () => {
  await friend(); await seed(`users/${A}/closeFriends/${B}`, { createdAt: new Date() });
  await allow('block and remove relationship atomically', async () => {
    const client = db(A), batch = writeBatch(client);
    batch.set(doc(client, `users/${A}/blocks/${B}`), { ...now(), displayName: 'Test' });
    batch.delete(doc(client, `users/${A}/closeFriends/${B}`)); batch.delete(doc(client, 'friendships/'+AB));
    await batch.commit();
  });
  await allow('unblock only removes the private block', () => deleteDoc(doc(db(A), `users/${A}/blocks/${B}`)));
  await deny('unblock cannot recreate accepted friendship', () => setDoc(doc(db(A), 'friendships/'+AB), { uids: [A, B], status: 'accepted' }));
});
test('moderation reports are write once and reveal nothing to the reported user', async () => {
  const report = extra => ({ reporterUid: A, targetUid: B, shareId: null, reason: 'spam', createdAt: serverTimestamp(), ...extra });
  const path = 'reports/'+AB;
  await allow('report with confirmed reason accepted', () => setDoc(doc(db(A), path), report()));
  await deny('reported user cannot read report', () => getDoc(doc(db(B), path)));
  await deny('reporter cannot query moderation queue', () => getDocs(collection(db(A), 'reports')));
  await deny('a report cannot be overwritten', () => setDoc(doc(db(A), path), report({ reason: 'other' })));
  await deny('spoof reporter forbidden', () => setDoc(doc(db(C), 'reports/carol_bob'), report()));
  await deny('self report forbidden', () => setDoc(doc(db(A), 'reports/alice_alice'), report({ targetUid: A })));
  await deny('unrecognized reason forbidden', () => setDoc(doc(db(A), 'reports/alice_carol'), report({ targetUid: C, reason: 'unknown' })));
  await deny('unbounded content reference forbidden', () => setDoc(doc(db(A), 'reports/alice_carol'), report({ targetUid: C, shareId: 'x'.repeat(65) })));
  await deny('extra personal data forbidden', () => setDoc(doc(db(A), 'reports/alice_carol'), report({ targetUid: C, note: 'private' })));
  await deny('anonymous reports forbidden', () => setDoc(doc(db(null), 'reports/alice_carol'), report({ targetUid: C })));
  await allow('content report accepts bounded ID', () => setDoc(doc(db(A), 'reports/alice_carol'), report({ targetUid: C, shareId: 'share_1' })));
});
test('account cleanup finds only its own authored messages after relationships end', async () => {
  await seed(`conversations/${AB}/messages/mine`, { fromUid: A, text: 'Test', createdAt: new Date() });
  await seed(`conversations/${AB}/messages/theirs`, { fromUid: B, text: 'Test', createdAt: new Date() });
  await allow('owner can discover old authored messages for cleanup', () => getDocs(query(collectionGroup(db(A), 'messages'), where('fromUid', '==', A))));
  await deny('cannot discover another author messages', () => getDocs(query(collectionGroup(db(A), 'messages'), where('fromUid', '==', B))));
  await deny('cannot query all conversations', () => getDocs(collectionGroup(db(A), 'messages')));
  await deny('anonymous cleanup forbidden', () => getDocs(query(collectionGroup(db(null), 'messages'), where('fromUid', '==', A))));
  await deny('former friend cannot get old received messages', () => getDoc(doc(db(B), `conversations/${AB}/messages/mine`)));
  await deny('cannot delete a former friend message', () => deleteDoc(doc(db(A), `conversations/${AB}/messages/theirs`)));
  await allow('author can delete an old message', () => deleteDoc(doc(db(A), `conversations/${AB}/messages/mine`)));
});

test('the Mori+ badge is a yes or no on my own profile, readable by friends only', async () => {
  const me = doc(db(A), `users/${A}`);
  await allow('owner creates a profile', () => setDoc(me, { displayName: 'Alice', createdAt: serverTimestamp(), updatedAt: serverTimestamp() }));
  await allow('owner shows the badge', () => updateDoc(me, { plusBadge: true, updatedAt: serverTimestamp() }));
  await allow('owner hides the badge', () => updateDoc(me, { plusBadge: false, updatedAt: serverTimestamp() }));
  await deny('badge must be a boolean', () => updateDoc(me, { plusBadge: 'gold', updatedAt: serverTimestamp() }));
  await deny('nobody else sets my badge', () => updateDoc(doc(db(B), `users/${A}`), { plusBadge: true, updatedAt: serverTimestamp() }));
  await deny('a stranger cannot read it', () => getDoc(doc(db(C), `users/${A}`)));
  await friend();
  await allow('a friend reads it', () => getDoc(doc(db(B), `users/${A}`)));
});
