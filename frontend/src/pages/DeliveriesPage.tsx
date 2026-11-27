import { useSearchParams } from 'react-router'
import { api } from '../api.ts'
import { DeliveryTable } from '../components/DeliveryTable.tsx'
import type { DeliveryStatus } from '../types.ts'
import { useApi } from '../useApi.ts'

const FILTERS: { label: string; status?: DeliveryStatus }[] = [
  { label: 'All' },
  { label: 'Pending', status: 'pending' },
  { label: 'Succeeded', status: 'succeeded' },
  { label: 'Failed', status: 'failed' },
]

function parseStatus(value: string | null): DeliveryStatus | undefined {
  return FILTERS.find((filter) => filter.status === value)?.status
}

export function DeliveriesPage() {
  // Filter and page live in the URL, so they survive a reload and can be shared.
  const [params, setParams] = useSearchParams()
  const status = parseStatus(params.get('status'))
  const before = params.get('before') ?? undefined
  // Only the newest page refreshes itself; older pages stay put while you read them.
  const page = useApi(() => api.listDeliveries({ status, before, limit: 25 }), `${status}|${before}`, before ? undefined : 5000)

  const show = (next: { status?: DeliveryStatus; before?: string }) => {
    const query: Record<string, string> = {}
    if (next.status) query.status = next.status
    if (next.before) query.before = next.before
    setParams(query)
  }

  return (
    <>
      <h1>Deliveries</h1>
      <div className="filters" role="group" aria-label="Filter by status">
        {FILTERS.map((filter) => (
          <button
            key={filter.label}
            type="button"
            className={filter.status === status ? 'chip active' : 'chip'}
            aria-pressed={filter.status === status}
            onClick={() => show({ status: filter.status })}
          >
            {filter.label}
          </button>
        ))}
      </div>
      {page.error && (
        <p className="error" role="alert">
          {page.error}
        </p>
      )}
      <section className="card">
        <DeliveryTable deliveries={page.data?.items} />
        <div className="pager">
          {before && (
            <button type="button" className="secondary" onClick={() => show({ status })}>
              Newest
            </button>
          )}
          {page.data?.nextCursor && (
            <button type="button" className="secondary" onClick={() => show({ status, before: page.data?.nextCursor ?? undefined })}>
              Older
            </button>
          )}
        </div>
      </section>
    </>
  )
}
