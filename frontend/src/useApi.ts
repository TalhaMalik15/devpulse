import { useEffect, useRef, useState } from 'react'
import { isBackendUnreachable } from './api'

export type ApiState<T> =
  | { status: 'loading' }
  | { status: 'error'; message: string; backendUnreachable: boolean }
  | { status: 'success'; data: T }

/** The current request's state, plus the data from the most recent successful request. */
export type ApiResult<T> = ApiState<T> & { lastData: T | null }

interface Settled<T> {
  key: string
  state: ApiState<T>
}

/**
 * Runs an API call and tracks loading / error / success.
 *
 * TIMING: when `deps` change (e.g. the user clicks another repository), the previous request
 * is aborted and its result ignored. Without this, a slow response for the old repository
 * could arrive after the new one and overwrite it: a classic race condition. Each result is
 * stored with the `deps` it belongs to, so a result for other `deps` is never shown: until the
 * current request settles, the state is "loading".
 *
 * `lastData` keeps the last successful data across reloads, so a list can stay on screen while
 * it refreshes instead of flashing empty.
 *
 * @param load receives an AbortSignal to pass to fetch
 * @param deps re-run the call when any of these change (strings, numbers, booleans)
 */
export function useApi<T>(load: (signal: AbortSignal) => Promise<T>, deps: readonly unknown[]): ApiResult<T> {
  const key = JSON.stringify(deps)
  const [settled, setSettled] = useState<Settled<T> | null>(null)
  const [lastData, setLastData] = useState<T | null>(null)

  // Callers pass a new arrow function on every render; keep the latest one without making it a
  // reason to refetch. `deps` alone says when the request should change.
  const loadRef = useRef(load)
  useEffect(() => {
    loadRef.current = load
  })

  useEffect(() => {
    const controller = new AbortController()
    loadRef.current(controller.signal).then(
      (data) => {
        if (controller.signal.aborted) return
        setSettled({ key, state: { status: 'success', data } })
        setLastData(data)
      },
      (error: unknown) => {
        if (controller.signal.aborted) return // superseded or unmounted: not a real error
        setSettled({
          key,
          state: {
            status: 'error',
            message: error instanceof Error ? error.message : 'Something went wrong',
            backendUnreachable: isBackendUnreachable(error),
          },
        })
      },
    )
    return () => controller.abort()
  }, [key])

  const state: ApiState<T> = settled !== null && settled.key === key ? settled.state : { status: 'loading' }
  return { ...state, lastData }
}
