export class ApiError extends Error {
  readonly status: number

  constructor(status: number, detail: string) {
    super(detail)
    this.status = status
  }
}

export const get = <T>(path: string) => request<T>(path, {})

export const post = <T>(path: string, body?: unknown) => {
  const headers: Record<string, string> = {}
  const token = /(?:^|; )XSRF-TOKEN=([^;]*)/.exec(document.cookie)?.[1]
  if (token) headers['X-XSRF-TOKEN'] = decodeURIComponent(token)
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  return request<T>(path, {
    method: 'POST',
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  })
}

async function request<T>(path: string, init: RequestInit): Promise<T> {
  const response = await fetch(path, { ...init, credentials: 'same-origin' })
  if (response.ok) return (await response.json()) as T
  // The sign-in form is a server page, so this is a full navigation.
  if (response.status === 401 || response.status === 403) window.location.assign('/login')
  const problem = (await response.json().catch(() => null)) as { detail?: string } | null
  throw new ApiError(response.status, problem?.detail ?? 'Something went wrong. Try again.')
}
