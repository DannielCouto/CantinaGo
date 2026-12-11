import { useRef, useState, type FormEvent } from 'react'
import { importAccounts, importErrorsOf, type ImportError, type User } from './api'

const TEMPLATE = 'name,email,password,roles\nRita Nunes,rita.nunes@ua.test,palavra-passe,TECHNICIAN|STAFF\n'
const TEMPLATE_URL = `data:text/csv;charset=utf-8,${encodeURIComponent(TEMPLATE)}`

/** The import errors in Portuguese, by the code the API sends. */
const PROBLEMS: Record<string, string> = {
  HEADER: 'a primeira linha tem de ser name,email,password,roles',
  EMPTY: 'o ficheiro não tem contas',
  TOO_MANY_ROWS: 'no máximo 200 contas por ficheiro',
  COLUMNS: 'tem de ter 4 campos: nome, email, palavra-passe e papéis',
  NAME_MISSING: 'falta o nome',
  NAME_TOO_LONG: 'o nome tem mais de 100 caracteres',
  EMAIL_INVALID: 'email inválido',
  EMAIL_DUPLICATED: 'email repetido no ficheiro',
  EMAIL_TAKEN: 'já existe uma conta com este email',
  PASSWORD_TOO_SHORT: 'a palavra-passe tem menos de 8 caracteres',
  ROLES_MISSING: 'falta pelo menos um papel',
  ROLE_UNKNOWN: 'papel desconhecido',
  ROLE_NOT_ASSIGNABLE: 'não podes atribuir este papel',
}

function describe(e: ImportError) {
  const where = e.line > 0 ? `Linha ${e.line}` : 'Ficheiro'
  return `${where}: ${PROBLEMS[e.code] ?? e.message}`
}

interface Props {
  token: string
  onImported: (accounts: User[]) => void
}

/** SCRUM-1133: the administrator creates accounts in bulk from a CSV file; all or nothing. */
export default function AccountsImport({ token, onImported }: Props) {
  const input = useRef<HTMLInputElement>(null)
  const [file, setFile] = useState<File | null>(null)
  const [busy, setBusy] = useState(false)
  const [status, setStatus] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [lines, setLines] = useState<ImportError[]>([])

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (!file) return
    setStatus(null)
    setError(null)
    setLines([])
    setBusy(true)
    try {
      const created = await importAccounts(token, file)
      onImported(created)
      setStatus(created.length === 1 ? '1 conta criada.' : `${created.length} contas criadas.`)
      setFile(null)
      if (input.current) input.current.value = ''
    } catch (err) {
      const problems = importErrorsOf(err)
      if (problems.length > 0) {
        setError('O ficheiro tem erros. Nenhuma conta foi criada; corrige-os e carrega-o outra vez.')
        setLines(problems)
      } else {
        setError(err instanceof Error ? err.message : String(err))
      }
    } finally {
      setBusy(false)
    }
  }

  return (
    <form onSubmit={submit} aria-label="Importar contas">
      <h3>Importar contas de um ficheiro CSV</h3>
      <p className="muted">
        Uma conta por linha, com o cabeçalho <code>name,email,password,roles</code>. Separa vários papéis com{' '}
        <code>|</code>. Se alguma linha tiver erros, não é criada nenhuma conta.{' '}
        <a href={TEMPLATE_URL} download="contas-modelo.csv">
          Descarregar modelo
        </a>
      </p>
      <label>
        Ficheiro CSV
        <input
          ref={input}
          type="file"
          accept=".csv,text/csv"
          onChange={(e) => setFile(e.target.files?.[0] ?? null)}
        />
      </label>
      <button type="submit" disabled={!file || busy}>
        Importar
      </button>
      {status && (
        <p aria-live="polite" className="ok">
          {status}
        </p>
      )}
      {error && (
        <div role="alert" className="error">
          <p>{error}</p>
          {lines.length > 0 && (
            <ul aria-label="Erros do ficheiro">
              {lines.map((l) => (
                <li key={`${l.line}-${l.code}`}>{describe(l)}</li>
              ))}
            </ul>
          )}
        </div>
      )}
    </form>
  )
}
