const {test} = require('node:test');
const assert = require('node:assert/strict');
const firestorePath = require.resolve('firebase-admin/firestore');
const messagingPath = require.resolve('firebase-admin/messaging');
let db, sent;
require.cache[firestorePath] = {exports: {...require(firestorePath), getFirestore: () => db}};
require.cache[messagingPath] = {exports: {...require(messagingPath), getMessaging: () => ({
  sendEachForMulticast: async message => {
    sent.push(message);
    return {responses: message.tokens.map(() => ({success: true}))};
  }
})}};
const handlers = require('./index');
const stamp = {toMillis: () => 123000};
const friendship = {uids: ['alice', 'bob'], status: 'accepted', inviterUid: 'alice', inviteeUid: 'bob',
  inviterName: 'Alice', inviteeName: 'Bob', updatedAt: stamp};

function use(records) {
  sent = [];
  const row = data => ({get: key => data?.[key], exists: data != null});
  const ref = path => ({get: async () => row(records[path]), path});
  db = {
    doc: ref,
    getAll: async (...refs) => Promise.all(refs.map(item => item.get())),
    collection: path => ({
      get: async () => {
        const participant = /^users\/([a-z]+)\/chatDevices$/.exec(path);
        assert.ok(participant);
        return {size: 1, docs: [row({token: participant[1] + '-device'})]};
      }
    })
  };
  return {row, ref};
}

test('chat preview targets only the other unblocked member and labels photo or voice', async () => {
  const pairPath = 'friendships/alice_bob';
  const path = 'conversations/alice_bob/messages/m1';
  for (const message of [{fromUid:'alice', text:'Hello   Bob'}, {fromUid:'alice', text:'', photo: Buffer.from('photo')},
    {fromUid:'alice', text:'', voiceParts: 3}]) {
    const {ref} = use({[pairPath]: friendship, [path]: message});
    await handlers.chatMessageCreated.run({params:{pairId:'alice_bob', messageId:'m1'},data:{ref:ref(path)}});
    assert.equal(sent.length, 1);
    assert.deepEqual(sent[0].tokens, ['bob-device']);
    assert.equal(sent[0].data.actor, 'Alice');
    assert.equal(sent[0].data.eventId, 'chat/alice_bob/m1');
    assert.equal(sent[0].data.preview, message.text ? 'Hello Bob' : '');
    assert.equal(sent[0].data.content, message.photo ? 'photo' : message.voiceParts ? 'voice' : 'text');
  }
  for (const update of [{[path]:{fromUid:'carol'}}, {[path]:{recalled:true,fromUid:'alice'}},
    {[pairPath]:{...friendship,status:'pending'}}, {'users/bob/blocks/alice':{}},
    {'users/alice/blocks/bob':{}}]) {
    const {ref} = use({[pairPath]: friendship, [path]: {fromUid:'alice',text:'private'}, ...update});
    await handlers.chatMessageCreated.run({params:{pairId:'alice_bob', messageId:'m1'},data:{ref:ref(path)}});
    assert.deepEqual(sent, []);
  }
});

test('map photo alerts only new viewers with confirmed friendship and close-friend access', async () => {
  const path = 'mapAlbums/alice/closePins/photo';
  const pin = {viewers: ['bob', 'eve'], name: 'Alice', title: 'Trip'};
  for (const [oldViewers, isClose, count] of [[[], true, 1], [['bob'], true, 0], [[], false, 0]]) {
    const {row, ref} = use({[path]: pin, 'friendships/alice_bob': friendship, 'users/alice/closeFriends/bob': isClose ? {} : null});
    await handlers.mapPhotoShared.run({params:{owner:'alice',circle:'closePins',memory:'photo'},
      data:{before:row({viewers:oldViewers}),after:{...row(pin),ref:ref(path)}}});
    assert.equal(sent.length, count);
    if (count) assert.deepEqual(sent[0].data, {recipient:'bob', kind:'map-photo', key:'alice/photo',
      eventId:'map-photo/alice/photo', actor:'Alice', preview:'Trip'});
  }
});

test('reaction reaches its owner and revoked access suppresses it', async () => {
  const path = 'mapMemoryReactions/alice:photo:bob';
  const reaction = {ownerUid:'alice', fromUid:'bob', memoryId:'photo', emoji:'🔥', circle:'friendsPins', createdAt:stamp};
  for (const [available, same, count] of [[true,false,1], [false,false,0], [true,true,0]]) {
    const {row, ref} = use({[path]:reaction,'friendships/alice_bob':friendship, 'users/bob':{displayName:'Bob'},
      'mapAlbums/alice/friendsPins/photo': {viewers:available ? ['bob'] : []}});
    await handlers.mapReactionChanged.run({params:{reactionId:'alice:photo:bob'},
      data:{before:row(same ? reaction : null),after:{...row(reaction),ref:ref(path)}}});
    assert.equal(sent.length, count);
    if (count) assert.equal(sent[0].data.recipient, 'alice');
  }
});

test('recipient gets a memory share and the correct side gets each friendship event', async () => {
  const path = 'friendships/alice_bob';
  const sharePath = 'shares/x';
  const share = {fromUid:'alice',toUid:'bob',fromName:'Alice',title:'Trip'};
  const {ref} = use({[path]:friendship,[sharePath]:share});
  await handlers.sharedMemoryCreated.run({params:{shareId:'x'},data:{ref:ref(sharePath)}});
  assert.equal(sent[0].data.recipient, 'bob');
  for (const [status, target, kind] of [['pending','alice','friend-request'],['accepted','bob','friend-accepted']]) {
    const next = {...friendship, status};
    const {row,ref} = use({[path]:next});
    await handlers.friendshipActivity.run({params:{pairId:'alice_bob'},
      data:{before:row(status === 'accepted' ? {status:'pending'} : null),after:{...row(next),ref:ref(path)}}});
    assert.deepEqual(sent.map(message => [message.data.kind,message.data.recipient]), [[kind,target]]);
  }
});
