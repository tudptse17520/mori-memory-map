// "Bản demo" on the hosted page: the same sample-data API as the laptop server, answered inside the browser.
import { createBackend } from '../../server/routes.mjs'

let backend: ReturnType<typeof createBackend> | null = null

export async function demoCall(method: string, path: string, body?: unknown) {
  backend ??= createBackend()
  const url = new URL(path, 'http://demo')
  return backend.handle(method, url.pathname, url.searchParams, body, 'trình duyệt')
}
