import { after, before, beforeEach, test } from 'node:test';
import { readFileSync } from 'node:fs';
import { initializeTestEnvironment, assertFails, assertSucceeds } from '@firebase/rules-unit-testing';
import { Bytes, arrayUnion, collection, deleteDoc, deleteField, doc, getDoc, getDocs, query, serverTimestamp, setDoc, updateDoc, where, writeBatch } from 'firebase/firestore';

const ID = 'g1234567890123456789';
const MSG = 'm1234567890123456789';
const OLD = 'm9876543210987654321';
let env;
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-mori-group-chats', firestore: {
    host: '127.0.0.1', port: 8080,
    rules: readFileSync(process.env.MORI_RULES || new URL('../firestore.rules', import.meta.url), 'utf8'),
  } });
});
beforeEach(async () => env.clearFirestore());
after(async () => env?.cleanup());

const db = uid => env.authenticatedContext(uid).firestore();
const room = db => doc(db, 'groupChats', ID);
const invites = (db, who) => doc(db, 'groupChatInvites', ID + ':' + who);
const message = (db, id = MSG) => doc(db, 'groupChats', ID, 'messages', id);
const readd = (db, user) => doc(db, 'groupChatReaddBlocks', ID + ':' + user);
const record = (db, user, post = MSG) => doc(db, 'groupChatReactionRecords', [ID, post, user].join(':'));
const stamp = () => serverTimestamp();
const bytes = n => Bytes.fromUint8Array(new Uint8Array(n));
const member = name => ({ name, joinedAt: stamp() });
const display = uid => uid[0].toUpperCase() + uid.slice(1);
const alice = (who = 'bob') => ({
  name: 'Nhóm thử', owner: 'alice', memberIds: ['alice', who],
  members: { alice: member('Alice'), [who]: member(display(who)) }, moderators: [],
  createdAt: stamp(), membersCanInvite: true, membersCanWrite: true, showHistory: false, pinnedMessage: null,
});
const invitation = (to, from = 'alice') => ({
  roomId: ID, roomName: 'Nhóm thử', targetUid: to, fromUid: from, fromName: from === 'alice' ? 'Alice' : 'Bob',
  createdAt: stamp(),
});
const text = (author, fromUid, text = 'Chào cả nhóm') =>
  ({ fromUid, author, text, createdAt: stamp(), editedAt: null, replyTo: null, reactions: {} });
const readdData = uid => ({ roomId: ID, uid, createdAt: stamp() });

async function connect(a, b) {
  const uids = [a, b].sort();
  await env.withSecurityRulesDisabled(async ctx => {
    const admin = ctx.firestore();
    await setDoc(doc(admin, 'friendships', uids.join('_')), { uids, status: 'accepted' });
    await Promise.all(uids.map(uid => setDoc(doc(admin, 'users', uid), { displayName: display(uid) })));
  });
}

function join(user, extra = {}) {
  const theirs = db(user);
  const batch = writeBatch(theirs);
  batch.update(room(theirs), { memberIds: arrayUnion(user), ['members.' + user]: member(display(user)), ...extra });
  batch.delete(invites(theirs, user));
  return batch.commit();
}

function react(user, emoji, post = MSG) {
  const mine = db(user);
  const batch = writeBatch(mine);
  batch.update(message(mine, post), { ['reactions.' + user]: emoji ?? deleteField() });
  if (emoji) batch.set(record(mine, user, post), { roomId: ID, messageId: post, fromUid: user });
  else batch.delete(record(mine, user, post));
  return batch.commit();
}

test('creation requires at least two confirmed participants and adds the selected friend immediately', async () => {
  await connect('alice', 'bob');
  const a = db('alice');
  await assertFails(setDoc(room(a), { ...alice(), memberIds: ['alice'], members: { alice: member('Alice') } }));
  await assertFails(setDoc(room(a), alice('carol')));
  await assertFails(setDoc(room(a), { ...alice(), members: { alice: member('Alice'), bob: member('Impostor') } }));
  await assertSucceeds(setDoc(room(a), alice()));
  await assertSucceeds(getDocs(query(collection(db('bob'), 'groupChats'), where('memberIds', 'array-contains', 'bob'))));
  await assertSucceeds(getDoc(room(db('bob'))));
  await assertFails(getDoc(room(db('carol'))));
  await assertFails(updateDoc(room(a), { memberIds: arrayUnion('carol'), 'members.carol': member('Carol') }));
  await connect('alice', 'carol');
  await assertSucceeds(updateDoc(room(a), { memberIds: arrayUnion('carol'), 'members.carol': member('Carol') }));
  await assertSucceeds(getDoc(room(db('carol'))));
});

test('only an eligible invitee can join, by consuming the invitation in the same write', async () => {
  await connect('alice', 'bob');
  await connect('alice', 'carol');
  const a = db('alice');
  const c = db('carol');
  await assertSucceeds(setDoc(room(a), alice()));
  await assertFails(setDoc(invites(a, 'dave'), invitation('dave')));
  await assertSucceeds(setDoc(invites(a, 'carol'), invitation('carol')));
  await assertFails(getDoc(invites(db('dave'), 'carol')));
  await assertSucceeds(getDocs(query(collection(c, 'groupChatInvites'), where('targetUid', '==', 'carol'))));
  await assertFails(updateDoc(room(c), { memberIds: arrayUnion('carol'), 'members.carol': member('Carol') }));
  await assertFails(join('carol', { owner: 'carol' }));
  await assertSucceeds(join('carol'));
  await assertSucceeds(getDocs(query(collection(c, 'groupChats'), where('memberIds', 'array-contains', 'carol'))));
  await assertFails(setDoc(invites(a, 'carol'), invitation('carol')));
  await assertFails(join('carol'));
});

test('history, authority, membership and reactions are enforced on each read and write', async () => {
  for (const uid of ['bob', 'carol']) await connect('alice', uid);
  await assertSucceeds(setDoc(room(db('alice')), alice()));
  await assertSucceeds(setDoc(message(db('alice'), OLD), text('Alice', 'alice', 'Old text')));
  await assertSucceeds(setDoc(invites(db('alice'), 'carol'), invitation('carol')));
  await assertSucceeds(join('carol'));
  const bob = db('bob');
  const carol = db('carol');
  const a = db('alice');
  const joined = (await assertSucceeds(getDoc(room(carol)))).data().members.carol.joinedAt;
  await assertFails(getDoc(message(carol, OLD)));
  await assertFails(getDocs(collection(carol, 'groupChats', ID, 'messages')));
  await assertSucceeds(getDocs(query(collection(carol, 'groupChats', ID, 'messages'), where('createdAt', '>=', joined))));
  await assertFails(updateDoc(room(bob), { showHistory: true, moderators: ['bob'] }));
  await assertSucceeds(setDoc(message(bob), text('Bob', 'bob')));
  await assertFails(setDoc(message(bob, 'm9876543210987654320'), text('Alice', 'alice')));
  await assertFails(updateDoc(message(a), { text: 'Modified by someone else', editedAt: stamp() }));
  await assertFails(updateDoc(message(a), { 'reactions.alice': '♡' }));
  await assertSucceeds(react('alice', '♡'));
  await assertFails(deleteDoc(record(a, 'alice')));
  await assertFails(updateDoc(message(a), { 'reactions.bob': '♡' }));
  await assertSucceeds(updateDoc(room(a), { membersCanWrite: false, showHistory: true, membersCanInvite: false }));
  await assertSucceeds(getDoc(message(carol, OLD)));
  await assertFails(setDoc(message(bob, 'm9876543210987654320'), text('Bob', 'bob')));
  await connect('bob', 'dave');
  await assertFails(setDoc(invites(bob, 'dave'), invitation('dave', 'bob')));
  await assertSucceeds(updateDoc(room(a), { moderators: ['bob'] }));
  await assertSucceeds(setDoc(invites(bob, 'dave'), invitation('dave', 'bob')));
  await assertSucceeds(updateDoc(room(a), { memberIds: ['alice', 'carol'], 'members.bob': deleteField(), moderators: [] }));
  await assertFails(getDoc(message(bob)));
  await assertFails(deleteDoc(message(bob, OLD)));
  // The account-cleanup exception applies only to the author's own messages.
  await assertSucceeds(deleteDoc(message(bob)));
});

test('declining and blocking revoke an invitation without granting access', async () => {
  await connect('alice', 'bob');
  await connect('alice', 'carol');
  const a = db('alice');
  const carol = db('carol');
  await assertSucceeds(setDoc(room(a), alice()));
  await assertSucceeds(setDoc(invites(a, 'carol'), invitation('carol')));
  await assertSucceeds(deleteDoc(invites(carol, 'carol')));
  await assertFails(join('carol'));
  await assertSucceeds(setDoc(invites(a, 'carol'), invitation('carol')));
  await env.withSecurityRulesDisabled(ctx => setDoc(doc(ctx.firestore(), 'users', 'alice', 'blocks', 'carol'), {}));
  await assertFails(join('carol'));
});

test('a member who leaves can choose to block automatic re-addition', async () => {
  await connect('alice', 'bob');
  const a = db('alice');
  const bob = db('bob');
  await assertSucceeds(setDoc(room(a), alice()));
  await assertFails(setDoc(readd(a, 'bob'), readdData('bob')));
  await assertFails(setDoc(readd(bob, 'bob'), readdData('bob')));
  const batch = writeBatch(bob);
  batch.set(readd(bob, 'bob'), readdData('bob'));
  batch.update(room(bob), { memberIds: ['alice'], 'members.bob': deleteField() });
  await assertSucceeds(batch.commit());
  await assertFails(getDoc(room(bob)));
  await assertFails(setDoc(message(a), text('Alice', 'alice')));
  await assertFails(updateDoc(room(a), { memberIds: arrayUnion('bob'), 'members.bob': member('Bob') }));
  await assertSucceeds(setDoc(invites(a, 'bob'), invitation('bob')));
  await assertSucceeds(join('bob'));
});

test('account cleanup transfers ownership and can remove a former member’s own reaction', async () => {
  await connect('alice', 'bob');
  const a = db('alice');
  const bob = db('bob');
  await assertSucceeds(setDoc(room(a), alice()));
  await assertSucceeds(updateDoc(room(a), { moderators: ['bob'] }));
  await assertSucceeds(setDoc(message(bob), text('Bob', 'bob')));
  await assertSucceeds(react('alice', '♡'));
  await assertSucceeds(setDoc(message(bob, OLD), text('Bob', 'bob', 'Will be recalled')));
  await assertSucceeds(react('alice', '♡', OLD));
  await assertSucceeds(deleteDoc(message(bob, OLD)));
  await assertFails(getDocs(query(collection(bob, 'groupChatReactionRecords'), where('fromUid', '==', 'alice'))));
  await assertFails(updateDoc(room(bob), { memberIds: ['bob'], 'members.alice': deleteField(), owner: 'bob', moderators: [] }));
  await assertSucceeds(updateDoc(room(a), { memberIds: ['bob'], 'members.alice': deleteField(), owner: 'bob', moderators: [] }));
  await assertFails(getDoc(message(a)));
  await assertSucceeds(react('alice', null));
  const missing = await assertSucceeds(getDoc(message(a, OLD)));
  if (missing.exists()) throw new Error('Recalled message still exists');
  await assertSucceeds(deleteDoc(record(a, 'alice', OLD)));
  const stillThere = await assertSucceeds(getDoc(message(bob)));
  if (stillThere.data().reactions.alice != null || stillThere.data().text !== 'Chào cả nhóm') {
    throw new Error('Cleaning the reaction altered another member’s message');
  }
  await assertSucceeds(deleteDoc(room(bob)));
});

test('any member restyles the group; photos, polls, votes, reads and nicknames are validated', async () => {
  await connect('alice', 'bob');
  const a = db('alice');
  const bob = db('bob');
  const eve = db('eve');
  await assertSucceeds(setDoc(room(a), alice()));
  // Look: theme, quick reaction and group photo by any member, nothing else alongside.
  await assertSucceeds(updateDoc(room(bob), { theme: 'dalat_sunset', quick: '🔥' }));
  await assertSucceeds(updateDoc(room(bob), { photo: bytes(1200) }));
  await assertFails(updateDoc(room(bob), { photo: bytes(41000) }));
  await assertFails(updateDoc(room(bob), { theme: 'x'.repeat(40) }));
  await assertFails(updateDoc(room(bob), { quick: '' }));
  await assertFails(updateDoc(room(bob), { theme: 'lotus', name: 'Đổi tên lén' }));
  await assertFails(updateDoc(room(eve), { theme: 'lotus' }));
  // Photo messages: empty text only with a photo, photo size bounded.
  await assertSucceeds(setDoc(message(bob), { ...text('Bob', 'bob', ''), photo: bytes(2000) }));
  await assertFails(setDoc(message(bob, OLD), text('Bob', 'bob', '')));
  await assertFails(setDoc(message(bob, OLD), { ...text('Bob', 'bob', ''), photo: bytes(93000) }));
  // Polls: 2–10 options, votes start empty, each member changes only their own vote within range.
  const poll = { ...text('Alice', 'alice', 'Đi đâu?'), poll: { options: ['Đà Lạt', 'Hội An', 'Huế'], multi: false }, votes: {} };
  await assertFails(setDoc(message(a, OLD), { ...poll, poll: { options: ['Một'], multi: false } }));
  await assertFails(setDoc(message(a, OLD), { ...poll, votes: { alice: [0] } }));
  await assertSucceeds(setDoc(message(a, OLD), poll));
  await assertSucceeds(updateDoc(message(bob, OLD), { 'votes.bob': [1] }));
  await assertFails(updateDoc(message(bob, OLD), { 'votes.bob': [0, 1] }));
  await assertFails(updateDoc(message(bob, OLD), { 'votes.bob': [3] }));
  await assertFails(updateDoc(message(bob, OLD), { 'votes.alice': [0] }));
  await assertSucceeds(updateDoc(message(bob, OLD), { 'votes.bob': deleteField() }));
  await assertFails(updateDoc(message(eve, OLD), { 'votes.eve': [0] }));
  await assertFails(updateDoc(message(bob), { 'votes.bob': [0] }));
  // Reads: own marker only, stamped by the server; visible to members.
  await assertSucceeds(setDoc(doc(bob, 'groupChats', ID, 'reads', 'bob'), { at: stamp() }));
  await assertFails(setDoc(doc(bob, 'groupChats', ID, 'reads', 'alice'), { at: stamp() }));
  await assertFails(setDoc(doc(eve, 'groupChats', ID, 'reads', 'eve'), { at: stamp() }));
  await assertSucceeds(getDoc(doc(a, 'groupChats', ID, 'reads', 'bob')));
  await assertFails(getDoc(doc(eve, 'groupChats', ID, 'reads', 'bob')));
  // Nicknames: any member names a current member, 1–40 characters.
  const nick = value => ({ nick: value, by: 'alice', at: stamp() });
  await assertSucceeds(setDoc(doc(a, 'groupChats', ID, 'nicknames', 'bob'), nick('Bốp')));
  await assertFails(setDoc(doc(a, 'groupChats', ID, 'nicknames', 'carol'), nick('Ca')));
  await assertFails(setDoc(doc(a, 'groupChats', ID, 'nicknames', 'bob'), nick('x'.repeat(41))));
  await assertFails(setDoc(doc(a, 'groupChats', ID, 'nicknames', 'bob'), { ...nick('Bốp'), by: 'bob' }));
  await assertFails(getDoc(doc(eve, 'groupChats', ID, 'nicknames', 'bob')));
  await assertSucceeds(deleteDoc(doc(bob, 'groupChats', ID, 'nicknames', 'bob')));
});
