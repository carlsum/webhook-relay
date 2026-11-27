import { Link } from 'react-router'
import { api } from '../api.ts'
import { DeliveryTable } from '../components/DeliveryTable.tsx'
import { useApi } from '../useApi.ts'

const REFRESH_MS = 5000

export function OverviewPage() {
  const stats = useApi(() => api.stats(), 'stats', REFRESH_MS)
  const recent = useApi(() => api.listDeliveries({ limit: 10 }), 'recent', REFRESH_MS)
  const last24Hours = stats.data?.last24Hours

  return (
    <>
      <h1>Overview</h1>
      {(stats.error || recent.error) && (
        <p className="error" role="alert">
          {stats.error ?? recent.error}
        </p>
      )}
      <div className="tiles">
        <Tile label="Endpoints" value={stats.data?.endpoints} />
        <Tile label="Delivered, last 24h" value={last24Hours?.succeeded} tone="good" />
        <Tile label="Pending" value={last24Hours?.pending} />
        <Tile label="Failed, last 24h" value={last24Hours?.failed} tone="bad" />
      </div>
      <section className="card">
        <div className="card-header">
          <h2>Recent deliveries</h2>
          <Link to="/deliveries">View all</Link>
        </div>
        <DeliveryTable deliveries={recent.data?.items} />
      </section>
    </>
  )
}

function Tile({ label, value, tone }: { label: string; value: number | undefined; tone?: 'good' | 'bad' }) {
  return (
    <div className={`tile ${tone && value ? `tile-${tone}` : ''}`}>
      <div className="tile-value">{value ?? '–'}</div>
      <div className="tile-label">{label}</div>
    </div>
  )
}
