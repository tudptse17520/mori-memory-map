import { test, before, after, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { randomBytes } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import {
  Bytes, collection, deleteDoc, doc, getDocFromServer, getDocsFromServer, runTransaction,
  serverTimestamp, setDoc, updateDoc, writeBatch, query, where, limit,
} from 'firebase/firestore';

const owner = 'alice';
const reader = 'bob';
const stranger = 'charlie';
const pairId = 'alice_bob';
const avatar = Bytes.fromUint8Array(Uint8Array.of(12, 13));
const alice = { name: 'Alice', avatar };
const bob = { name: 'Bob', avatar: null };
let env;
let token;
const db = uid => uid ? env.authenticatedContext(uid).firestore() : env.unauthenticatedContext().firestore();
const tap = actor => doc(actor, 'moriTapSessions', token);
const pair = actor => doc(actor, 'friendships', pairId);
const profile = (actor, uid) => doc(actor, 'users', uid);

function newSession(overrides = {}) {
  return {
    owner, peer: null, ownerPreview: alice, peerPreview: null,
    ownerConfirmed: false, peerConfirmed: false, phase: 'open',
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(), ...overrides,
  };
}

const claim = (actor, peer = reader, peerPreview = bob) =>
  updateDoc(tap(actor), { peer, peerPreview, updatedAt: serverTimestamp() });

const closed = phase => ({ phase, ownerPreview: null, peerPreview: null, updatedAt: serverTimestamp() });
const friendship = () => ({
  uids: [owner, reader], inviterUid: owner, inviteeUid: reader,
  inviterName: 'Alice', inviteeName: 'Bob', inviteCode: token, status: 'accepted',
  createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
});

async function confirm(uid) {
  const actor = db(uid);
  const own = uid === owner ? 'ownerConfirmed' : 'peerConfirmed';
  const other = uid === owner ? 'peerConfirmed' : 'ownerConfirmed';
  const record = () => runTransaction(actor, async tx => {
      const session = (await tx.get(tap(actor))).data();
      if (session.phase === 'connected' || session[own]) return;
      const fields = { [own]: true, updatedAt: serverTimestamp() };
      if (session[other]) {
        tx.set(pair(actor), friendship());
        Object.assign(fields, closed('connected'));
      }
      tx.update(tap(actor), fields);
    });
  try {
    await record();
  } catch (error) {
    if (error.code !== 'permission-denied') throw error;
    const session = (await getDocFromServer(tap(actor))).data();
    if (session.phase === 'connected' || session[own]) return;
    if (!session[other]) throw error;
    await record();
  }
}

before(async () => {
  const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST || '127.0.0.1:8080').split(':');
  env = await initializeTestEnvironment({
    projectId: 'demo-mori-tap', firestore: { host, port: Number(port),
      rules: readFileSync(new URL('../firestore.rules', import.meta.url), 'utf8') },
  });
});
after(async () => { await env?.cleanup(); });
beforeEach(async () => {
  await env.clearFirestore();
  token = randomBytes(24).toString('hex');
  await env.withSecurityRulesDisabled(ctx => {
    const actor = ctx.firestore();
    return Promise.all([
      setDoc(profile(actor, owner), { displayName: 'Alice', avatar, avatarAt: new Date(), birthday: '04-14' }),
      setDoc(profile(actor, reader), { displayName: 'Bob' }),
    ]);
  });
});

async function open() {
  await assertSucceeds(setDoc(tap(db(owner)), newSession()));
}

async function matched() {
  await open();
  await assertSucceeds(claim(db(reader)));
}

test('a token grants a single authenticated blind claim with only the canonical preview', async () => {
  await assertFails(setDoc(tap(db(reader)), newSession()));
  await assertFails(setDoc(tap(db(owner)), newSession({ ownerPreview: { ...alice, birthday: '04-14' } })));
  await assertFails(setDoc(tap(db(owner)), newSession({ createdAt: new Date(Date.now() + 60_000) })));
  await open();
  await assertSucceeds(getDocFromServer(tap(db(owner))));
  await assertFails(getDocFromServer(tap(db(reader))));
  await assertFails(getDocsFromServer(collection(db(owner), 'moriTapSessions')));
  await assertFails(claim(db(null)));
  await assertFails(claim(db(owner), owner, alice));
  await assertFails(claim(db(stranger), reader));
  await assertFails(claim(db(reader), reader, { ...bob, name: 'Alice' }));
  await assertSucceeds(claim(db(reader)));
  await assertFails(claim(db(reader)));
  await assertFails(claim(db(stranger), stranger, bob));
  await assertFails(getDocFromServer(tap(db(stranger))));
  const result = await assertSucceeds(getDocFromServer(tap(db(reader))));
  assert.equal(result.data().ownerPreview.name, 'Alice');
  assert.deepEqual(Object.keys(result.data().ownerPreview).sort(), ['avatar', 'name']);
  await assertFails(getDocFromServer(profile(db(reader), owner)));
});

test('creating a missing own profile and claiming can happen in the same transaction', async () => {
  await open();
  const actor = db(stranger);
  await assertSucceeds(runTransaction(actor, async tx => {
    const own = profile(actor, stranger);
    assert.equal((await tx.get(own)).exists(), false);
    tx.set(own, { displayName: 'Charlie', createdAt: serverTimestamp(), updatedAt: serverTimestamp() });
    tx.update(tap(actor), {
      peer: stranger, peerPreview: { name: 'Charlie', avatar: null }, updatedAt: serverTimestamp(),
    });
  }));
});

test('each person confirms only for themselves and two confirmations commit one friendship', async () => {
  await matched();
  const actor = db(owner);
  await assertFails(updateDoc(tap(actor), { peerConfirmed: true, updatedAt: serverTimestamp() }));
  await assertFails(setDoc(pair(actor), friendship()));
  const early = writeBatch(actor);
  early.set(pair(actor), friendship());
  early.update(tap(actor), { ...closed('connected'), ownerConfirmed: true, peerConfirmed: true });
  await assertFails(early.commit());
  assert.equal((await assertSucceeds(getDocFromServer(pair(actor)))).exists(), false);
  await assertFails(getDocFromServer(pair(db(stranger))));
  await assertSucceeds(confirm(owner));
  assert.equal((await getDocFromServer(pair(actor))).exists(), false);
  await assertFails(updateDoc(tap(db(reader)), { ...closed('connected'), peerConfirmed: true }));
  await assertSucceeds(confirm(reader));
  await assertSucceeds(confirm(owner));
  await assertSucceeds(confirm(reader));
  assert.equal((await getDocFromServer(pair(actor))).exists(), true);
  assert.equal((await getDocFromServer(pair(db(reader)))).data().status, 'accepted');
  const receipt = (await getDocFromServer(tap(actor))).data();
  assert.equal(receipt.phase, 'connected');
  assert.equal(receipt.ownerPreview, null);
  assert.equal(receipt.peerPreview, null);
  await assertFails(claim(db(reader)));
  await assertFails(setDoc(tap(actor), newSession()));
});

test('simultaneous confirmations converge on the canonical pair', async () => {
  await matched();
  await Promise.all([confirm(owner), confirm(reader)]);
  assert.equal((await getDocFromServer(pair(db(owner)))).data().status, 'accepted');
  assert.equal((await getDocFromServer(tap(db(reader)))).data().phase, 'connected');
});

test('a pending or accepted legacy pair is never overwritten by Tap', async () => {
  for (const status of ['pending', 'accepted']) {
    await env.withSecurityRulesDisabled(ctx => setDoc(pair(ctx.firestore()), {
      ...friendship(), status, inviteCode: 'LEGACYCODE12', createdAt: new Date(0),
    }));
    await matched();
    await assertSucceeds(confirm(reader));
    await assertFails(confirm(owner));
    const current = (await getDocFromServer(pair(db(owner)))).data();
    assert.equal(current.status, status);
    assert.equal(current.inviteCode, 'LEGACYCODE12');
    token = randomBytes(24).toString('hex');
  }
});

test('a block or cancellation prevents joining or completing the pair', async () => {
  const actor = db(owner);
  const block = doc(actor, 'users', owner, 'blocks', reader);
  await open();
  await assertSucceeds(setDoc(block, { createdAt: serverTimestamp() }));
  await assertFails(claim(db(reader)));
  await env.withSecurityRulesDisabled(ctx => deleteDoc(doc(ctx.firestore(), block.path)));
  await assertSucceeds(claim(db(reader)));
  await assertSucceeds(confirm(owner));
  await assertSucceeds(setDoc(block, { createdAt: serverTimestamp() }));
  await assertFails(confirm(reader));
  await assertSucceeds(updateDoc(tap(db(reader)), closed('cancelled')));
  assert.equal((await getDocFromServer(tap(actor))).data().phase, 'cancelled');
  await assertFails(claim(db(reader)));
});

test('server time invalidates expired offers and prevents replay after cancellation', async () => {
  await env.withSecurityRulesDisabled(ctx => setDoc(tap(ctx.firestore()),
    newSession({ createdAt: new Date(Date.now() - 65_000) })));
  await assertFails(claim(db(reader)));
  await assertFails(getDocFromServer(tap(db(owner))));
  await assertFails(updateDoc(tap(db(owner)), { ownerConfirmed: true, updatedAt: serverTimestamp() }));
  await assertSucceeds(updateDoc(tap(db(owner)), closed('cancelled')));
  assert.equal((await getDocFromServer(tap(db(owner)))).data().ownerPreview, null);
  await assertFails(setDoc(tap(db(owner)), newSession()));
});

test('bumps carry only a one-use code, an area-and-slot key and the server time, and are never changed', async () => {
  const code = randomBytes(24).toString('hex');
  const bump = id => doc(db(owner), 'moriTapBumps', id);
  const ok = { token: code, key: 'w3gv2-882345', at: serverTimestamp() };
  await assertFails(setDoc(doc(db(null), 'moriTapBumps', 'b1234567890123456789'), ok));
  await assertFails(setDoc(bump('b1234567890123456789'), { ...ok, uid: owner }));
  await assertFails(setDoc(bump('b1234567890123456789'), { ...ok, token: 'short' }));
  await assertFails(setDoc(bump('b1234567890123456789'), { ...ok, key: 'w3gv2' }));
  await assertFails(setDoc(bump('bad-id'), ok));
  await assertSucceeds(setDoc(bump('b1234567890123456789'), ok));
  const near = query(collection(db(reader), 'moriTapBumps'), where('key', 'in', ['w3gv2-882344', 'w3gv2-882345']), limit(20));
  const found = await assertSucceeds(getDocsFromServer(near));
  assert.equal(found.docs[0].data().token, code);
  await assertFails(getDocsFromServer(query(collection(db(reader), 'moriTapBumps'), where('key', '==', 'w3gv2-882345'), limit(50))));
  await assertFails(updateDoc(doc(db(owner), 'moriTapBumps', 'b1234567890123456789'), { key: 'x-1' }));
  await assertFails(deleteDoc(doc(db(owner), 'moriTapBumps', 'b1234567890123456789')));
});
