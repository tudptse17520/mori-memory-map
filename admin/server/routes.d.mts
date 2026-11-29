// Types for routes.mjs, so the browser demo (src/backend/demo.ts) can use it.
export type Answer = { status: number; body: unknown } | { csv: [string, (string | number | null)[][]]; status?: undefined; body?: undefined }
export function createBackend(): {
  handle(method: string, path: string, query: URLSearchParams, body?: unknown, ip?: string): Promise<Answer>
  log(what: string, area: string, target: string, ip?: string): void
}
