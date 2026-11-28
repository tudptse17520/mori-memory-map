// Mori Admin rules (2026-11-14). Local Firebase Suite only, isolated demo namespace; no account identifiers.
import { test, before, beforeEach, after } from 'node:test';
import { createRequire } from 'node:module';
import { readFileSync, writeFileSync } from 'node:fs';
const require = createRequire(process.env.MORI_TEST_PACKAGE || new URL('./package.json', import.meta.url));
const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { doc, collection, setDoc, getDoc, getDocs, updateDoc, deleteDoc, serverTimestamp, getCountFromServer, setLogLevel, query, where } = require('firebase/firestore');
setLogLevel('silent');
let env;
const cases = [];
before(async () => {
  env = await initializeTestEnvironment({ projectId: 'demo-mori-admin',
    firestore: { host: '127.0.0.1', port: 8080, rules: readFileSync(process.env.MORI_RULES ||
      new URL('../firestore.rules', import.meta.url), 'utf8') } });
});
beforeEach(async () => {
  await env.clearFirestore();
  await seed('admins/owner', { note: 'created in console' });
  await seed('users/alice', { displayName: 'Alice', createdAt: new Date(), updatedAt: new Date(), activeDays: ['2026-11-13'] });
  await seed('users/alice/memories/m1', { title: 'private', photoCount: 1 });
  await seed('shares/s1', { fromUid: 'alice', toUid: 'bob', pairId: 'alice_bob', title: 'private' });
  await seed('friendships/alice_bob', { uids: ['alice', 'bob'], status: 'accepted' });
  await seed('reports/bob_alice', { reporterUid: 'bob', targetUid: 'alice', shareId: null, reason: 'spam', createdAt: new Date() });
});
after(async () => {
  if (env) { await env.clearFirestore(); await env.cleanup(); }
  const result = { cases: cases.length, failed: cases.filter(c => !c.pass).length, results: cases };
  if (process.env.MORI_OUT) writeFileSync(process.env.MORI_OUT, JSON.stringify(result, null, 2));
  console.log(JSON.stringify({ cases: result.cases, failed: result.failed }));
});
const db = uid => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const seed = (path, value) => env.withSecurityRulesDisabled(c => setDoc(doc(c.firestore(), path), value));
async function check(allowed, name, action) {
  let pass = true;
  try { await (allowed ? assertSucceeds(action()) : assertFails(action())); } catch { pass = false; }
  cases.push({ name, expect: allowed ? 'allow' : 'deny', pass });
  if (!pass) throw new Error('Rule expectation failed: ' + name);
}
const allow = (n, f) => check(true, n, f), deny = (n, f) => check(false, n, f);

test('who is an admin', async () => {
  await allow('an admin reads their own admin record', () => getDoc(doc(db('owner'), 'admins/owner')));
  await allow('a signed-in person may check whether they are an admin', () => getDoc(doc(db('alice'), 'admins/alice')));
  await deny('nobody reads someone else\'s admin record', () => getDoc(doc(db('alice'), 'admins/owner')));
  await deny('signed out cannot check', () => getDoc(doc(db(null), 'admins/owner')));
  await allow('an admin lists admins', () => getDocs(collection(db('owner'), 'admins')));
  await deny('a person cannot list admins', () => getDocs(collection(db('alice'), 'admins')));
  await deny('a person cannot make themself admin', () => setDoc(doc(db('alice'), 'admins/alice'), { x: 1 }));
  await deny('an admin cannot add admins from the app', () => setDoc(doc(db('owner'), 'admins/alice'), { x: 1 }));
  await deny('an admin cannot remove admins from the app', () => deleteDoc(doc(db('owner'), 'admins/owner')));
});

test('admins read profiles only', async () => {
  await allow('admin lists profiles', () => getDocs(collection(db('owner'), 'users')));
  await allow('admin counts profiles', () => getCountFromServer(collection(db('owner'), 'users')));
  await allow('admin reads one profile', () => getDoc(doc(db('owner'), 'users/alice')));
  await deny('an anonymous session cannot list profiles', () => getDocs(collection(db(null), 'users')));
  await deny('an anonymous session cannot read a profile', () => getDoc(doc(db(null), 'users/alice')));
  await deny('a person cannot list profiles', () => getDocs(collection(db('alice'), 'users')));
  await deny('a stranger cannot read a profile', () => getDoc(doc(db('carol'), 'users/alice')));
  await deny('admin cannot change a profile', () => updateDoc(doc(db('owner'), 'users/alice'), { displayName: 'X', updatedAt: serverTimestamp() }));
  await deny('admin cannot read memories', () => getDoc(doc(db('owner'), 'users/alice/memories/m1')));
  await deny('admin cannot list memories', () => getDocs(collection(db('owner'), 'users/alice/memories')));
  await deny('admin cannot read shares', () => getDoc(doc(db('owner'), 'shares/s1')));
  await deny('admin cannot read friendships', () => getDoc(doc(db('owner'), 'friendships/alice_bob')));
  await deny('admin cannot list friendships', () => getDocs(collection(db('owner'), 'friendships')));
});

test('admins decide reports', async () => {
  const r = 'reports/bob_alice';
  await allow('admin lists reports', () => getDocs(collection(db('owner'), 'reports')));
  await deny('a person cannot read reports', () => getDoc(doc(db('bob'), r)));
  await allow('admin resolves a report', () => updateDoc(doc(db('owner'), r), { status: 'resolved', handledAt: serverTimestamp(), handledBy: 'owner' }));
  await allow('admin reopens a report', () => updateDoc(doc(db('owner'), r), { status: 'open', handledAt: serverTimestamp(), handledBy: 'owner' }));
  await deny('unknown status', () => updateDoc(doc(db('owner'), r), { status: 'deleted', handledAt: serverTimestamp(), handledBy: 'owner' }));
  await deny('must sign the decision as themself', () => updateDoc(doc(db('owner'), r), { status: 'resolved', handledAt: serverTimestamp(), handledBy: 'alice' }));
  await deny('server time required', () => updateDoc(doc(db('owner'), r), { status: 'resolved', handledAt: new Date(0), handledBy: 'owner' }));
  await deny('the report itself never changes', () => updateDoc(doc(db('owner'), r), { reason: 'other', status: 'resolved', handledAt: serverTimestamp(), handledBy: 'owner' }));
  await deny('a person cannot decide reports', () => updateDoc(doc(db('bob'), r), { status: 'dismissed', handledAt: serverTimestamp(), handledBy: 'bob' }));
  await deny('nobody deletes reports', () => deleteDoc(doc(db('owner'), r)));
});

test('active days on the person\'s own profile', async () => {
  const base = () => ({ displayName: 'Alice', updatedAt: serverTimestamp() });
  await allow('owner adds today', () => updateDoc(doc(db('alice'), 'users/alice'), { ...base(), activeDays: ['2026-11-13', '2026-11-14'] }));
  await allow('35 days are fine', () => updateDoc(doc(db('alice'), 'users/alice'), { ...base(), activeDays: Array.from({ length: 35 }, (_, i) => `2026-10-${String(i % 30 + 1).padStart(2, '0')}`) }));
  await deny('36 days are too many', () => updateDoc(doc(db('alice'), 'users/alice'), { ...base(), activeDays: Array.from({ length: 36 }, () => '2026-11-14') }));
  await deny('not a list', () => updateDoc(doc(db('alice'), 'users/alice'), { ...base(), activeDays: '2026-11-14' }));
  await deny('someone else cannot write my days', () => updateDoc(doc(db('bob'), 'users/alice'), { ...base(), activeDays: ['2026-11-14'] }));
  await allow('a new profile may start with today', () => setDoc(doc(db('bob'), 'users/bob'), { displayName: 'Bob', createdAt: serverTimestamp(), updatedAt: serverTimestamp(), activeDays: ['2026-11-14'] }));
});

test('app control: read by all, written by admins in shape', async () => {
  const good = () => ({ maintenance: true, maintenanceMessage: 'Bảo trì 15 phút', minVersionCode: 18, flags: { world3d: false },
    announcement: { id: 'an1', title: 'Chào', body: 'Nội dung', audience: 'all', active: true }, updatedAt: serverTimestamp(), updatedBy: 'owner' })
  await allow('admin writes config/app', () => setDoc(doc(db('owner'), 'config/app'), good()))
  await allow('a signed-out phone reads it', () => getDoc(doc(db(null), 'config/app')))
  await allow('a person reads it', () => getDoc(doc(db('alice'), 'config/app')))
  await deny('a person cannot write it', () => setDoc(doc(db('alice'), 'config/app'), { ...good(), updatedBy: 'alice' }))
  await deny('signed out cannot write it', () => setDoc(doc(db(null), 'config/app'), good()))
  await deny('only the app document', () => setDoc(doc(db('owner'), 'config/other'), good()))
  await deny('signed as someone else', () => setDoc(doc(db('owner'), 'config/app'), { ...good(), updatedBy: 'alice' }))
  await deny('no extra fields', () => setDoc(doc(db('owner'), 'config/app'), { ...good(), secret: 1 }))
  const startsAt = Date.now() + 600_000
  const maintenanceWindow = { startsAt, endsAt: startsAt + 1_800_000, kind: 'upgrade' }
  const scheduled = () => ({ ...good(), maintenance: false, maintenanceWindow })
  await allow('admin schedules maintenance', () => setDoc(doc(db('owner'), 'config/app'), scheduled()))
  await deny('schedule end must follow start', () => setDoc(doc(db('owner'), 'config/app'), {
    ...scheduled(), maintenanceWindow: { ...maintenanceWindow, endsAt: startsAt },
  }))
  await deny('ordinary user cannot schedule maintenance', () => setDoc(doc(db('alice'), 'config/app'), {
    ...scheduled(), updatedBy: 'alice',
  }))
  await seed('watchAdmins/watch', { linkedBy: 'owner' })
  await allow('linked watch can change the schedule', () => updateDoc(doc(env.authenticatedContext('watch', {
    firebase: { sign_in_provider: 'anonymous' },
  }).firestore(), 'config/app'), { maintenanceWindow, updatedAt: serverTimestamp(), updatedBy: 'watch' }))
  await deny('unlinked watch cannot change the schedule', () => updateDoc(doc(db('stranger'), 'config/app'), {
    maintenanceWindow, updatedAt: serverTimestamp(), updatedBy: 'stranger',
  }))
  await deny('minimum version is a whole number', () => setDoc(doc(db('owner'), 'config/app'), { ...good(), minVersionCode: '18' }))
  await deny('announcement audience is all or plus', () => setDoc(doc(db('owner'), 'config/app'), { ...good(), announcement: { ...good().announcement, audience: 'vip' } }))
  await allow('no announcement is fine', () => setDoc(doc(db('owner'), 'config/app'), { ...good(), announcement: null }))
  await deny('nobody deletes it', () => deleteDoc(doc(db('owner'), 'config/app')))
})

test('maintenance status does not grant access to user data', async () => {
  await seed('config/app', { maintenance: true, maintenanceMessage: 'Maintenance' });
  await allow('signed-out clients can read maintenance status', () => getDoc(doc(db(null), 'config/app')));
  await deny('signed-out clients cannot read profiles during maintenance', () => getDoc(doc(db(null), 'users/alice')));
  await deny('signed-out clients cannot list profiles during maintenance', () => getDocs(collection(db(null), 'users')));
  await deny('ordinary users cannot read another profile during maintenance', () => getDoc(doc(db('carol'), 'users/alice')));
  await deny('ordinary users cannot read memories during maintenance', () => getDoc(doc(db('carol'), 'users/alice/memories/m1')));
});

test('admin log: append-only, admins only', async () => {
  const entry = (by = 'owner') => ({ at: serverTimestamp(), by, what: 'đã bật bảo trì', area: 'control', target: 'app' })
  await allow('admin appends', () => setDoc(doc(db('owner'), 'adminLog/e1'), entry()))
  await allow('admin reads the log', () => getDocs(collection(db('owner'), 'adminLog')))
  await deny('a person cannot read it', () => getDocs(collection(db('alice'), 'adminLog')))
  await deny('a person cannot write it', () => setDoc(doc(db('alice'), 'adminLog/e2'), entry('alice')))
  await deny('signed as someone else', () => setDoc(doc(db('owner'), 'adminLog/e3'), entry('alice')))
  await seed('adminLog/e4', { at: new Date(), by: 'owner', what: 'x', area: 'x', target: 'x' })
  await deny('entries never change', () => updateDoc(doc(db('owner'), 'adminLog/e4'), { what: 'y' }))
  await deny('entries are never removed', () => deleteDoc(doc(db('owner'), 'adminLog/e4')))
})

test('linking a watch with a short code', async () => {
  const soon = () => new Date(Date.now() + 5 * 60_000)
  const link = (uid = 'watch1', extra = {}) => ({ watchUid: uid, model: 'Galaxy Watch8', createdAt: serverTimestamp(), expiresAt: soon(), ...extra })
  await allow('a watch offers a code', () => setDoc(doc(db('watch1'), 'watchLinks/K7M24Q'), link()))
  await deny('codes have the agreed form', () => setDoc(doc(db('watch1'), 'watchLinks/k7m-24'), link()))
  await deny('a watch offers only for itself', () => setDoc(doc(db('watch1'), 'watchLinks/ABCDEF'), link('watch2')))
  await deny('a code lives at most 10 minutes', () => setDoc(doc(db('watch1'), 'watchLinks/ABCDEG'), link('watch1', { expiresAt: new Date(Date.now() + 3_600_000) })))
  await deny('a person cannot read another watch code', () => getDoc(doc(db('alice'), 'watchLinks/K7M24Q')))
  await allow('the watch reads its own code', () => getDoc(doc(db('watch1'), 'watchLinks/K7M24Q')))
  await allow('the admin reads the code', () => getDoc(doc(db('owner'), 'watchLinks/K7M24Q')))
  await deny('nobody lists codes', () => getDocs(collection(db('owner'), 'watchLinks')))
  const linked = { linkedBy: 'owner', linkedAt: serverTimestamp(), code: 'K7M24Q', model: 'Galaxy Watch8' }
  await deny('a person cannot link a watch', () => setDoc(doc(db('alice'), 'watchAdmins/watch1'), { ...linked, linkedBy: 'alice' }))
  await deny('a watch cannot link itself', () => setDoc(doc(db('watch1'), 'watchAdmins/watch1'), { ...linked, linkedBy: 'watch1' }))
  await deny('the code must belong to that watch', () => setDoc(doc(db('owner'), 'watchAdmins/watch2'), linked))
  await allow('the admin links the watch', () => setDoc(doc(db('owner'), 'watchAdmins/watch1'), linked))
  await allow('the linked watch sees it is linked', () => getDoc(doc(db('watch1'), 'watchAdmins/watch1')))
  await allow('the linked watch reads profiles', () => getDocs(collection(db('watch1'), 'users')))
  await allow('the linked watch decides a report', () => updateDoc(doc(db('watch1'), 'reports/bob_alice'), { status: 'resolved', handledAt: serverTimestamp(), handledBy: 'watch1' }))
  await deny('the linked watch cannot read memories', () => getDoc(doc(db('watch1'), 'users/alice/memories/m1')))
  await seed('watchLinks/QQQQQQ', { watchUid: 'watch3', model: 'x', createdAt: new Date(), expiresAt: soon() })
  await deny('the linked watch cannot link another watch', () => setDoc(doc(db('watch1'), 'watchAdmins/watch3'), { linkedBy: 'watch1', linkedAt: serverTimestamp(), code: 'QQQQQQ', model: 'x' }))
  await deny('an unlinked watch reads nothing', () => getDocs(collection(db('watch2'), 'users')))
  await allow('the watch disconnects itself', () => deleteDoc(doc(db('watch1'), 'watchAdmins/watch1')))
  await deny('after that it reads nothing', () => getDocs(collection(db('watch1'), 'users')))
  await seed('watchLinks/EXPRED', { watchUid: 'watch4', model: 'x', createdAt: new Date(), expiresAt: new Date(Date.now() - 1000) })
  await deny('an expired code cannot be linked', () => setDoc(doc(db('owner'), 'watchAdmins/watch4'), { linkedBy: 'owner', linkedAt: serverTimestamp(), code: 'EXPRED', model: 'x' }))
})

test('anonymous watch access ends when it is unlinked', async () => {
  const watch = env.authenticatedContext('watch', { firebase: { sign_in_provider: 'anonymous' } }).firestore();
  await seed('watchAdmins/watch', { linkedBy: 'owner' });
  await allow('linked watch lists profiles', () => getDocs(collection(watch, 'users')));
  await deny('linked watch cannot read private memories', () => getDoc(doc(watch, 'users/alice/memories/m1')));
  await allow('watch unlinks itself', () => deleteDoc(doc(watch, 'watchAdmins/watch')));
  await deny('unlinked watch cannot list profiles', () => getDocs(collection(watch, 'users')));
  await deny('unlinked watch cannot read a profile', () => getDoc(doc(watch, 'users/alice')));
});

test('signals: device, counts and health for Mori Admin', async () => {
  const sig = (extra = {}) => ({ device: { model: 'Samsung SM-F741N', android: 36, appVersion: '0.18.0', appCode: 18, lang: 'vi' },
    stats: { memories: 3, photos: 5, videos: 1, voice: 0, notes: 2, places: 3, capsules: 0, storageKb: 900 },
    health: { '2026-11-15_18': { s: 2, c: 0, a: 0 } }, updatedAt: serverTimestamp(), ...extra })
  await allow('a person writes their own signals', () => setDoc(doc(db('alice'), 'signals/alice'), sig()))
  await allow('with province and source', () => setDoc(doc(db('alice'), 'signals/alice'), sig({ province: 'Đà Nẵng', source: 'friend' })))
  await deny('not for someone else', () => setDoc(doc(db('bob'), 'signals/alice'), sig()))
  await deny('no unknown field', () => setDoc(doc(db('alice'), 'signals/alice'), sig({ memoriesText: 'x' })))
  await deny('stats are counts only', () => setDoc(doc(db('alice'), 'signals/alice'), sig({ stats: { memories: 1, photos: 1, videos: 0, voice: 0, notes: 0, places: 0, capsules: 0, storageKb: 0, title: 'x' } })))
  await deny('source from the list only', () => setDoc(doc(db('alice'), 'signals/alice'), sig({ source: 'ads' })))
  await seed('signals/alice', { device: { model: 'x', android: 36, appVersion: '0.18.0', appCode: 18, lang: 'vi' }, updatedAt: new Date() })
  await allow('an admin reads signals', () => getDoc(doc(db('owner'), 'signals/alice')))
  await allow('an admin lists signals', () => getDocs(collection(db('owner'), 'signals')))
  await deny('a friend cannot read signals', () => getDoc(doc(db('bob'), 'signals/alice')))
  await deny('a person cannot list signals', () => getDocs(collection(db('alice'), 'signals')))
  await allow('the person deletes their signals', () => deleteDoc(doc(db('alice'), 'signals/alice')))
})

test('support tickets: the person and admins', async () => {
  const t = (extra = {}) => ({ uid: 'alice', name: 'Alice', kind: 'support', category: 'bug', subject: 'App tắt khi mở bản đồ', status: 'open',
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(), lastFrom: 'user', appVersion: '0.18.0', ...extra })
  await allow('a person opens a ticket', () => setDoc(doc(db('alice'), 'tickets/tkalice0001'), t()))
  await deny('not in another name', () => setDoc(doc(db('bob'), 'tickets/tkbob000001'), t()))
  await deny('a new ticket starts open', () => setDoc(doc(db('alice'), 'tickets/tkalice0002'), t({ status: 'solved' })))
  await allow('the person writes the first message', () => setDoc(doc(db('alice'), 'tickets/tkalice0001/messages/msg00000001'), { from: 'user', text: 'Chào Mori', at: serverTimestamp(), by: 'alice' }))
  await deny('the person cannot write as Mori', () => setDoc(doc(db('alice'), 'tickets/tkalice0001/messages/msg00000002'), { from: 'admin', text: 'x', at: serverTimestamp(), by: 'alice' }))
  await deny('a stranger cannot read the ticket', () => getDoc(doc(db('bob'), 'tickets/tkalice0001')))
  await deny('a stranger cannot read messages', () => getDocs(collection(db('bob'), 'tickets/tkalice0001/messages')))
  await allow('the person lists their own tickets', () => getDocs(query(collection(db('alice'), 'tickets'), where('uid', '==', 'alice'))))
  await deny('a person cannot list all tickets', () => getDocs(collection(db('alice'), 'tickets')))
  await allow('an admin lists all tickets', () => getDocs(collection(db('owner'), 'tickets')))
  await allow('an admin answers', () => setDoc(doc(db('owner'), 'tickets/tkalice0001/messages/msg00000003'), { from: 'admin', text: 'Mori đang xem', at: serverTimestamp(), by: 'owner' }))
  await allow('an admin sets the status', () => updateDoc(doc(db('owner'), 'tickets/tkalice0001'), { status: 'pending', lastFrom: 'admin', updatedAt: serverTimestamp() }))
  await deny('the person cannot pose as Mori on the ticket', () => updateDoc(doc(db('alice'), 'tickets/tkalice0001'), { status: 'solved', lastFrom: 'admin', updatedAt: serverTimestamp() }))
  await allow('the person replies and reopens', () => updateDoc(doc(db('alice'), 'tickets/tkalice0001'), { status: 'open', lastFrom: 'user', updatedAt: serverTimestamp() }))
  await deny('the ticket owner cannot change', () => updateDoc(doc(db('owner'), 'tickets/tkalice0001'), { uid: 'bob', updatedAt: serverTimestamp() }))
  await allow('the person deletes their messages', () => deleteDoc(doc(db('alice'), 'tickets/tkalice0001/messages/msg00000001')))
  await allow('the person deletes their ticket', () => deleteDoc(doc(db('alice'), 'tickets/tkalice0001')))
})

test('admin tasks and notice history', async () => {
  const task = { title: 'Duyệt báo cáo', tag: 'moderation', due: null, done: false, createdAt: serverTimestamp(), createdBy: 'owner', doneAt: null }
  await allow('an admin adds a task', () => setDoc(doc(db('owner'), 'adminTasks/t1'), task))
  await deny('a person cannot add a task', () => setDoc(doc(db('alice'), 'adminTasks/t2'), { ...task, createdBy: 'alice' }))
  await deny('a person cannot read tasks', () => getDocs(collection(db('alice'), 'adminTasks')))
  await allow('an admin marks it done', () => updateDoc(doc(db('owner'), 'adminTasks/t1'), { done: true, doneAt: serverTimestamp() }))
  await deny('tags from the list only', () => setDoc(doc(db('owner'), 'adminTasks/t3'), { ...task, tag: 'x' }))
  await allow('an admin deletes a task', () => deleteDoc(doc(db('owner'), 'adminTasks/t1')))
  const notice = { title: 'Chào', body: 'Nội dung', audience: 'all', postedAt: serverTimestamp(), postedBy: 'owner', removedAt: null }
  await allow('an admin records a notice', () => setDoc(doc(db('owner'), 'announcements/n1'), notice))
  await deny('a person cannot', () => setDoc(doc(db('alice'), 'announcements/n2'), { ...notice, postedBy: 'alice' }))
  await deny('the text cannot be changed later', () => updateDoc(doc(db('owner'), 'announcements/n1'), { title: 'Khác' }))
  await allow('it can be marked removed', () => updateDoc(doc(db('owner'), 'announcements/n1'), { removedAt: serverTimestamp() }))
  await deny('notices are never deleted', () => deleteDoc(doc(db('owner'), 'announcements/n1')))
  await allow('a push notice is recorded with its kind', () => setDoc(doc(db('owner'), 'announcements/p1'), { ...notice, kind: 'push' }))
  await deny('the kind is in or push only', () => setDoc(doc(db('owner'), 'announcements/p2'), { ...notice, kind: 'sms' }))
})
