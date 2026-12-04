const {onDocumentCreated, onDocumentWritten} = require('firebase-functions/v2/firestore');
const {initializeApp} = require('firebase-admin/app');
const {getFirestore} = require('firebase-admin/firestore');
const {getMessaging} = require('firebase-admin/messaging');

initializeApp();

const trigger = document => ({document, retry: true, maxInstances: 3});
const pairIdFor = (a, b) => [a, b].sort().join('_');
const validUid = value => typeof value === 'string' && /^[A-Za-z0-9_-]{1,128}$/.test(value);
const millis = timestamp => timestamp?.toMillis?.() ?? 0;
const clean = (value, limit) => typeof value === 'string' ? value.replace(/\s+/g, ' ').trim().slice(0, limit) : '';

async function unblocked(db, a, b) {
  if (!validUid(a) || !validUid(b) || a === b) return false;
  const blocks = await db.getAll(db.doc(`users/${a}/blocks/${b}`), db.doc(`users/${b}/blocks/${a}`));
  return blocks.every(block => !block.exists);
}

async function accepted(db, a, b) {
  if (!validUid(a) || !validUid(b) || a === b) return false;
  const pair = await db.doc('friendships/' + pairIdFor(a, b)).get();
  const members = pair.get('uids');
  return pair.get('status') === 'accepted' && Array.isArray(members) && members.length === 2 &&
    members.includes(a) && members.includes(b) && await unblocked(db, a, b);
}

async function sendActivity(db, recipient, event) {
  const devices = await db.collection(`users/${recipient}/chatDevices`).get();
  for (let start = 0; start < devices.size; start += 500) {
    const batch = devices.docs.slice(start, start + 500);
    const result = await getMessaging().sendEachForMulticast({
      tokens: batch.map(d => d.get('token')),
      android: {priority: 'high', ttl: 3600000},
      data: {...event, recipient},
    });
    let retry = false;
    await Promise.all(result.responses.map(async (response, i) => {
      if (response.success) return;
      if (['messaging/registration-token-not-registered', 'messaging/invalid-registration-token'].includes(response.error?.code)) {
        await batch[i].ref.delete({lastUpdateTime: batch[i].updateTime}).catch(error => {
          if (error.code !== 9 && error.code !== 5) throw error;
        });
      } else retry = true;
    }));
    if (retry) throw new Error('FCM delivery incomplete');
  }
}

exports.chatMessageCreated = onDocumentCreated(trigger('conversations/{pairId}/messages/{messageId}'), async event => {
  const {pairId, messageId} = event.params;
  if (!event.data) return;
  const db = getFirestore();
  const [pair, message] = await db.getAll(db.doc('friendships/' + pairId), event.data.ref);
  const members = pair.get('uids');
  const sender = message.get('fromUid');
  if (pair.get('status') !== 'accepted' || message.get('recalled') || !Array.isArray(members) ||
      members.length !== 2 || !members.includes(sender) || members[0] === members[1]) return;
  const recipient = members.find(uid => uid !== sender);
  if (!await unblocked(db, sender, recipient)) return;
  const fromInviter = pair.get('inviterUid') === sender;
  const preview = clean(message.get('text'), 280);
  const content = !preview && (message.get('voice') || message.get('voiceParts')) ? 'voice' :
    !preview && message.get('photo') ? 'photo' : 'text';
  await sendActivity(db, recipient, {kind: 'chat', key: pairId, eventId: `chat/${pairId}/${messageId}`,
    actor: clean(pair.get(fromInviter ? 'inviterName' : 'inviteeName'), 80), preview, content});
});

exports.mapPhotoShared = onDocumentWritten(trigger('mapAlbums/{owner}/{circle}/{memory}'), async event => {
  if (!event.data?.after.exists) return;
  const {owner, circle, memory} = event.params;
  if (!['friendsPins', 'closePins'].includes(circle)) return;
  const db = getFirestore();
  const pin = await event.data.after.ref.get();
  if (!pin.exists) return;
  const current = pin.get('viewers');
  const previous = event.data.before.get('viewers') || [];
  if (!Array.isArray(current)) return;
  for (const viewer of current) {
    if (previous.includes(viewer) || !await accepted(db, owner, viewer)) continue;
    if (circle === 'closePins' && !(await db.doc(`users/${owner}/closeFriends/${viewer}`).get()).exists) continue;
    await sendActivity(db, viewer, {kind: 'map-photo', key: `${owner}/${memory}`, eventId: `map-photo/${owner}/${memory}`,
      actor: clean(pin.get('name'), 80), preview: clean(pin.get('title'), 200)});
  }
});

exports.sharedMemoryCreated = onDocumentCreated(trigger('shares/{shareId}'), async event => {
  if (!event.data) return;
  const db = getFirestore();
  const row = await event.data.ref.get();
  const sender = row.get('fromUid');
  const recipient = row.get('toUid');
  if (!row.exists || row.get('hidden') || !await accepted(db, sender, recipient)) return;
  await sendActivity(db, recipient, {kind: 'shared-memory', key: event.params.shareId,
    eventId: `shared-memory/${event.params.shareId}`, actor: clean(row.get('fromName'), 80), preview: clean(row.get('title'), 200)});
});

exports.mapReactionChanged = onDocumentWritten(trigger('mapMemoryReactions/{reactionId}'), async event => {
  if (!event.data?.after.exists) return;
  const db = getFirestore();
  const row = await event.data.after.ref.get();
  const at = millis(row.get('createdAt'));
  const emoji = row.get('emoji');
  if (!row.exists || typeof emoji !== 'string' || millis(event.data.after.get('createdAt')) !== at ||
      emoji === event.data.before.get('emoji')) return;
  const owner = row.get('ownerUid');
  const actor = row.get('fromUid');
  const memory = row.get('memoryId');
  const circle = row.get('circle');
  if (!['friendsPins', 'closePins'].includes(circle) || !await accepted(db, owner, actor)) return;
  const pin = await db.doc(`mapAlbums/${owner}/${circle}/${memory}`).get();
  const viewers = pin.get('viewers');
  if (!Array.isArray(viewers) || !viewers.includes(actor)) return;
  if (circle === 'closePins' && !(await db.doc(`users/${owner}/closeFriends/${actor}`).get()).exists) return;
  const profile = await db.doc('users/' + actor).get();
  await sendActivity(db, owner, {kind: 'map-reaction', key: memory, eventId: `map-reaction/${event.params.reactionId}/${at}`,
    actor: clean(profile.get('displayName'), 80), emoji: emoji.slice(0, 32)});
});

exports.friendshipActivity = onDocumentWritten(trigger('friendships/{pairId}'), async event => {
  if (!event.data?.after.exists) return;
  const db = getFirestore();
  const row = await event.data.after.ref.get();
  const status = row.get('status');
  const at = millis(row.get('updatedAt'));
  if (!row.exists || status === event.data.before.get('status') ||
      millis(event.data.after.get('updatedAt')) !== at || !['pending', 'accepted'].includes(status)) return;
  const acceptedNow = status === 'accepted';
  const senderRole = acceptedNow ? 'inviter' : 'invitee';
  const receiverRole = acceptedNow ? 'invitee' : 'inviter';
  const sender = row.get(senderRole + 'Uid');
  const recipient = row.get(receiverRole + 'Uid');
  if (!await unblocked(db, sender, recipient)) return;
  const kind = acceptedNow ? 'friend-accepted' : 'friend-request';
  const key = event.params.pairId;
  await sendActivity(db, recipient, {kind, key, eventId: `${kind}/${key}/${at}`, actor: clean(row.get(senderRole + 'Name'), 80)});
});

// Journey map matching (owner decision 2026-12-03): the recorded road snapped to the streets by Vietmap, server side,
// with the services key in Secret Manager (VIETMAP_SERVICES_KEY). See journey-match.js.
const {defineSecret} = require('firebase-functions/params');
const {matchJourney} = require('./journey-match');
const vietmapKey = defineSecret('VIETMAP_SERVICES_KEY');

exports.journeyWritten = onDocumentWritten({document: 'users/{uid}/journeys/{day}', retry: false, maxInstances: 3,
  secrets: [vietmapKey], timeoutSeconds: 120}, async event => {
  const {uid, day} = event.params;
  if (!validUid(uid) || !/^\d{4}-\d{2}-\d{2}$/.test(day)) return;
  const data = snapshot => snapshot?.exists ? snapshot.data() : null;
  await matchJourney({db: getFirestore(), uid, day, before: data(event.data?.before), after: data(event.data?.after),
    key: vietmapKey.value()});
});
