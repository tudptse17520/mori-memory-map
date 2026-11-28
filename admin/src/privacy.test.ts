// node --test src/privacy.test.ts — UI22 C: Mori Admin never shows a person's profile photo or birthday.
// users/{uid} carries them for friends (option "giữ"); the Admin reads that collection for names and dates only.
import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readdirSync, readFileSync, statSync } from 'node:fs'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const SRC = fileURLToPath(new URL('.', import.meta.url))
function files(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const p = join(dir, name)
    return statSync(p).isDirectory() ? files(p) : /\.(ts|tsx)$/.test(name) && !/\.test\.ts$/.test(name) ? [p] : []
  })
}

test('no Admin source reads the photo or the birthday field', () => {
  // The <Avatar> component draws initials from a name; a field read looks like .avatar / 'avatar' / avatarAt / birthday.
  const field = /\.avatar\b|['"]avatar['"]|\bavatarAt\b|\bbirthday\b/
  const found = files(SRC).filter((f) => field.test(readFileSync(f, 'utf8')))
  assert.deepEqual(found, [])
})

test('a profile becomes a LiveUser of name, dates, active days and badge only', () => {
  const live = readFileSync(join(SRC, 'backend', 'live.ts'), 'utf8')
  const fn = live.slice(live.indexOf('export function toUser'), live.indexOf('export function toReport'))
  const body = fn.slice(fn.indexOf('return {'))  // the object it builds, not the parameters
  const keys = [...body.matchAll(/(\w+):/g)].map((m) => m[1])
  assert.deepEqual([...new Set(keys)].sort(), ['activeDays', 'createdAt', 'name', 'plusBadge', 'uid', 'updatedAt'])
})
