import { useCallback, useEffect, useRef, useState } from 'react'

type ApiState<T> = {
  data: T | undefined
  error: string | undefined
  reload: () => void
}

/**
 * Loads data with `load` and loads it again whenever `key` changes, every `refreshMs`
 * milliseconds if given, or when `reload()` is called. Responses that arrive after the component
 * unmounts or the key changes are ignored, so a slow old request can't overwrite newer data.
 */
export function useApi<T>(load: () => Promise<T>, key: string, refreshMs?: number): ApiState<T> {
  const [data, setData] = useState<T>()
  const [error, setError] = useState<string>()
  const [version, setVersion] = useState(0)

  // `load` is usually a new inline function on every render. Keeping the latest one in a ref
  // means the effect below restarts only when `key` (what is being loaded) changes.
  const loadRef = useRef(load)
  useEffect(() => {
    loadRef.current = load
  })

  useEffect(() => {
    let current = true
    const run = () =>
      loadRef.current().then(
        (result) => {
          if (current) {
            setData(result)
            setError(undefined)
          }
        },
        (failure: unknown) => {
          if (current) {
            setError(failure instanceof Error ? failure.message : String(failure))
          }
        },
      )
    void run()
    const timer = refreshMs ? window.setInterval(() => void run(), refreshMs) : undefined
    return () => {
      current = false
      window.clearInterval(timer)
    }
  }, [key, refreshMs, version])

  const reload = useCallback(() => setVersion((v) => v + 1), [])
  return { data, error, reload }
}
