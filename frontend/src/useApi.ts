import { useEffect, useState } from 'react'
import { isBackendUnreachable } from './api'

export type ApiState<T> =
  | { status: 'loading' }
  | { status: 'error'; message: string; backendUnreachable: boolean }
  | { status: 'success'; data: T }

/**
 * Runs an API call and tracks loading / error / success.
 *
 * TIMING: when `deps` change (e.g. the user clicks another repository), the previous request
 * is aborted and its result ignored. Without this, a slow response for the old repository
 * could arrive after the new one and overwrite it: a classic race condition.
 *
 * @param load receives an AbortSignal to pass to fetch
 * @param deps re-run the call when any of these change
 */
export function useApi<T>(load: (signal: AbortSignal) => Promise<T>, deps: readonly unknown[]): ApiState<T> {
  const [state, setState] = useState<ApiState<T>>({ status: 'loading' })

  useEffect(() => {
    const controller = new AbortController()
    setState({ status: 'loading' })
    load(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) setState({ status: 'success', data })
      },
      (error: unknown) => {
        if (controller.signal.aborted) return // superseded or unmounted: not a real error
        setState({
          status: 'error',
          message: error instanceof Error ? error.message : 'Something went wrong',
          backendUnreachable: isBackendUnreachable(error),
        })
      },
    )
    return () => controller.abort()
    // `load` is intentionally not a dependency: callers pass a new arrow function every
    // render, and `deps` already says when the request should change.
  }, deps)

  return state
}
