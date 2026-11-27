import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, describe, expect, it, vi } from 'vitest'
import { SendEventPage } from './SendEventPage.tsx'

function renderPage() {
  render(
    <MemoryRouter>
      <SendEventPage />
    </MemoryRouter>,
  )
}

describe('SendEventPage', () => {
  afterEach(() => vi.unstubAllGlobals())

  it('rejects a payload that is not JSON without calling the API', async () => {
    const fetch = vi.fn()
    vi.stubGlobal('fetch', fetch)
    renderPage()

    const payload = screen.getByLabelText('Payload (JSON object)')
    await userEvent.clear(payload)
    await userEvent.type(payload, 'not json')
    await userEvent.click(screen.getByRole('button', { name: 'Send event' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('not valid JSON')
    expect(fetch).not.toHaveBeenCalled()
  })

  it('sends the event and says how many endpoints will receive it', async () => {
    const fetch = vi.fn().mockResolvedValue(
      new Response(JSON.stringify({ id: 'abc12345', eventType: 'order.created', createdAt: '2026-01-01T00:00:00Z', deliveryCount: 2 }), {
        status: 202,
      }),
    )
    vi.stubGlobal('fetch', fetch)
    renderPage()

    await userEvent.click(screen.getByRole('button', { name: 'Send event' }))

    expect(await screen.findByRole('status')).toHaveTextContent('delivering to 2 endpoints')
    expect(fetch).toHaveBeenCalledOnce()
  })
})
