import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import App from './App'
import type { HistoryResponse, Repository, RepositorySummary, ReviewReport } from './types'

function repo(owner: string, name: string, stars: number): Repository {
  return { owner, name, url: `https://github.com/${owner}/${name}`, stars, openIssuesCount: 0, lastUpdatedAt: null }
}

const react = repo('facebook', 'react', 235000)
const vscode = repo('microsoft', 'vscode', 170000)

function summaryFor(repository: string, waiting: number): RepositorySummary {
  return {
    repository,
    generatedAt: '2026-11-04T12:00:00Z',
    openIssues: 300,
    staleIssues: 212,
    oldestOpenIssueAgeDays: 3000,
    openPullRequests: 214,
    draftPullRequests: 31,
    pullRequestsWaitingForReview: waiting,
    stalePullRequests: 140,
    oldestWaitingPullRequestAgeDays: 402,
    medianOpenPullRequestAgeDays: 96,
    staleThresholdDays: 30,
    truncated: true,
  }
}

function reviewsFor(repository: string): ReviewReport {
  return {
    repository,
    days: 30,
    since: '2026-10-05T12:00:00Z',
    trackedSince: '2026-11-04T12:00:00Z',
    pullRequestsOpened: 59,
    pullRequestsReviewed: 1,
    pullRequestsMerged: 8,
    awaitingFirstReview: 4,
    notYetChecked: 52,
    averageHoursToFirstReview: 0.5,
    medianHoursToFirstReview: 0.5,
    p90HoursToFirstReview: 0.5,
    topFirstReviewers: [{ reviewer: 'eps1lon', firstReviews: 1 }],
    longestWaiting: [
      {
        number: 38107,
        title: 'Honor noEmit',
        author: 'zhoubiao188',
        createdAt: '2026-11-04T00:18:27Z',
        hoursWaiting: 23.3,
      },
    ],
  }
}

function historyFor(repository: string): HistoryResponse {
  return { repository, days: 30, count: 0, snapshots: [] }
}

function json(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

type Routes = Record<string, () => Response | Promise<Response>>

/**
 * A fake backend keyed by "METHOD path" (GET may be written as just the path), so tests exercise
 * the real fetch -> render flow. An unexpected request fails the test loudly.
 */
function mockBackend(routes: Routes) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (input, init) => {
    const method = init?.method ?? 'GET'
    const path = input instanceof Request ? input.url : input.toString()
    const route = routes[`${method} ${path}`] ?? (method === 'GET' ? routes[path] : undefined)
    if (!route) throw new Error(`Unexpected request: ${method} ${path}`)
    return route()
  })
}

function dashboardRoutes(owner: string, name: string, waiting: number): Routes {
  const base = `/api/repositories/${owner}/${name}`
  return {
    [`${base}/summary`]: () => json(summaryFor(`${owner}/${name}`, waiting)),
    [`${base}/reviews?days=30`]: () => json(reviewsFor(`${owner}/${name}`)),
    [`${base}/history?days=30`]: () => json(historyFor(`${owner}/${name}`)),
  }
}

const defaultRoutes: Routes = {
  '/api/repositories': () => json([react, vscode]),
  ...dashboardRoutes('facebook', 'react', 18),
  ...dashboardRoutes('microsoft', 'vscode', 77),
}

describe('App: browsing', () => {
  it('lists tracked repositories and shows the first one by default', async () => {
    mockBackend(defaultRoutes)

    render(<App />)

    const nav = await screen.findByRole('navigation', { name: 'Tracked repositories' })
    expect(within(nav).getByText('facebook/react')).toBeInTheDocument()
    expect(within(nav).getByText('★ 235K')).toBeInTheDocument()
    expect(await screen.findByRole('heading', { name: 'facebook/react', level: 2 })).toBeInTheDocument()
    expect(await screen.findByText('18')).toBeInTheDocument()
    expect(await screen.findByText('Honor noEmit')).toBeInTheDocument()
    expect(await screen.findByText(/No history yet/)).toBeInTheDocument()
  })

  it('links waiting PRs to GitHub safely', async () => {
    mockBackend(defaultRoutes)

    render(<App />)

    const link = await screen.findByRole('link', { name: '#38107' })
    expect(link).toHaveAttribute('href', 'https://github.com/facebook/react/pull/38107')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  })

  it('switches dashboards when another repository is selected', async () => {
    mockBackend(defaultRoutes)
    const user = userEvent.setup()

    render(<App />)
    await user.click(await screen.findByRole('button', { name: /microsoft\/vscode/ }))

    expect(await screen.findByRole('heading', { name: 'microsoft/vscode', level: 2 })).toBeInTheDocument()
    expect(await screen.findByText('77')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /microsoft\/vscode/ })).toHaveAttribute('aria-current', 'true')
  })

  it('never shows a slow, outdated response after switching repositories', async () => {
    let releaseReact: (r: Response) => void = () => {}
    mockBackend({
      ...defaultRoutes,
      '/api/repositories/facebook/react/summary': () =>
        new Promise<Response>((resolve) => {
          releaseReact = resolve
        }),
    })
    const user = userEvent.setup()

    render(<App />)
    await user.click(await screen.findByRole('button', { name: /microsoft\/vscode/ }))
    expect(await screen.findByText('77')).toBeInTheDocument()

    releaseReact(json(summaryFor('facebook/react', 18))) // the stale response finally arrives
    await new Promise((resolve) => setTimeout(resolve, 0))

    expect(screen.queryByText('18')).not.toBeInTheDocument()
    expect(screen.getByRole('heading', { name: 'microsoft/vscode', level: 2 })).toBeInTheDocument()
  })

  it('handles having no tracked repositories', async () => {
    mockBackend({ '/api/repositories': () => json([]) })

    render(<App />)

    expect(await screen.findByText('No repositories tracked yet.')).toBeInTheDocument()
  })

  it('renders text from the API as text, never as HTML', async () => {
    const malicious = reviewsFor('facebook/react')
    malicious.longestWaiting[0].title = '<img src=x onerror="alert(1)">'
    mockBackend({ ...defaultRoutes, '/api/repositories/facebook/react/reviews?days=30': () => json(malicious) })

    const { container } = render(<App />)

    expect(await screen.findByText('<img src=x onerror="alert(1)">')).toBeInTheDocument()
    expect(container.querySelector('img')).toBeNull()
  })
})

describe('App: errors', () => {
  it("shows the backend's own message when the backend answers with an error", async () => {
    mockBackend({
      '/api/repositories': () =>
        json({ status: 503, detail: "GitHub's rate limit has been reached. Please try again later." }, 503),
    })

    render(<App />)

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent("Couldn't load repositories: GitHub's rate limit has been reached.")
    expect(alert).not.toHaveTextContent('port 8080') // the backend is clearly running
  })

  it('asks whether the backend is running only when it really cannot be reached', async () => {
    vi.spyOn(globalThis, 'fetch').mockRejectedValue(new TypeError('Failed to fetch'))

    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Is it running on port 8080?')
  })

  it('keeps the other sections working when one fails', async () => {
    mockBackend({
      ...defaultRoutes,
      '/api/repositories/facebook/react/reviews?days=30': () =>
        json({ status: 404, detail: 'Repository is not tracked, so it has no history: facebook/react' }, 404),
    })

    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent('Repository is not tracked')
    expect(await screen.findByText('18')).toBeInTheDocument()
  })
})

describe('App: tracking and untracking', () => {
  it('tracks a repository from a GitHub URL, then shows it', async () => {
    const junit = repo('junit-team', 'junit-framework', 6500)
    let tracked = false
    mockBackend({
      ...defaultRoutes,
      '/api/repositories': () => json(tracked ? [react, vscode, junit] : [react, vscode]),
      'POST /api/repositories/junit-team/junit-framework': () => {
        tracked = true
        return json(junit, 201)
      },
      ...dashboardRoutes('junit-team', 'junit-framework', 3),
    })
    const user = userEvent.setup()

    render(<App />)
    await user.type(await screen.findByLabelText('Track a repository'), 'https://github.com/junit-team/junit-framework')
    await user.click(screen.getByRole('button', { name: 'Track' }))

    expect(await screen.findByRole('heading', { name: 'junit-team/junit-framework', level: 2 })).toBeInTheDocument()
    expect(screen.getByLabelText('Track a repository')).toHaveValue('')
  })

  it('rejects an invalid name without contacting the backend', async () => {
    const fetchMock = mockBackend(defaultRoutes)
    const user = userEvent.setup()

    render(<App />)
    await user.type(await screen.findByLabelText('Track a repository'), '-bad/name')
    await user.click(screen.getByRole('button', { name: 'Track' }))

    expect(await screen.findByText(/Owner must be/)).toBeInTheDocument()
    expect(fetchMock.mock.calls.some((call) => call[1]?.method === 'POST')).toBe(false)
  })

  it("shows the backend's reason when tracking fails", async () => {
    mockBackend({
      ...defaultRoutes,
      'POST /api/repositories/nobody/nothing': () =>
        json({ status: 404, detail: 'Repository not found on GitHub: nobody/nothing' }, 404),
    })
    const user = userEvent.setup()

    render(<App />)
    await user.type(await screen.findByLabelText('Track a repository'), 'nobody/nothing')
    await user.click(screen.getByRole('button', { name: 'Track' }))

    expect(await screen.findByText('Repository not found on GitHub: nobody/nothing')).toBeInTheDocument()
  })

  it('untracks only after an explicit confirmation, then moves to another repository', async () => {
    let untracked = false
    const fetchMock = mockBackend({
      ...defaultRoutes,
      '/api/repositories': () => json(untracked ? [vscode] : [react, vscode]),
      'DELETE /api/repositories/facebook/react': () => {
        untracked = true
        return new Response(null, { status: 204 })
      },
    })
    const user = userEvent.setup()

    render(<App />)
    await screen.findByRole('heading', { name: 'facebook/react', level: 2 })
    await user.click(screen.getByRole('button', { name: 'Untrack' }))
    expect(screen.getByText('Stop tracking and delete its history?')).toBeInTheDocument()
    expect(fetchMock.mock.calls.some((call) => call[1]?.method === 'DELETE')).toBe(false) // nothing yet

    await user.click(screen.getByRole('button', { name: 'Yes, untrack' }))

    expect(await screen.findByRole('heading', { name: 'microsoft/vscode', level: 2 })).toBeInTheDocument()
    await waitFor(() => {
      const nav = screen.getByRole('navigation', { name: 'Tracked repositories' })
      expect(within(nav).queryByText('facebook/react')).not.toBeInTheDocument()
    })
  })

  it('cancelling the confirmation keeps the repository', async () => {
    const fetchMock = mockBackend(defaultRoutes)
    const user = userEvent.setup()

    render(<App />)
    await screen.findByRole('heading', { name: 'facebook/react', level: 2 })
    await user.click(screen.getByRole('button', { name: 'Untrack' }))
    await user.click(screen.getByRole('button', { name: 'Cancel' }))

    expect(screen.getByRole('button', { name: 'Untrack' })).toBeInTheDocument()
    expect(fetchMock.mock.calls.some((call) => call[1]?.method === 'DELETE')).toBe(false)
  })
})
