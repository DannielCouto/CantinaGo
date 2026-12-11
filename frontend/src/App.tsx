import { useEffect, useRef, useState } from 'react'
import { onSessionRefused, refreshSession, type Session } from './api'
import AssistancePanel from './AssistancePanel'
import CourierApplicationCard from './CourierApplicationCard'
import CourierApplicationsPanel from './CourierApplicationsPanel'
import CourierCoveragePanel from './CourierCoveragePanel'
import CourierSpace from './CourierSpace'
import CustomerPanel from './CustomerPanel'
import DeliveryRulesPanel from './DeliveryRulesPanel'
import FleetPanel from './FleetPanel'
import RebalancePanel from './RebalancePanel'
import KpiPanel from './KpiPanel'
import LoginForm from './LoginForm'
import MenuBrowser from './MenuBrowser'
import PayoutsPanel from './PayoutsPanel'
import ProblemsPanel from './ProblemsPanel'
import ReassignPanel from './ReassignPanel'
import RulesPanel from './RulesPanel'
import ServiceAreaPanel from './ServiceAreaPanel'
import SpaceChooser from './SpaceChooser'
import StaffPanel from './StaffPanel'
import StationBrowser from './StationBrowser'
import { ALL_ROLES, OPERATIONAL_ROLES } from './roles'
import TeamAccountsPanel from './TeamAccountsPanel'
import TechnicalMetricsPanel from './TechnicalMetricsPanel'
import TechnicianPanel from './TechnicianPanel'
import TicketsPanel from './TicketsPanel'
import { loadSession, loadSpace, saveSession, saveSpace } from './session'
import { SPACES, spacesOf, type Space } from './spaces'

function ManagementSpace({ session }: { session: Session }) {
  const { token, user } = session
  const operator = user.roles.includes('OPERATOR')
  const manager = user.roles.includes('MANAGER')
  const admin = user.roles.includes('ADMIN')
  return (
    <>
      {operator && <AssistancePanel token={token} />}
      {operator && <ProblemsPanel token={token} />}
      {manager && <ReassignPanel token={token} />}
      {manager && <CourierApplicationsPanel token={token} />}
      {(manager || admin) && (
        <TeamAccountsPanel token={token} assignable={admin ? ALL_ROLES : OPERATIONAL_ROLES} canImport={admin} />
      )}
      {manager && <KpiPanel token={token} />}
      {manager && <RulesPanel token={token} />}
      {manager && <ServiceAreaPanel token={token} />}
      {manager && <DeliveryRulesPanel token={token} />}
      {(manager || admin) && <CourierCoveragePanel token={token} />}
      {(manager || admin) && <PayoutsPanel token={token} />}
      {(manager || admin) && <TechnicalMetricsPanel token={token} />}
      {(operator || manager) && <TicketsPanel token={token} canManage={operator} />}
      {user.roles.includes('TECHNICIAN') && <TechnicianPanel token={token} />}
      {(operator || manager) && <FleetPanel token={token} canManage={operator} />}
      {(operator || manager) && <RebalancePanel token={token} canMove={operator} />}
      <StationBrowser />
    </>
  )
}

export default function App() {
  const [session, setSession] = useState<Session | null>(loadSession)
  const [chosen, setChosen] = useState<string | null>(loadSpace)
  const [expired, setExpired] = useState(false)

  const spaces = session ? spacesOf(session.user.roles) : []
  const space = spaces.length === 1 ? spaces[0] : spaces.find((s) => s === chosen)

  function choose(next: Space | null) {
    saveSpace(next)
    setChosen(next)
  }

  // The token in use now, so that a late answer for an earlier session (or after logout) is dropped.
  const currentToken = useRef(session?.token)
  useEffect(() => {
    currentToken.current = session?.token
  }, [session])

  function changeSession(next: Session | null) {
    currentToken.current = next?.token
    saveSession(next)
    setSession(next)
    choose(null)
    setExpired(false)
  }

  // SCRUM-30: once approved, the roles in the token are stale; get a new one and stay where they are.
  async function applicationApproved() {
    if (!session) return
    const asked = session.token
    const next = await refreshSession(asked)
    if (currentToken.current !== asked) return
    currentToken.current = next.token
    choose('customer')
    saveSession(next)
    setSession(next)
  }

  // Without this, every list would just look empty once the session stops being valid.
  const token = session?.token
  useEffect(
    () =>
      onSessionRefused((refused) => {
        if (refused !== token) return // a late answer to an earlier session
        saveSession(null)
        saveSpace(null)
        setSession(null)
        setChosen(null)
        setExpired(true)
      }),
    [token],
  )

  return (
    <div className="app" data-space={space}>
      <header className="topbar">
        <div className="topbar-in">
          <h1>CantinaGo</h1>
          {space && <span className="space-name">{SPACES[space].name}</span>}
          {session && (
            <div className="whoami">
              <span className="name">{session.user.name}</span>
              {space && spaces.length > 1 && (
                <button type="button" className="secondary small" onClick={() => choose(null)}>
                  Mudar de espaço
                </button>
              )}
              <button type="button" className="secondary small" onClick={() => changeSession(null)}>
                Sair
              </button>
            </div>
          )}
        </div>
      </header>

      <main className="page">
        {!session && (
          <>
            <section aria-label="Bem-vindo" className="welcome">
              <p className="lede">Refeições da UA entregues por estudantes, nas e-bikes da universidade</p>
              {expired && (
                <p role="alert" className="error">
                  A tua sessão expirou. Entra outra vez.
                </p>
              )}
              <LoginForm onLogin={changeSession} />
            </section>
            <MenuBrowser />
            <StationBrowser />
          </>
        )}
        {session && !space && <SpaceChooser name={session.user.name} spaces={spaces} onChoose={choose} />}
        {session && space === 'customer' && (
          <>
            {!session.user.roles.includes('COURIER') && (
              <CourierApplicationCard token={session.token} onApproved={applicationApproved} />
            )}
            <CustomerPanel token={session.token} />
          </>
        )}
        {session && space === 'courier' && <CourierSpace token={session.token} />}
        {session && space === 'staff' && (
          <>
            <StaffPanel token={session.token} />
            <StationBrowser />
          </>
        )}
        {session && space === 'management' && <ManagementSpace session={session} />}
      </main>
    </div>
  )
}
