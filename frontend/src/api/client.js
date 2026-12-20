// Small wrapper around fetch for our API.
// - Sends the session cookie (same origin, through nginx), never stores tokens in JS.
// - Adds the CSRF token from the XSRF-TOKEN cookie to every change (POST).
// - Turns error responses into ApiError with the server's message and field errors.

export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

// Called when any request comes back 401 while the user thought they were signed in.
let onUnauthorized = () => {}
export function setUnauthorizedHandler(handler) {
  onUnauthorized = handler
}

function csrfToken() {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/)
  return match ? decodeURIComponent(match[1]) : null
}

export async function request(method, path, { json, form, skipAuthRedirect = false } = {}) {
  const headers = { Accept: 'application/json' }
  let body
  if (json !== undefined) {
    headers['Content-Type'] = 'application/json'
    body = JSON.stringify(json)
  } else if (form !== undefined) {
    body = new URLSearchParams(form)
  }
  if (method !== 'GET') {
    const token = csrfToken()
    if (token) headers['X-XSRF-TOKEN'] = token
  }

  let response
  try {
    response = await fetch(path, { method, headers, body, credentials: 'same-origin' })
  } catch {
    throw new ApiError(0, "Can't reach the server. Check your connection and try again.")
  }

  if (response.status === 401 && !skipAuthRedirect) {
    onUnauthorized()
  }
  if (!response.ok) {
    let data = null
    try {
      data = await response.json()
    } catch {
      // not JSON (for example nginx's 502 page)
    }
    const message =
      data?.detail ||
      (response.status >= 500
        ? "The server isn't responding. Please try again in a moment."
        : 'Something went wrong. Please try again.')
    throw new ApiError(response.status, message, data?.errors || {})
  }
  if (response.status === 204) return null
  return response.json()
}

export const api = {
  csrf: () => request('GET', '/api/auth/csrf', { skipAuthRedirect: true }),
  me: () => request('GET', '/api/auth/me', { skipAuthRedirect: true }),
  login: (email, password) =>
    request('POST', '/api/auth/login', { form: { email, password }, skipAuthRedirect: true }),
  logout: () => request('POST', '/api/auth/logout', { skipAuthRedirect: true }),

  myRequests: () => request('GET', '/api/leave-requests/mine'),
  createRequest: (data) => request('POST', '/api/leave-requests', { json: data }),
  cancelRequest: (id) => request('POST', `/api/leave-requests/${id}/cancel`),

  allRequests: (statuses) =>
    request('GET', `/api/leave-requests${statuses?.length ? `?status=${statuses.join(',')}` : ''}`),
  approve: (id, comment) => request('POST', `/api/leave-requests/${id}/approve`, { json: { comment } }),
  reject: (id, comment) => request('POST', `/api/leave-requests/${id}/reject`, { json: { comment } }),
}
