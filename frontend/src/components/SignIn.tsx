import { useState, type FormEvent } from 'react'
import { ApiError, api, setApiKey } from '../api.ts'
import { messageOf } from '../format.ts'

export function SignIn({ onSignIn }: { onSignIn: (key: string) => void }) {
  const [key, setKey] = useState('')
  const [error, setError] = useState<string>()
  const [checking, setChecking] = useState(false)

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const trimmed = key.trim()
    setChecking(true)
    setError(undefined)
    setApiKey(trimmed)
    try {
      await api.stats() // check the key before showing the dashboard
      onSignIn(trimmed)
    } catch (failure) {
      setApiKey(null)
      setError(failure instanceof ApiError && failure.status === 401 ? 'That API key was not accepted.' : messageOf(failure))
    } finally {
      setChecking(false)
    }
  }

  return (
    <div className="sign-in">
      <form className="card" onSubmit={submit}>
        <h1>Webhook Relay</h1>
        <p className="muted">
          Enter an API key to open the dashboard. Running locally with <code>mvn spring-boot:test-run</code>, a key is
          printed when the app starts.
        </p>
        <label>
          API key
          <input type="password" value={key} onChange={(e) => setKey(e.target.value)} autoFocus required />
        </label>
        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}
        <button type="submit" disabled={checking}>
          {checking ? 'Checking…' : 'Sign in'}
        </button>
      </form>
    </div>
  )
}
