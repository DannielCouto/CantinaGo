import { useState } from 'react'
import type { Session } from './api'
import CourierPanel from './CourierPanel'
import CustomerPanel from './CustomerPanel'
import DeliveriesPanel from './DeliveriesPanel'
import FleetPanel from './FleetPanel'
import LoginForm from './LoginForm'
import MenuBrowser from './MenuBrowser'
import StaffPanel from './StaffPanel'
import RulesPanel from './RulesPanel'
import TechnicianPanel from './TechnicianPanel'
import TicketsPanel from './TicketsPanel'
import StationBrowser from './StationBrowser'
import { loadSession, saveSession } from './session'

export default function App() {
  const [session, setSession] = useState<Session | null>(loadSession)

  function changeSession(next: Session | null) {
    saveSession(next)
    setSession(next)
  }

  return (
    <main className="page">
      <header className="masthead">
        <div>
          <h1>CantinaGo</h1>
          <p className="lede">Refeições da UA entregues por estudantes, nas e-bikes da universidade</p>
        </div>
        {session ? (
          <div className="whoami">
            <span className="name">{session.user.name}</span>
            <button type="button" className="secondary" onClick={() => changeSession(null)}>
              Sair
            </button>
          </div>
        ) : (
          <LoginForm onLogin={changeSession} />
        )}
      </header>

      {session?.user.roles.includes('STAFF') && <StaffPanel token={session.token} />}
      {!session && <MenuBrowser />}
      {session?.user.roles.includes('CUSTOMER') && <CustomerPanel token={session.token} />}
      {session?.user.roles.includes('MANAGER') && <RulesPanel token={session.token} />}
      {session && (session.user.roles.includes('OPERATOR') || session.user.roles.includes('MANAGER')) && (
        <TicketsPanel token={session.token} canManage={session.user.roles.includes('OPERATOR')} />
      )}
      {session?.user.roles.includes('TECHNICIAN') && <TechnicianPanel token={session.token} />}
      {session && (session.user.roles.includes('OPERATOR') || session.user.roles.includes('MANAGER')) && (
        <FleetPanel token={session.token} canManage={session.user.roles.includes('OPERATOR')} />
      )}

      {session?.user.roles.includes('COURIER') && <DeliveriesPanel token={session.token} />}
      {session?.user.roles.includes('COURIER') ? <CourierPanel token={session.token} /> : <StationBrowser />}
    </main>
  )
}
