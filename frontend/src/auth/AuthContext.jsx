import { useCallback, useEffect, useRef, useState } from 'react'
import { api, ApiError, setUnauthorizedHandler } from '../api/client'
import { AuthContext } from './useAuth'

// Keeps track of who is signed in. The server session is the source of truth:
// on start we ask /api/auth/me; any 401 later means the session ended.
export function AuthProvider({ children }) {
  const [user, setUser] = useState(null)
  const [loading, setLoading] = useState(true)
  const [notice, setNotice] = useState(null) // e.g. "Your session expired"

  const refreshCsrf = () => api.csrf().catch(() => {})

  useEffect(() => {
    ;(async () => {
      await refreshCsrf()
      try {
        setUser(await api.me())
      } catch {
        setUser(null)
      } finally {
        setLoading(false)
      }
    })()
  }, [])

  // A 401 on a normal API call while signed in means the server session ended
  // (30 minutes idle, or the server restarted): go back to sign-in with a message.
  const userRef = useRef(null)
  useEffect(() => {
    userRef.current = user
  }, [user])
  useEffect(() => {
    setUnauthorizedHandler(() => {
      if (userRef.current) setNotice('Your session has expired. Please sign in again.')
      setUser(null)
      refreshCsrf()
    })
  }, [])

  const login = useCallback(async (email, password) => {
    setNotice(null)
    try {
      await api.login(email, password)
    } catch (e) {
      if (e instanceof ApiError && e.status === 401) {
        throw new ApiError(401, 'Wrong email or password.')
      }
      if (e instanceof ApiError && e.status === 429) {
        throw new ApiError(429, 'Too many sign-in attempts. Please wait a minute and try again.')
      }
      if (e instanceof ApiError && e.status === 403) {
        // CSRF token missing or stale (e.g. the page was open a long time): get a new one and retry once.
        await refreshCsrf()
        await api.login(email, password)
      } else {
        throw e
      }
    }
    await refreshCsrf() // Spring issues a new CSRF token after login
    setUser(await api.me())
  }, [])

  const logout = useCallback(async () => {
    try {
      await api.logout()
    } finally {
      setUser(null)
      setNotice('You have signed out.')
      await refreshCsrf()
    }
  }, [])

  return (
    <AuthContext.Provider value={{ user, loading, notice, login, logout }}>
      {children}
    </AuthContext.Provider>
  )
}
