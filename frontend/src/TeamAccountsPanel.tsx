import { useEffect, useState, type FormEvent } from 'react'
import { ApiError, createAccount, fetchCreatedAccounts, type Role, type User } from './api'
import AccountsImport from './AccountsImport'
import { ROLE_NAMES } from './roles'

const MIN_PASSWORD = 8

interface Props {
  token: string
  /** The roles this user may give: the operational ones for the manager, all for the administrator. */
  assignable: Role[]
  /** SCRUM-1133: the administrator also creates accounts in bulk from a CSV. */
  canImport?: boolean
}

function message(err: unknown, email: string) {
  if (err instanceof ApiError && err.status === 409) return `Já existe uma conta com o email ${email}.`
  if (err instanceof ApiError && err.status === 403) return 'Não podes atribuir esses papéis.'
  if (err instanceof ApiError && err.status === 400) return 'Dados inválidos: confirma o email e a palavra-passe.'
  return err instanceof Error ? err.message : String(err)
}

/** SCRUM-1133: the manager creates accounts for the team and sees the ones they created. */
export default function TeamAccountsPanel({ token, assignable, canImport = false }: Props) {
  const [accounts, setAccounts] = useState<User[] | null>(null)
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [roles, setRoles] = useState<Role[]>([])
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    let active = true
    fetchCreatedAccounts(token)
      .then((list) => active && setAccounts(list))
      .catch(() => active && setError('Não foi possível carregar as contas criadas.'))
    return () => {
      active = false
    }
  }, [token])

  function add(created: User[]) {
    setAccounts((list) => [...(list ?? []), ...created].sort((a, b) => a.name.localeCompare(b.name)))
  }

  function toggle(role: Role, on: boolean) {
    setRoles((current) => (on ? [...current, role] : current.filter((r) => r !== role)))
  }

  async function submit(e: FormEvent) {
    e.preventDefault()
    setError(null)
    setStatus(null)
    setBusy(true)
    try {
      const created = await createAccount(token, { name: name.trim(), email: email.trim(), password, roles })
      add([created])
      setStatus(`Conta de ${created.name} criada. Já pode entrar com a palavra-passe definida.`)
      setName('')
      setEmail('')
      setPassword('')
      setRoles([])
    } catch (err) {
      setError(message(err, email.trim()))
    } finally {
      setBusy(false)
    }
  }

  const ready = name.trim() !== '' && email.trim() !== '' && password.length >= MIN_PASSWORD && roles.length > 0

  return (
    <section aria-label="Contas da equipa" className="panel">
      <h2>Contas da equipa</h2>
      <form onSubmit={submit} aria-label="Criar conta">
        <label>
          Nome
          <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={100} />
        </label>
        <label>
          Email
          <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} required maxLength={150} />
        </label>
        <label>
          Palavra-passe inicial
          <input
            type="password"
            autoComplete="new-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
            minLength={MIN_PASSWORD}
            aria-describedby="password-hint"
          />
        </label>
        <p id="password-hint" className="muted">
          Pelo menos {MIN_PASSWORD} caracteres.
        </p>
        <fieldset>
          <legend>Papéis</legend>
          {assignable.map((role) => (
            <label key={role}>
              <input type="checkbox" checked={roles.includes(role)} onChange={(e) => toggle(role, e.target.checked)} />{' '}
              {ROLE_NAMES[role]}
            </label>
          ))}
        </fieldset>
        <button type="submit" disabled={!ready || busy}>
          Criar conta
        </button>
      </form>

      {status && (
        <p aria-live="polite" className="ok">
          {status}
        </p>
      )}
      {error && (
        <p role="alert" className="error">
          {error}
        </p>
      )}

      {canImport && <AccountsImport token={token} onImported={add} />}

      <h3>Contas criadas por ti</h3>
      {accounts?.length === 0 && <p className="empty">Ainda não criaste contas.</p>}
      {accounts && accounts.length > 0 && (
        <ul className="menu" aria-label="Contas criadas">
          {accounts.map((a) => (
            <li key={a.id} className="order">
              <strong>{a.name}</strong> <span className="muted">{a.email}</span>
              <span className="muted"> · {a.roles.map((r) => ROLE_NAMES[r]).join(', ')}</span>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
