import { useState, type FormEvent } from 'react'
import { ApiError, login, type Session } from './api'

interface Props {
  onLogin: (session: Session) => void
}

/** US1.1: log in with the university account (simulated with email and password). */
export default function LoginForm({ onLogin }: Props) {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    try {
      onLogin(await login(email, password))
    } catch (err) {
      setError(
        err instanceof ApiError && err.status === 401
          ? 'Email ou palavra-passe errados.'
          : 'Não foi possível entrar. Tenta outra vez.',
      )
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="login" onSubmit={submit} aria-label="Entrar">
      <label>
        Email
        <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required autoComplete="username" />
      </label>
      <label>
        Palavra-passe
        <input
          type="password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
          autoComplete="current-password"
        />
      </label>
      <button type="submit" disabled={busy}>
        Entrar
      </button>
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}
    </form>
  )
}
