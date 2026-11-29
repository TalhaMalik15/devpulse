// A tiny stand-in for the GitHub REST API, used only by the end-to-end tests.
//
// The E2E tests run the real backend and the real dashboard, but pointing them at the real GitHub
// would make the tests slow, rate-limited and different every day. This server answers the few
// endpoints DevPulse calls with fixed, realistic data, so every run sees exactly the same world:
//
//   react/react   4 open PRs: #101 waiting 3 days, #102 reviewed after 5 hours, #103 reviewed
//                 only by a bot (so still waiting), #104 a draft; plus #90, merged last week after
//                 a 2-hour review. So: median 3.5h, P90 4.7h, 2 awaiting a first review.
//   ghost/*       does not exist (404), to test validation.
//   anything else a small healthy repository, so the seeded repositories sync cleanly.
//
// Timestamps are relative to "now", so the data always falls inside the dashboard's windows.
// Uses only Node's standard library: no dependencies.
import { createServer } from 'node:http'

const PORT = Number(process.env.FAKE_GITHUB_PORT ?? 9999)
const HOUR = 3600 * 1000
// One fixed "now", whole seconds, so every timestamp below is an exact number of hours apart.
const NOW = Math.floor(Date.now() / 1000) * 1000
const ago = (hours) => new Date(NOW - hours * HOUR).toISOString().replace(/\.\d{3}Z$/, 'Z')

function repo(owner, name, stars, id) {
  return {
    id,
    name,
    owner: { login: owner },
    html_url: `https://github.com/${owner}/${name}`,
    stargazers_count: stars,
    open_issues_count: 5,
    pushed_at: ago(1),
    default_branch: 'main',
    visibility: 'public',
  }
}

function pull(owner, name, number, title, author, createdHoursAgo, extra = {}) {
  return {
    id: 50000 + number,
    number,
    title,
    user: { login: author },
    html_url: `https://github.com/${owner}/${name}/pull/${number}`,
    created_at: ago(createdHoursAgo),
    updated_at: ago(Math.min(createdHoursAgo, 1)),
    draft: false,
    requested_reviewers: [],
    requested_teams: [],
    closed_at: null,
    merged_at: null,
    ...extra,
  }
}

const REACT_OPEN = [
  pull('react', 'react', 101, 'Fix hydration warning in Suspense', 'alice', 72, {
    requested_reviewers: [{ login: 'carol' }],
  }),
  pull('react', 'react', 102, 'Speed up reconciliation of large lists', 'bob', 48),
  pull('react', 'react', 103, 'Bump eslint-plugin version', 'dave', 30),
  pull('react', 'react', 104, 'WIP: experimental compiler flag', 'erin', 20, { draft: true }),
]
const REACT_MERGED = pull('react', 'react', 90, 'Document useOptimistic', 'frank', 24 * 7, {
  closed_at: ago(24 * 6),
  merged_at: ago(24 * 6),
})

const REVIEWS = {
  101: [],
  102: [{ id: 9102, user: { login: 'carol', type: 'User' }, state: 'APPROVED', submitted_at: ago(43) }], // 5 hours after creation
  103: [{ id: 9103, user: { login: 'dependabot[bot]', type: 'Bot' }, state: 'COMMENTED', submitted_at: ago(29) }],
  104: [],
  90: [{ id: 9090, user: { login: 'gina', type: 'User' }, state: 'APPROVED', submitted_at: ago(24 * 7 - 2) }],
}

const ISSUES = [1, 2, 3].map((n) => ({
  number: n,
  title: `Issue ${n}`,
  user: { login: 'reporter' },
  html_url: `https://github.com/example/issues/${n}`,
  created_at: ago(24 * 10 * n),
  updated_at: ago(24 * n),
  comments: n,
  labels: [],
}))

// A stable fake GitHub id per repository name.
function idFor(fullName) {
  let hash = 0
  for (const ch of fullName) hash = (hash * 31 + ch.charCodeAt(0)) % 1_000_000_007
  return hash
}

function send(res, status, body) {
  res.writeHead(status, { 'content-type': 'application/json' })
  res.end(JSON.stringify(body))
}

createServer((req, res) => {
  const url = new URL(req.url, `http://${req.headers.host}`)
  const parts = url.pathname.split('/').filter(Boolean) // repos, owner, name, ...rest
  if (parts[0] !== 'repos' || parts.length < 3) return send(res, 404, { message: 'Not Found' })
  const [, owner, name, section, number, sub] = parts
  const isReact = owner.toLowerCase() === 'react' && name.toLowerCase() === 'react'

  if (owner.toLowerCase() === 'ghost') return send(res, 404, { message: 'Not Found' })
  if (!section)
    return send(
      res,
      200,
      isReact
        ? repo('react', 'react', 240000, 10270250)
        : repo(owner, name, 1000, idFor(`${owner}/${name}`.toLowerCase())),
    )
  if (section === 'issues') return send(res, 200, ISSUES)
  if (section === 'pulls' && !number) {
    if (!isReact) return send(res, 200, [])
    const all = url.searchParams.get('state') === 'all'
    return send(res, 200, all ? [...REACT_OPEN, REACT_MERGED] : REACT_OPEN)
  }
  if (section === 'pulls' && sub === 'reviews') return send(res, 200, isReact ? (REVIEWS[number] ?? []) : [])
  return send(res, 404, { message: 'Not Found' })
}).listen(PORT, '127.0.0.1', () => {
  console.warn(`fake GitHub API listening on http://127.0.0.1:${PORT}`)
})
