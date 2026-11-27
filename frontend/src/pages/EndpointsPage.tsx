import { useState, type FormEvent } from 'react'
import { ApiError, api } from '../api.ts'
import { dateTime, messageOf } from '../format.ts'
import type { EndpointWithSecret } from '../types.ts'
import { useApi } from '../useApi.ts'

export function EndpointsPage() {
  const endpoints = useApi(() => api.listEndpoints(), 'endpoints')
  const [secrets, setSecrets] = useState<Record<string, string>>({})
  const [actionError, setActionError] = useState<string>()

  async function run(action: () => Promise<unknown>) {
    setActionError(undefined)
    try {
      await action()
      endpoints.reload()
    } catch (failure) {
      setActionError(messageOf(failure))
    }
  }

  async function revealSecret(id: string) {
    try {
      const endpoint = await api.getEndpoint(id)
      setSecrets((current) => ({ ...current, [id]: endpoint.secret }))
    } catch (failure) {
      setActionError(messageOf(failure))
    }
  }

  return (
    <>
      <h1>Endpoints</h1>
      <NewEndpointForm
        onCreated={(endpoint) => {
          setSecrets((current) => ({ ...current, [endpoint.id]: endpoint.secret }))
          endpoints.reload()
        }}
      />
      {(endpoints.error || actionError) && (
        <p className="error" role="alert">
          {actionError ?? endpoints.error}
        </p>
      )}
      <section className="card">
        {!endpoints.data ? (
          <p className="muted">Loading…</p>
        ) : endpoints.data.length === 0 ? (
          <p className="muted">No endpoints yet. Add one above.</p>
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>URL</th>
                  <th>Events</th>
                  <th>Signing secret</th>
                  <th>Status</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {endpoints.data.map((endpoint) => (
                  <tr key={endpoint.id}>
                    <td className="break">
                      {endpoint.url}
                      {endpoint.description && <div className="muted">{endpoint.description}</div>}
                      <div className="muted small">Added {dateTime(endpoint.createdAt)}</div>
                    </td>
                    <td>{endpoint.eventTypes?.join(', ') ?? 'All'}</td>
                    <td>
                      {secrets[endpoint.id] ? (
                        <code className="secret">{secrets[endpoint.id]}</code>
                      ) : (
                        <button type="button" className="link-button" onClick={() => revealSecret(endpoint.id)}>
                          Reveal
                        </button>
                      )}
                    </td>
                    <td>
                      <button
                        type="button"
                        className={endpoint.enabled ? 'toggle on' : 'toggle'}
                        aria-pressed={endpoint.enabled}
                        onClick={() => run(() => api.setEndpointEnabled(endpoint.id, !endpoint.enabled))}
                      >
                        {endpoint.enabled ? 'Enabled' : 'Disabled'}
                      </button>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="link-button danger"
                        onClick={() => {
                          if (window.confirm(`Delete ${endpoint.url} and its delivery history?`)) {
                            void run(() => api.deleteEndpoint(endpoint.id))
                          }
                        }}
                      >
                        Delete
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </>
  )
}

function NewEndpointForm({ onCreated }: { onCreated: (endpoint: EndpointWithSecret) => void }) {
  const [url, setUrl] = useState('')
  const [description, setDescription] = useState('')
  const [eventTypes, setEventTypes] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [error, setError] = useState<string>()
  const [saving, setSaving] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    setSaving(true)
    setError(undefined)
    setErrors({})
    try {
      const types = eventTypes
        .split(',')
        .map((type) => type.trim())
        .filter(Boolean)
      const created = await api.createEndpoint({
        url: url.trim(),
        description: description.trim() || undefined,
        eventTypes: types.length > 0 ? types : undefined,
      })
      setUrl('')
      setDescription('')
      setEventTypes('')
      onCreated(created)
    } catch (failure) {
      if (failure instanceof ApiError && failure.problem?.errors) {
        setErrors(failure.problem.errors)
      }
      setError(messageOf(failure))
    } finally {
      setSaving(false)
    }
  }

  return (
    <form className="card form-grid" onSubmit={submit}>
      <h2>Add an endpoint</h2>
      <label>
        URL
        <input type="url" value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://example.com/webhooks" required />
        {errors.url && <span className="field-error">{errors.url}</span>}
      </label>
      <label>
        <span>
          Description <span className="muted">(optional)</span>
        </span>
        <input value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Order notifications" />
      </label>
      <label>
        <span>
          Event types <span className="muted">(comma-separated, empty for all)</span>
        </span>
        <input value={eventTypes} onChange={(e) => setEventTypes(e.target.value)} placeholder="order.created, order.paid" />
      </label>
      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
      <div>
        <button type="submit" disabled={saving}>
          {saving ? 'Adding…' : 'Add endpoint'}
        </button>
      </div>
    </form>
  )
}
