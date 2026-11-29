const standardIcon = '/invite-mori.png'
const plusIcon = '/icon-192.png'
let pending

function setBrand(plus) {
  const icon = plus ? plusIcon : standardIcon
  const brand = document.getElementById('brand')
  brand.src = icon
  brand.alt = plus ? 'Mori+' : 'Mori'
  document.getElementById('favicon').href = icon
}

// Only the invitation's public artwork is requested. Firestore checks the sender and the invitation.
async function showPlusIfVisible(code, signal) {
  const site = /^([a-z0-9-]+)\.(?:web\.app|firebaseapp\.com)$/.exec(location.hostname)
  if (!site) return
  const documents = 'https://firestore.googleapis.com/v1/projects/' + site[1] + '/databases/(default)/documents'
  try {
    const response = await fetch(documents + '/invites/' + code + '/appearance/plus', {
      signal, credentials: 'omit', cache: 'no-store', referrerPolicy: 'no-referrer'
    })
    if (!response.ok) return
    const document = await response.json()
    if (!signal.aborted && document.fields?.edition?.stringValue === 'plus') setBrand(true)
  } catch {
    // The invitation still opens with the standard logo offline.
  }
}

function showInvitation() {
  pending?.abort()
  setBrand(false)
  const match = /^#([A-HJ-NP-Z2-9]{12})(\/plus)?$/.exec(location.hash)
  const valid = match !== null
  const code = match?.[1]
  if (match?.[2]) {
    pending = new AbortController()
    showPlusIfVisible(code, pending.signal)
  }
  const open = document.getElementById('open')
  document.getElementById('invitation').hidden = !valid
  document.getElementById('intro').textContent = valid
    ? 'Mở Mori để gửi yêu cầu kết bạn. Người đã mời bạn sẽ xác nhận trong ứng dụng.'
    : 'Liên kết thiếu mã mời hợp lệ. Hãy nhờ bạn bè gửi lại liên kết đầy đủ.'
  document.getElementById('code').textContent = valid ? code.slice(0, 6) + '-' + code.slice(6) : ''
  if (valid) open.href = 'intent://invite/' + code + '#Intent;scheme=mori;package=com.mori.memorymap;end'
  else open.removeAttribute('href')
}
showInvitation()
window.addEventListener('hashchange', showInvitation)
