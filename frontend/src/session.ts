import type { Session } from './api'

const KEY = 'cantinago.session'

/** The session is a per-browser convenience; storage can be unavailable, so every access is guarded. */
export function loadSession(): Session | null {
  try {
    const raw = localStorage.getItem(KEY)
    return raw ? (JSON.parse(raw) as Session) : null
  } catch {
    return null
  }
}

export function saveSession(session: Session | null): void {
  try {
    if (session) localStorage.setItem(KEY, JSON.stringify(session))
    else localStorage.removeItem(KEY)
  } catch {
    // storage unavailable: the session just lasts until the page is closed
  }
}
