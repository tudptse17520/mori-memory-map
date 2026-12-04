// 2026-11-12 reactions, replies, chat photos, message reactions: emulator tests for firebase/firestore.rules (project
// demo-mori-social on the Firestore emulator 127.0.0.1:8080; a separate project id, so no app data is touched).
//   MORI_RULES=<repo>/firebase/firestore.rules MORI_OUT=<file>.json node --test social-rules.test.mjs
import { test, before, after, beforeEach } from 'node:test';
import { readFileSync, writeFileSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, getDoc, getDocs, collection, query, where, writeBatch, setDoc, updateDoc, deleteDoc, serverTimestamp, deleteField, Bytes } = require('firebase/firestore');

let env;
const results = [];
before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-social',
    firestore: { rules: readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8'), host: '127.0.0.1', port: 8080 },
  });
});
after(async () => {
  await env.cleanup();
  const failed = results.filter((r) => !r.pass).length;
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify({ cases: results.length, failed, results }, null, 1));
});
beforeEach(async () => { await env.clearFirestore(); });

async function check(expect, rule, name, op) {
  let pass = true;
  try { await (expect === 'allow' ? assertSucceeds(op()) : assertFails(op())); } catch (e) { pass = false; }
  results.push({ rule, name, expect, pass });
  if (!pass) throw new Error(`expected ${expect}: ${rule} / ${name}`);
}
const allow = (...a) => check('allow', ...a);
const deny = (...a) => check('deny', ...a);

const A = 'alice', B = 'bob', C = 'carol';
const AB = 'alice_bob';
const db = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const seed = (path, data) => env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), path), data));
const friends = (pairId, status = 'accepted') => seed(`friendships/${pairId}`, { uids: pairId.split('_'), status });
const share = () => seed('shares/s1', { fromUid: A, toUid: B, pairId: AB, fromName: 'Alice', title: 'Đà Lạt', note: null,
  capturedAt: 1, placeName: null, hidden: false, createdAt: new Date() });
const reaction = (uid, emoji = '❤️', extra = {}) => ({ fromUid: uid, emoji, createdAt: serverTimestamp(), ...extra });

test('map pins require the selected viewer and current circle membership', async () => {
  await friends(AB);
  await friends('alice_carol');
  await seed('users/alice/closeFriends/bob', { createdAt: new Date() });
  const pin = (uid, circle) => doc(db(uid), `mapAlbums/alice/${circle}/first`);
  const data = { viewers: [B], location: { lat: 11, lon: 106 }, capturedAt: 1, name: 'Alice', title: null, place: null };
  await assertSucceeds(setDoc(pin(A, 'friendsPins'), data));
  await assertSucceeds(getDocs(query(collection(db(B), 'mapAlbums/alice/friendsPins'), where('viewers', 'array-contains', B))));
  await assertFails(getDoc(pin(C, 'friendsPins')));
  await assertFails(setDoc(pin(B, 'friendsPins'), data));
  await assertFails(setDoc(pin(A, 'friendsPins'), { ...data, location: { lat: 100, lon: 0 } }));
  await assertSucceeds(setDoc(pin(A, 'closePins'), { ...data, viewers: [B, C] }));
  await assertSucceeds(getDoc(pin(B, 'closePins')));
  await assertFails(getDoc(pin(C, 'closePins')));
  await assertSucceeds(deleteDoc(doc(db(A), 'users/alice/closeFriends/bob')));
  await assertFails(getDoc(pin(B, 'closePins')));
  await assertSucceeds(deleteDoc(pin(A, 'friendsPins')));
  await assertSucceeds(deleteDoc(pin(A, 'closePins')));
});

test('a location-free publication has an audience and private, deduplicated view receipts', async () => {
  await friends(AB);
  await friends('alice_carol');
  const publication = (uid, circle = 'friendsPins') => doc(db(uid), `mapAlbums/alice/${circle}/photo`);
  const receipt = (uid, viewer = B) => doc(db(uid), 'publishedMemoryViews', `alice:photo:${viewer}`);
  const photo = Bytes.fromUint8Array(new Uint8Array([1, 2, 3]));
  const post = { viewers: [B], name: 'Alice', capturedAt: 1, title: null, place: null, photo };
  const view = (actor = B, circle = 'friendsPins') => ({
    ownerUid: A, fromUid: actor, memoryId: 'photo', circle, viewedAt: serverTimestamp(),
  });
  await assertSucceeds(setDoc(publication(A), post));
  await assertFails(setDoc(publication(A), { ...post, place: 'Private place' }));
  const { photo: unused, ...withoutPhoto } = post;
  await assertFails(setDoc(publication(A), withoutPhoto));
  const received = await assertSucceeds(getDoc(publication(B)));
  if ('location' in received.data() || received.data().place !== null) throw new Error('location leaked');
  await assertFails(getDoc(publication(C)));
  const publicationReaction = (actor) => ({
    ownerUid: A, fromUid: actor, memoryId: 'photo', circle: 'friendsPins', emoji: '❤️', createdAt: serverTimestamp(),
  });
  await assertSucceeds(setDoc(doc(db(B), 'mapMemoryReactions', 'alice:photo:bob'), publicationReaction(B)));
  await assertFails(setDoc(doc(db(C), 'mapMemoryReactions', 'alice:photo:carol'), publicationReaction(C)));
  const replyPath = `conversations/${AB}/messages/publication-reply`;
  await assertSucceeds(setDoc(doc(db(B), replyPath), {
    fromUid: B, text: 'Đẹp quá!', shareId: 'mappin_photo', createdAt: serverTimestamp(),
  }));
  const reply = await assertSucceeds(getDoc(doc(db(A), replyPath)));
  if (reply.data().shareId !== 'mappin_photo') throw new Error('publication reply lost its reference');
  await assertFails(setDoc(receipt(A, A), view(A)));
  await assertFails(setDoc(receipt(C, C), view(C)));
  await assertFails(setDoc(receipt(C), view(B)));
  await assertSucceeds(setDoc(receipt(B), view()));
  await assertSucceeds(setDoc(receipt(B), view()));
  const list = (uid, field) => getDocs(query(collection(db(uid), 'publishedMemoryViews'), where(field, '==', A),
    where('memoryId', '==', 'photo')));
  const views = await assertSucceeds(list(A, 'ownerUid'));
  if (views.size !== 1) throw new Error('views were duplicated');
  await assertFails(list(B, 'ownerUid'));
  await assertFails(getDoc(receipt(C)));
  await assertSucceeds(deleteDoc(publication(A)));
  await assertFails(setDoc(receipt(B), view()));
  await assertSucceeds(setDoc(publication(A, 'closePins'), { ...post, viewers: [B, C] }));
  await assertFails(setDoc(receipt(B), view(B, 'closePins')));
  await seed('users/alice/closeFriends/bob', { createdAt: new Date() });
  await assertSucceeds(setDoc(receipt(B), view(B, 'closePins')));
  await assertSucceeds(deleteDoc(doc(db(A), 'users/alice/closeFriends/bob')));
  await assertFails(setDoc(receipt(B), view(B, 'closePins')));
  await assertSucceeds(deleteDoc(receipt(A)));
});

test('map reactions only expose the recipient and author, and respect current pin access', async () => {
  const pin = (circle) => doc(db(A), `mapAlbums/${A}/${circle}/first`);
  const users = [B, C];
  const pinData = { viewers: users, location: { lat: 11, lon: 106 }, capturedAt: 1, name: 'Alice', title: null, place: null };
  const reactionDoc = (uid, actor = B) => doc(db(uid), 'mapMemoryReactions', `${A}:first:${actor}`);
  const row = (uid, circle = 'friendsPins', override = {}) => ({
    ownerUid: A, fromUid: uid, memoryId: 'first', emoji: '❤️', circle, createdAt: serverTimestamp(), ...override,
  });
  const by = (uid, field, value) => getDocs(query(collection(db(uid), 'mapMemoryReactions'), where(field, '==', value)));
  await friends(AB);
  await friends('alice_carol');
  await assertSucceeds(setDoc(pin('friendsPins'), pinData));
  await assertSucceeds(setDoc(reactionDoc(B), row(B)));
  await assertSucceeds(setDoc(reactionDoc(C, C), row(C)));
  await assertSucceeds(getDoc(reactionDoc(A)));
  await assertSucceeds(getDoc(reactionDoc(B)));
  await assertFails(getDoc(reactionDoc(C)));
  await assertFails(getDoc(reactionDoc(null)));
  await assertSucceeds(by(A, 'ownerUid', A));
  await assertSucceeds(by(B, 'fromUid', B));
  await assertFails(by(C, 'ownerUid', A));
  await assertFails(getDocs(collection(db(A), 'mapMemoryReactions')));
  await assertFails(setDoc(reactionDoc(C), row(B)));
  await assertFails(setDoc(reactionDoc(A, A), row(A)));
  await assertFails(setDoc(reactionDoc(B), row(B, 'friendsPins', { emoji: '0'.repeat(33) })));
  await assertFails(setDoc(reactionDoc(B), row(B, 'friendsPins', { createdAt: new Date(0) })));
  await assertFails(setDoc(reactionDoc(B), row(B, 'friendsPins', { location: pinData.location })));
  await assertSucceeds(updateDoc(pin('friendsPins'), { viewers: [C] }));
  await assertFails(setDoc(reactionDoc(B), row(B)));
  await assertSucceeds(deleteDoc(reactionDoc(B)));
  await assertSucceeds(deleteDoc(reactionDoc(A, C)));
  await assertSucceeds(setDoc(pin('closePins'), pinData));
  await assertFails(setDoc(reactionDoc(B), row(B, 'closePins')));
  await seed('users/alice/closeFriends/bob', { createdAt: new Date() });
  await assertSucceeds(setDoc(reactionDoc(B), row(B, 'closePins')));
  await assertSucceeds(deleteDoc(pin('closePins')));
  await assertFails(setDoc(reactionDoc(B), row(B, 'closePins')));
  await assertSucceeds(deleteDoc(reactionDoc(A)));
});

test('reactions on a share', async () => {
  await friends(AB);
  await share();
  const r = (uid, who = uid) => doc(db(uid), `shares/s1/reactions/${who}`);
  await allow('reactions', 'the recipient reacts', () => setDoc(r(B), reaction(B)));
  await allow('reactions', 'the sender reacts too', () => setDoc(r(A), reaction(A, '😂')));
  await allow('reactions', 'the sender reads them', () => getDoc(r(A, B)));
  await allow('reactions', 'the recipient changes theirs', () => setDoc(r(B), reaction(B, '🫶')));
  await deny('reactions', 'an outsider reads', () => getDoc(r(C, B)));
  await deny('reactions', 'an outsider reacts', () => setDoc(r(C), reaction(C)));
  await deny('reactions', 'in someone else\'s name', () => setDoc(r(B, A), reaction(B)));
  await deny('reactions', 'a wrong author field', () => setDoc(r(B), reaction(A)));
  await deny('reactions', 'empty emoji', () => setDoc(r(B), reaction(B, '')));
  await deny('reactions', 'too long', () => setDoc(r(B), reaction(B, 'x'.repeat(33))));
  await deny('reactions', 'extra fields', () => setDoc(r(B), reaction(B, '❤️', { note: 'hi' })));
  await deny('reactions', 'client time', () => setDoc(r(B), { fromUid: B, emoji: '❤️', createdAt: new Date() }));
  await deny('reactions', 'the recipient cannot remove the sender\'s', () => deleteDoc(r(B, A)));
  await allow('reactions', 'the sender clears the recipient\'s before revoking', () => deleteDoc(r(A, B)));
  await allow('reactions', 'one removes their own', () => deleteDoc(r(A)));
  await friends(AB, 'removed');
  await deny('reactions', 'no reaction once no longer friends', () => setDoc(r(B), reaction(B)));
});

test('replies, photos and message reactions', async () => {
  await friends(AB);
  const m = (uid, id) => doc(db(uid), `conversations/${AB}/messages/${id}`);
  const msg = (from, extra = {}) => ({ fromUid: from, text: 'Đẹp quá', createdAt: serverTimestamp(), ...extra });
  await allow('replies', 'a reply names the share', () => setDoc(m(B, 'r1'), msg(B, { shareId: 's1', shareTitle: 'Đà Lạt' })));
  await deny('replies', 'a bad share id', () => setDoc(m(B, 'r2'), msg(B, { shareId: '../x' })));
  await deny('replies', 'a long share title', () => setDoc(m(B, 'r3'), msg(B, { shareId: 's1', shareTitle: 'x'.repeat(201) })));
  const small = Bytes.fromUint8Array(new Uint8Array(1000));
  const big = Bytes.fromUint8Array(new Uint8Array(92161));
  await allow('photos', 'a photo without words', () => setDoc(m(A, 'p1'), msg(A, { text: '', photo: small })));
  await deny('photos', 'too big a photo', () => setDoc(m(A, 'p2'), msg(A, { photo: big })));
  await deny('photos', 'no words and no photo', () => setDoc(m(A, 'p3'), msg(A, { text: '' })));
  await deny('photos', 'not bytes', () => setDoc(m(A, 'p4'), msg(A, { photo: 'abc' })));
  await allow('message reactions', 'the friend reacts', () => updateDoc(m(B, 'p1'), { [`reactions.${B}`]: '❤️' }));
  await allow('message reactions', 'the sender reacts to their own', () => updateDoc(m(A, 'p1'), { [`reactions.${A}`]: '😂' }));
  await deny('message reactions', 'in someone else\'s name', () => updateDoc(m(B, 'p1'), { [`reactions.${A}`]: '👍' }));
  await deny('message reactions', 'too long', () => updateDoc(m(B, 'p1'), { [`reactions.${B}`]: 'x'.repeat(33) }));
  await deny('message reactions', 'no other edits', () => updateDoc(m(B, 'p1'), { text: 'sửa' }));
  await deny('message reactions', 'an outsider', () => updateDoc(m(C, 'p1'), { [`reactions.${C}`]: '❤️' }));
  await allow('message reactions', 'taken back', () => updateDoc(m(B, 'p1'), { [`reactions.${B}`]: deleteField() }));
});


test('invite logo follows the sender and exposes only the artwork', async () => {
  const code = 'ABCDEFGH2345';
  const parent = 'invites/' + code;
  const appearance = parent + '/appearance/plus';
  const sender = db(A);
  const guest = db(null);
  const badge = () => getDoc(doc(guest, appearance));
  const valid = { inviterUid: A, inviterName: 'Alice', createdAt: serverTimestamp(),
    expiresAt: new Date(Date.now() + 3_600_000), used: false, usedBy: null };
  const batch = writeBatch(sender);
  batch.set(doc(sender, parent), valid);
  batch.set(doc(sender, appearance), { edition: 'plus' });
  await assertSucceeds(batch.commit());
  await assertFails(badge());
  await seed('users/' + A, { plusBadge: false });
  await seed('users/' + B, { plusBadge: true });
  await assertFails(badge());
  await seed('users/' + A, { plusBadge: true });
  await assertSucceeds(badge());
  await assertFails(getDoc(doc(guest, parent)));
  await assertFails(getDoc(doc(guest, 'users/' + A)));
  await assertFails(getDocs(collection(guest, parent + '/appearance')));
  await assertFails(setDoc(doc(db(B), appearance), { edition: 'plus' }));
  await assertFails(setDoc(doc(sender, appearance), { edition: 'plus', name: 'Alice' }));
  await seed(parent, { ...valid, used: true });
  await assertFails(badge());
  await seed(parent, { ...valid, expiresAt: new Date(0) });
  await assertFails(badge());
  const remove = writeBatch(sender);
  remove.delete(doc(sender, appearance));
  remove.delete(doc(sender, parent));
  await assertSucceeds(remove.commit());
  await assertFails(badge());
  // Older invitations have no appearance document. Account cleanup can still delete the pair.
  await seed(parent, valid);
  const legacy = writeBatch(sender);
  legacy.delete(doc(sender, appearance));
  legacy.delete(doc(sender, parent));
  await assertSucceeds(legacy.commit());
});
