/**
 * Thin fetch wrapper: JSON in/out, JWT header, unified error shape.
 * Backend errors arrive as { error: string, items?: [...] }.
 */
let token = localStorage.getItem('webox_token') || ''

export function setToken(t) {
  token = t || ''
  if (t) localStorage.setItem('webox_token', t)
  else localStorage.removeItem('webox_token')
}
export function getToken() { return token }

export class ApiError extends Error {
  constructor(status, message, items) {
    super(message)
    this.status = status
    this.items = items || []
  }
}

async function request(method, url, body, opts = {}) {
  const headers = { ...(opts.headers || {}) }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (token) headers['Authorization'] = 'Bearer ' + token
  const res = await fetch(url, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: opts.signal
  })
  if (res.status === 401 && !url.startsWith('/api/auth/')) {
    setToken('')
    localStorage.removeItem('webox_user')
    if (!location.pathname.startsWith('/login')) location.href = '/login'
    throw new ApiError(401, 'Please sign in again')
  }
  const text = await res.text()
  const data = text ? JSON.parse(text) : null
  if (!res.ok) throw new ApiError(res.status, (data && data.error) || 'Request failed', data && data.items)
  return data
}

export const api = {
  get: (url, opts) => request('GET', url, undefined, opts),
  post: (url, body, opts) => request('POST', url, body, opts),
  put: (url, body, opts) => request('PUT', url, body, opts),
  patch: (url, body, opts) => request('PATCH', url, body, opts),
  delete: (url, opts) => request('DELETE', url, undefined, opts),
  upload: async (file) => {
    const fd = new FormData()
    fd.append('file', file)
    const res = await fetch('/api/console/upload', { method: 'POST', headers: { Authorization: 'Bearer ' + token }, body: fd })
    if (!res.ok) throw new ApiError(res.status, 'Upload failed')
    return res.json()
  }
}
