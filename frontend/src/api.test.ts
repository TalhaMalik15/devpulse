import { describe, expect, it, vi } from 'vitest'
import {
  ApiError,
  getHistory,
  getRepositories,
  getReviews,
  getSummary,
  isBackendUnreachable,
  repoPath,
  trackRepository,
  untrackRepository,
} from './api'

function jsonResponse(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('repoPath', () => {
  it('builds the repository path', () => {
    expect(repoPath('facebook', 'react', '/summary')).toBe('/api/repositories/facebook/react/summary')
  })

  it('encodes each part so a value cannot change the path', () => {
    expect(repoPath('../admin', 'x?y=1')).toBe('/api/repositories/..%2Fadmin/x%3Fy%3D1')
  })
})

describe('API client', () => {
  it('returns parsed JSON on success', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse(200, [{ owner: 'a', name: 'b' }]))

    const repos = await getRepositories()

    expect(repos).toEqual([{ owner: 'a', name: 'b' }])
    expect(fetchMock).toHaveBeenCalledWith('/api/repositories', expect.objectContaining({ method: 'GET' }))
  })

  it('calls the right URLs and methods', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockImplementation(() => Promise.resolve(jsonResponse(200, {})))

    await getSummary('facebook', 'react')
    await getReviews('facebook', 'react', 30)
    await getHistory('facebook', 'react', 7)
    await trackRepository('junit-team', 'junit-framework')
    await untrackRepository('junit-team', 'junit-framework')

    expect(fetchMock.mock.calls.map((call) => [call[0], call[1]?.method])).toEqual([
      ['/api/repositories/facebook/react/summary', 'GET'],
      ['/api/repositories/facebook/react/reviews?days=30', 'GET'],
      ['/api/repositories/facebook/react/history?days=7', 'GET'],
      ['/api/repositories/junit-team/junit-framework', 'POST'],
      ['/api/repositories/junit-team/junit-framework', 'DELETE'],
    ])
  })

  it('surfaces the backend Problem Details message and marks it as from the server', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(
      jsonResponse(503, { title: 'Service Unavailable', status: 503, detail: "GitHub's rate limit has been reached." }),
    )

    const error = await getSummary('a', 'b').catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(503)
    expect((error as ApiError).message).toBe("GitHub's rate limit has been reached.")
    expect(isBackendUnreachable(error)).toBe(false) // the backend answered: don't blame the connection
  })

  it('treats a non-JSON error (e.g. the dev proxy with the backend down) as unreachable', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValue(new Response('', { status: 500 }))

    const error = await getRepositories().catch((e: unknown) => e)

    expect((error as ApiError).message).toBe('Request failed (HTTP 500)')
    expect(isBackendUnreachable(error)).toBe(true)
  })

  it('treats a network failure as unreachable', () => {
    expect(isBackendUnreachable(new TypeError('Failed to fetch'))).toBe(true)
    expect(isBackendUnreachable(new Error('something else'))).toBe(false)
  })

  it('passes the abort signal through to fetch', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValue(jsonResponse(200, []))
    const controller = new AbortController()

    await getRepositories(controller.signal)

    expect(fetchMock).toHaveBeenCalledWith('/api/repositories', expect.objectContaining({ signal: controller.signal }))
  })
})
