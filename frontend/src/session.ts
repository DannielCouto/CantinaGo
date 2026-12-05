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

const SPACE_KEY = 'cantinago.space'

/** The space last chosen; the caller checks that the user still has a role for it. */
export function loadSpace(): string | null {
  try {
    return localStorage.getItem(SPACE_KEY)
  } catch {
    return null
  }
}

export function saveSpace(space: string | null): void {
  try {
    if (space) localStorage.setItem(SPACE_KEY, space)
    else localStorage.removeItem(SPACE_KEY)
  } catch {
    // storage unavailable: the choice just lasts until the page is closed
  }
}
