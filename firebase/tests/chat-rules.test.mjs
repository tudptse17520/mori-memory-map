// 2026-11-04 chat: emulator tests for conversations/{pairId}/messages in firebase/firestore.rules (project demo-mori-chat,
// Firestore emulator 127.0.0.1:8080; a separate project id, so the app's emulator data is not touched).
//   MORI_RULES=<draft> MORI_OUT=<repo>/evidence/ui17/L/rules-draft-test.json node --test rules-draft.test.mjs
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, getDoc, setDoc, updateDoc, deleteDoc, Bytes, onSnapshot, serverTimestamp, runTransaction } = require('firebase/firestore');

let env;
const results = [];
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-chat',
    firestore: { rules: readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(async () => {
  await env.cleanup();
  const failed = results.filter((r) => !r.pass).length;
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify({ cases: results.length, failed, results }, null, 1));
});
beforeEach(async () => { await env.clearFirestore(); });

async function allow(rule, name, op) {
  let pass = true;
  try { await assertSucceeds(op()); } catch (e) { pass = false; }
  results.push({ rule, name, expect: 'allow', pass });
  if (!pass) throw new Error(`expected allow: ${rule} / ${name}`);
}
async function deny(rule, name, op) {
  let pass = true;
  try { await assertFails(op()); } catch (e) { pass = false; }
  results.push({ rule, name, expect: 'deny', pass });
  if (!pass) throw new Error(`expected deny: ${rule} / ${name}`);
}

const A = 'alice', B = 'bob', C = 'carol';
const AB = 'alice_bob', AC = 'alice_carol';
const db = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data));
const friends = (pairId, status = 'accepted') => seed(`friendships/${pairId}`, { uids: pairId.split('_'), status });
const now = () => ({ createdAt: serverTimestamp() });
const message = (from, extra = {}) => ({ fromUid: from, text: 'Chào', createdAt: serverTimestamp(), ...extra });
const report = (extra = {}) => ({ reporterUid: A, targetUid: B, shareId: null, reason: 'spam', createdAt: serverTimestamp(), ...extra });

test('messages', async () => {
  await friends(AB);
  await friends(AC, 'pending');
  const m = (uid, id, pair = AB) => doc(db(uid), `conversations/${pair}/messages/${id}`);
  await allow('messages', 'a friend sends', () => setDoc(m(A, 'm1'), message(A)));
  await allow('messages', 'the other friend reads', () => getDoc(m(B, 'm1')));
  await deny('messages', 'an outsider reads', () => getDoc(m(C, 'm1')));
  await deny('messages', 'an outsider writes', () => setDoc(m(C, 'm2'), message(C)));
  await deny('messages', 'not in the friend\'s name', () => setDoc(m(A, 'm3'), message(B)));
  await deny('messages', 'pending friendship', () => setDoc(m(A, 'm4', AC), message(A)));
  await deny('messages', 'empty text', () => setDoc(m(A, 'm5'), message(A, { text: '' })));
  await deny('messages', 'too long', () => setDoc(m(A, 'm6'), message(A, { text: 'x'.repeat(2001) })));
  await deny('messages', 'no edits', () => updateDoc(m(A, 'm1'), { text: 'sửa' }));
  await deny('messages', 'the other friend cannot delete it', () => deleteDoc(m(B, 'm1')));
  const quote = m(B, 'quote');
  const sendReply = () => runTransaction(quote.firestore, async tx => {
    if (!(await tx.get(quote)).exists()) tx.set(quote, message(B, { replyTo: 'm1' }));
  });
  await allow('messages', 'quote an existing message', sendReply);
  await allow('messages', 'retry the acknowledged reply', sendReply);
  await allow('messages', 'both friends can read the reply', () => getDoc(m(A, 'quote')));
  await seed(`conversations/${AC}/messages/elsewhere`, { fromUid: A, text: 'hello', createdAt: new Date() });
  await deny('messages', 'reference from another conversation', () => setDoc(m(B, 'q2'), message(B, { replyTo: 'elsewhere' })));
  await deny('messages', 'missing original', () => setDoc(m(B, 'q3'), message(B, { replyTo: 'missing' })));
  await deny('messages', 'change reply target', () => updateDoc(m(B, 'quote'), { replyTo: 'm2' }));
  await allow('messages', 'the sender deletes it', () => deleteDoc(m(A, 'm1')));
  await allow('messages', 'the friend can reply', () => setDoc(m(B, 'm8'), message(B)));
  await deny('messages', 'signed out', () => getDoc(doc(db(null), `conversations/${AB}/messages/m8`)));
});


test('private deletion and sender-only recall', async () => {
  await friends(AB);
  const sender = db(A), recipient = db(B);
  const path = 'conversations/' + AB + '/messages/m1';
  const mask = 'users/' + B + '/hiddenMessages/' + AB + ':m1';
  const data = { pairId: AB, messageId: 'm1' };
  await assertSucceeds(setDoc(doc(sender, path), message(A)));
  await assertFails(setDoc(doc(sender, mask), data));
  await assertSucceeds(setDoc(doc(recipient, mask), data));
  await assertSucceeds(setDoc(doc(recipient, mask), data));
  await assertFails(getDoc(doc(sender, mask)));
  await assertSucceeds(getDoc(doc(sender, path)));
  const reply = (who, user) => setDoc(doc(who, 'conversations/' + AB + '/messages/reply' + user),
    message(user, { replyTo: 'm1' }));
  await assertFails(reply(recipient, B));
  await assertSucceeds(reply(sender, A));
  const original = (await getDoc(doc(sender, path))).data();
  const recalled = { fromUid: A, recalled: true, createdAt: original.createdAt };
  await assertFails(setDoc(doc(recipient, path), recalled));
  await assertFails(setDoc(doc(sender, path), { ...recalled, text: 'still visible' }));
  await assertSucceeds(setDoc(doc(sender, path), recalled));
  await assertSucceeds(setDoc(doc(sender, path), recalled));
  await assertFails(setDoc(doc(sender, 'conversations/' + AB + '/messages/late'), message(A, {replyTo: 'm1'})));
  await assertFails(updateDoc(doc(recipient, path), { 'reactions.bob': '👍' }));
  await assertSucceeds(deleteDoc(doc(recipient, mask)));
});

test('blocking keeps private history readable and stops replies and reactions in both directions', async () => {
  await friends(AB);
  const path = 'conversations/' + AB + '/messages/';
  const first = doc(db(A), path + 'first');
  await assertSucceeds(setDoc(first, message(A)));
  const block = 'users/' + A + '/blocks/' + B;
  await assertSucceeds(setDoc(doc(db(A), block), now()));
  await assertSucceeds(getDoc(first));
  await assertSucceeds(getDoc(doc(db(B), first.path)));
  await assertSucceeds(getDoc(doc(db(B), block)));
  await assertFails(getDoc(doc(db(C), first.path)));
  await assertFails(getDoc(doc(db(C), block)));
  for (const participant of [A, B]) {
    await assertFails(setDoc(doc(db(participant), path + 'new'), message(participant)));
    await assertFails(setDoc(doc(db(participant), path + 'memory'),
      message(participant, { shareId: 'mappin_memory', shareTitle: 'Memory' })));
    await assertFails(updateDoc(doc(db(participant), first.path), { ['reactions.' + participant]: '👍' }));
  }
  await assertSucceeds(deleteDoc(doc(db(A), block)));
  await assertSucceeds(setDoc(doc(db(B), path + 'new'), message(B)));
});

test('a voice note is bounded, belongs to its sender and can be recalled', async () => {
  await friends(AB);
  const audio = Bytes.fromUint8Array(new Uint8Array([1,2,3]));
  const voice = message(A, {text:'',voice:audio,voiceMillis:2150});
  const ref = doc(db(A), 'conversations/'+AB+'/messages/voice');
  await assertSucceeds(setDoc(ref,voice));
  await assertSucceeds(getDoc(doc(db(B),ref.path)));
  await assertFails(getDoc(doc(db(C),ref.path)));
  for(const [i, patch] of [{voiceMillis:0},{voiceMillis:45001},{voice:'bad'},{photo:audio},
      {voice:Bytes.fromUint8Array(new Uint8Array(160001))},{fromUid:B}].entries()) {
    await assertFails(setDoc(doc(db(A),'conversations/'+AB+'/messages/bad'+i),{...voice,...patch}));
  }
  await assertSucceeds(setDoc(ref,{fromUid:A,createdAt:(await getDoc(ref)).data().createdAt,recalled:true}));
});

test('friend sees replacement avatar through an existing listener', {timeout:20000}, async () => {
  await friends(AB);
  const owner = doc(db(A),'users/'+A);
  const picture = n => Bytes.fromUint8Array(new Uint8Array([n]));
  await assertSucceeds(setDoc(owner,{displayName:'An',createdAt:serverTimestamp(),updatedAt:serverTimestamp(),avatar:picture(1),avatarAt:serverTimestamp()}));
  let unsub;
  try {
    await new Promise((resolve,reject)=>{
      let changed=false;
      unsub=onSnapshot(doc(db(B),owner.path),s=>{
        const value=s.data()?.avatar?.toUint8Array()[0];
        if(value===1 && !changed) {
          changed=true;
          updateDoc(owner,{avatar:picture(2),avatarAt:serverTimestamp(),updatedAt:serverTimestamp()}).catch(reject);
        }
        if(value===2) resolve();
      },reject);
    });
  } finally { unsub?.(); }
});

test('device registrations are private and scoped to the signed-in account', async () => {
  const path = 'users/alice/chatDevices/'+'f'.repeat(64);
  const registration = {token:'synthetic-registration-token',updatedAt:serverTimestamp()};
  await assertSucceeds(setDoc(doc(db(A),path),registration));
  await assertFails(getDoc(doc(db(B),path)));
  await assertFails(setDoc(doc(db(B),path),registration));
  await assertFails(setDoc(doc(db(A),path),{...registration,other:'field'}));
  await assertSucceeds(deleteDoc(doc(db(A),path)));
});

test('long voice stays private until sent, then follows recall and hide', async () => {
  await friends(AB);
  const path='users/alice/chatVoiceParts/long_0', msg='conversations/'+AB+'/messages/long';
  const bytes=Bytes.fromUint8Array(new Uint8Array([1,2]));
  const payload={messageId:'long',pairId:AB,index:0,audio:bytes};
  const long=message(A,{text:'',voiceParts:2,voiceMillis:81000});
  await assertFails(setDoc(doc(db(A),msg),long));
  await assertSucceeds(setDoc(doc(db(A),path),payload));
  await assertSucceeds(setDoc(doc(db(A),path),payload));
  await assertFails(getDoc(doc(db(B),path)));
  await assertFails(setDoc(doc(db(B),path),payload));
  await assertFails(setDoc(doc(db(A),msg),long));
  const tailPath='users/alice/chatVoiceParts/long_1';
  const tail={...payload,index:1,audio:Bytes.fromUint8Array(new Uint8Array([3,4]))};
  await assertSucceeds(setDoc(doc(db(A),tailPath),tail));
  await assertSucceeds(setDoc(doc(db(A),msg),long));
  const chunks=await Promise.all([path,tailPath].map(p=>getDoc(doc(db(B),p))));
  if(chunks.flatMap(c=>Array.from(c.data().audio.toUint8Array())).join(',')!=='1,2,3,4') throw Error('bad audio order');
  await assertSucceeds(getDoc(doc(db(B),path)));
  await assertFails(getDoc(doc(db(C),path)));
  await assertFails(updateDoc(doc(db(A),path),{audio:Bytes.fromUint8Array(new Uint8Array([9]))}));
  const mask=doc(db(B),'users/bob/hiddenMessages/'+AB+':long');
  await assertSucceeds(setDoc(mask,{pairId:AB,messageId:'long'}));
  await assertFails(getDoc(doc(db(B),path)));
  await assertSucceeds(deleteDoc(mask));
  const createdAt=(await getDoc(doc(db(A),msg))).data().createdAt;
  await assertSucceeds(setDoc(doc(db(A),msg),{fromUid:A,createdAt,recalled:true}));
  await assertFails(getDoc(doc(db(B),path)));
  await assertSucceeds(deleteDoc(doc(db(A),path)));
});

test('edits within fifteen minutes, read and typing markers, nicknames and active status', async () => {
  await friends(AB);
  const m = (uid, id) => doc(db(uid), `conversations/${AB}/messages/${id}`);
  await allow('edit', 'send', () => setDoc(m(A, 'e1'), message(A)));
  await allow('edit', 'the sender edits', () => updateDoc(m(A, 'e1'), { text: 'Đã sửa', editedAt: serverTimestamp() }));
  await deny('edit', 'the friend edits', () => updateDoc(m(B, 'e1'), { text: 'Không', editedAt: serverTimestamp() }));
  await deny('edit', 'empty text', () => updateDoc(m(A, 'e1'), { text: '', editedAt: serverTimestamp() }));
  await deny('edit', 'other fields', () => updateDoc(m(A, 'e1'), { text: 'x', editedAt: serverTimestamp(), fromUid: B }));
  await allow('edit', 'voice send', () => setDoc(m(A, 'e2'), message(A, { text: '', voice: Bytes.fromUint8Array(new Uint8Array(10)), voiceMillis: 1000 })));
  await deny('edit', 'voice stays as sent', () => updateDoc(m(A, 'e2'), { text: 'chữ', editedAt: serverTimestamp() }));
  const p = (uid, who) => doc(db(uid), `conversations/${AB}/presence/${who}`);
  await allow('presence', 'own read marker', () => setDoc(p(A, A), { readAt: serverTimestamp() }));
  await allow('presence', 'own typing marker', () => updateDoc(p(A, A), { typingAt: serverTimestamp() }));
  await deny('presence', 'someone else\'s marker', () => setDoc(p(A, B), { readAt: serverTimestamp() }));
  await deny('presence', 'a made-up time', () => setDoc(p(B, B), { readAt: new Date(0) }));
  await allow('presence', 'the friend reads it', () => getDoc(p(B, A)));
  await deny('presence', 'an outsider reads it', () => getDoc(p(C, A)));
  const n = (uid, who) => doc(db(uid), `conversations/${AB}/nicknames/${who}`);
  await allow('nickname', 'name the friend', () => setDoc(n(A, B), { nick: 'Bống', by: A, at: serverTimestamp() }));
  await allow('nickname', 'name myself', () => setDoc(n(A, A), { nick: 'An', by: A, at: serverTimestamp() }));
  await deny('nickname', 'an outsider uid', () => setDoc(n(A, C), { nick: 'X', by: A, at: serverTimestamp() }));
  await deny('nickname', 'too long', () => setDoc(n(A, B), { nick: 'x'.repeat(41), by: A, at: serverTimestamp() }));
  await deny('nickname', 'an outsider reads', () => getDoc(n(C, B)));
  const live = (uid, who) => doc(db(uid), `presence/${who}`);
  await allow('active', 'own status', () => setDoc(live(A, A), { activeAt: serverTimestamp() }));
  await allow('active', 'a friend sees it', () => getDoc(live(B, A)));
  await deny('active', 'a stranger does not', () => getDoc(live(C, A)));
  await deny('active', 'not for someone else', () => setDoc(live(B, A), { activeAt: serverTimestamp() }));
  await allow('active', 'switch it off', () => deleteDoc(live(A, A)));
});
