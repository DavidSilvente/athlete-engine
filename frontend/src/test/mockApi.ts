import { vi } from 'vitest'

type Reply = { status?: number; body?: unknown }

/** Replaces fetch; each route "METHOD /path" answers its replies in order and repeats the last. */
export function mockApi(routes: Record<string, Reply | Reply[]>) {
  const calls: { route: string; headers: Headers; body: unknown; credentials?: string }[] = []
  const served = new Map<string, number>()
  vi.stubGlobal('fetch', (path: string, init: RequestInit = {}) => {
    const route = `${init.method ?? 'GET'} ${path}`
    calls.push({
      route,
      headers: new Headers(init.headers),
      body: init.body ? JSON.parse(init.body as string) : undefined,
      credentials: init.credentials,
    })
    const replies = [routes[route] ?? []].flat()
    const index = served.get(route) ?? 0
    served.set(route, index + 1)
    const reply = replies[Math.min(index, replies.length - 1)]
    if (!reply) return Promise.reject(new Error(`Unmocked request: ${route}`))
    const body = reply.body === undefined ? null : JSON.stringify(reply.body)
    return Promise.resolve(new Response(body, { status: reply.status ?? 200 }))
  })
  return calls
}

export function mockLocation() {
  const assign = vi.fn()
  vi.stubGlobal('location', { assign })
  return assign
}
