const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const crypto = require('node:crypto')
const zlib = require('node:zlib')
const { Readable } = require('node:stream')
const lib = './node_modules/firebase-tools/lib/'
const { Client } = require(lib + 'apiv2')
const hosting = require(lib + 'hosting/api')
const auth = require(lib + 'auth')
const root = path.resolve(__dirname, '../..')
const project = require(path.join(root, 'app/google-services.json')).project_info.project_id
const api = new Client({urlPrefix: require(lib + 'api').hostingApiOrigin(), apiVersion: 'v1beta1', auth: true})
const sha = data => crypto.createHash('sha256').update(data).digest('hex')
const manifestPath = '/updates/latest.json'

async function files(name) {
  const out = {}
  let pageToken
  do {
    const {body} = await api.get('/' + name + '/files', {queryParams: {pageSize: 1000, ...(pageToken ? {pageToken} : {})}})
    for (const f of body.files || []) out[f.path] = f.hash
    pageToken = body.nextPageToken
  } while (pageToken)
  return out
}

async function main() {
  const url = new URL(process.argv[2])
  assert(url.protocol === 'https:' && !url.username && !url.password && !url.search)
  const output = path.join(root, 'app/build/outputs/apk/release')
  const [artifact] = require(path.join(output, 'output-metadata.json')).elements
  const apk = fs.readFileSync(path.join(output, artifact.outputFile))
  const release = {versionCode: artifact.versionCode, versionName: artifact.versionName, size: apk.length, sha256: sha(apk), url: url.href}
  const publicApk = path.join(root, 'dist', 'Mori-' + release.versionName + '-release.apk')
  assert.equal(sha(fs.readFileSync(publicApk)), release.sha256)
  const response = await fetch(url)
  assert.equal(response.status, 200)
  assert.equal(sha(Buffer.from(await response.arrayBuffer())), release.sha256)
  const o = {project}
  auth.setActiveAccount(o, auth.getGlobalDefaultAccount())
  await require(lib + 'requireAuth').requireAuth(o)
  const live = async () => (await hosting.getChannel(project, project, 'live')).release.version
  const before = await live()
  const original = await files(before.name)
  assert.ok(original['/index.html'] && original['/invite.html'])
  const publicManifest = 'https://' + project + '.web.app' + manifestPath
  if (original[manifestPath]) {
    const prior = await (await fetch(publicManifest + '?v=' + encodeURIComponent(before.name))).json()
    assert.ok(prior.versionCode < release.versionCode || (prior.versionCode === release.versionCode && prior.sha256 === release.sha256))
  }
  const json = JSON.stringify(release) + '\n'
  const compressed = zlib.gzipSync(Buffer.from(json), {level: 9})
  const digest = sha(compressed)
  const target = {...original, [manifestPath]: digest}
  const version = await hosting.createVersion(project, project, {config: before.config})
  const {body} = await api.post('/' + version + ':populateFiles', {files: target})
  for (const hash of body.uploadRequiredHashes || []) {
    assert.equal(hash, digest)
    const upload = new Client({urlPrefix: body.uploadUrl, auth: true})
    const result = await upload.request({method: 'POST', path: '/' + hash, body: Readable.from([compressed]), responseType: 'stream'})
    assert.equal(result.status, 200)
  }
  const id = version.split('/').pop()
  const final = await hosting.updateVersion(project, project, id, {status: 'FINALIZED'})
  assert.deepEqual(await files(version), target)
  assert.deepEqual(final.config, before.config)
  assert.equal((await live()).name, before.name)
  await hosting.createRelease(project, project, 'live', version, {message: 'Mori Android ' + release.versionName})
  assert.equal((await live()).name.split('/').pop(), id)
  assert.deepEqual(await (await fetch(publicManifest + '?v=' + id)).json(), release)
  const local = path.join(root, 'admin/public', manifestPath.slice(1))
  fs.mkdirSync(path.dirname(local), {recursive: true})
  fs.writeFileSync(local, json)
  console.log('Published verified Mori update metadata for', release.versionName)
}
main().catch(e => {console.error('Update publication failed:', e.name, e.status || e.code || 'verification'); process.exitCode = 1})
