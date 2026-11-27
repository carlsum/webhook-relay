import { useCallback, useEffect, useState } from 'react'
import { NavLink, Route, Routes } from 'react-router'
import { UNAUTHORIZED_EVENT, getApiKey, setApiKey } from './api.ts'
import { SignIn } from './components/SignIn.tsx'
import { DeliveriesPage } from './pages/DeliveriesPage.tsx'
import { DeliveryPage } from './pages/DeliveryPage.tsx'
import { EndpointsPage } from './pages/EndpointsPage.tsx'
import { OverviewPage } from './pages/OverviewPage.tsx'
import { SendEventPage } from './pages/SendEventPage.tsx'

export default function App() {
  const [apiKey, setKey] = useState(getApiKey)

  const signOut = useCallback(() => {
    setApiKey(null)
    setKey(null)
  }, [])

  // The API client fires this when the stored key is rejected (revoked, or a different server).
  useEffect(() => {
    window.addEventListener(UNAUTHORIZED_EVENT, signOut)
    return () => window.removeEventListener(UNAUTHORIZED_EVENT, signOut)
  }, [signOut])

  if (!apiKey) {
    return (
      <SignIn
        onSignIn={(key) => {
          setApiKey(key)
          setKey(key)
        }}
      />
    )
  }

  return (
    <div className="layout">
      <aside className="sidebar">
        <div className="brand">
          <img src="/favicon.svg" alt="" width={28} height={28} />
          Webhook Relay
        </div>
        <nav>
          <NavLink to="/" end>
            Overview
          </NavLink>
          <NavLink to="/deliveries">Deliveries</NavLink>
          <NavLink to="/endpoints">Endpoints</NavLink>
          <NavLink to="/send">Send event</NavLink>
        </nav>
        <button type="button" className="link-button sign-out" onClick={signOut}>
          Sign out
        </button>
      </aside>
      <main className="content">
        <Routes>
          <Route path="/" element={<OverviewPage />} />
          <Route path="/deliveries" element={<DeliveriesPage />} />
          <Route path="/deliveries/:id" element={<DeliveryPage />} />
          <Route path="/endpoints" element={<EndpointsPage />} />
          <Route path="/send" element={<SendEventPage />} />
          <Route path="*" element={<p>Page not found.</p>} />
        </Routes>
      </main>
    </div>
  )
}
