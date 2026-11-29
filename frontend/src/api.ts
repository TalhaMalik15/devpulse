// The only module that talks to the backend. Components call these functions and never
// build URLs or parse errors themselves, mirroring how GitHubClient is the only Java class
// that talks to GitHub.

import type { HistoryResponse, ProblemDetail, Repository, RepositorySummary, ReviewReport } from './types'

/**
 * An HTTP error response.
 *
 * `fromServer` is true when the body was our backend's Problem Details JSON, i.e. the backend is
 * up and is telling us what went wrong. When false (no JSON body), something in between answered
 * instead, typically the dev proxy reporting that the backend isn't running.
 */
export class ApiError extends Error {
  readonly status: number
  readonly fromServer: boolean

  constructor(status: number, message: string, fromServer: boolean) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.fromServer = fromServer
  }
}

/** True when the failure means "the backend can't be reached", rather than "the backend said no". */
export function isBackendUnreachable(error: unknown): boolean {
  if (error instanceof ApiError) return !error.fromServer
  return error instanceof TypeError // fetch rejects with TypeError when there's no connection at all
}

/**
 * Builds "/api/repositories/{owner}/{name}/..." with each part URL-encoded, so a value
 * can never change the shape of the path (e.g. inject "../" or "?").
 */
export function repoPath(owner: string, name: string, suffix = ''): string {
  return `/api/repositories/${encodeURIComponent(owner)}/${encodeURIComponent(name)}${suffix}`
}

async function request(path: string, method: 'GET' | 'POST' | 'DELETE', signal?: AbortSignal): Promise<Response> {
  const response = await fetch(path, { method, headers: { Accept: 'application/json' }, signal })
  if (!response.ok) {
    const problem = await readProblem(response)
    throw new ApiError(
      response.status,
      problem?.detail ?? `Request failed (HTTP ${response.status})`,
      problem !== null,
    )
  }
  return response
}

async function getJson<T>(path: string, signal?: AbortSignal): Promise<T> {
  return (await (await request(path, 'GET', signal)).json()) as T
}

/** The backend's Problem Details body, or null if the response wasn't one. */
async function readProblem(response: Response): Promise<ProblemDetail | null> {
  try {
    const body = (await response.json()) as ProblemDetail
    if (body && typeof body === 'object' && typeof body.detail === 'string' && body.detail.length > 0) {
      return body
    }
  } catch {
    // Not JSON.
  }
  return null
}

export function getRepositories(signal?: AbortSignal): Promise<Repository[]> {
  return getJson('/api/repositories', signal)
}

export function getSummary(owner: string, name: string, signal?: AbortSignal): Promise<RepositorySummary> {
  return getJson(repoPath(owner, name, '/summary'), signal)
}

export function getReviews(owner: string, name: string, days: number, signal?: AbortSignal): Promise<ReviewReport> {
  return getJson(repoPath(owner, name, `/reviews?days=${encodeURIComponent(days)}`), signal)
}

export function getHistory(owner: string, name: string, days: number, signal?: AbortSignal): Promise<HistoryResponse> {
  return getJson(repoPath(owner, name, `/history?days=${encodeURIComponent(days)}`), signal)
}

/** Start tracking. Resolves with the repository as GitHub spells it. */
export async function trackRepository(owner: string, name: string): Promise<Repository> {
  return (await (await request(repoPath(owner, name), 'POST')).json()) as Repository
}

export async function untrackRepository(owner: string, name: string): Promise<void> {
  await request(repoPath(owner, name), 'DELETE')
}
