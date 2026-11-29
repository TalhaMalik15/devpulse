import { useEffect, useState } from 'react'
import { getRepositories } from './api'
import { ErrorMessage } from './components/ErrorMessage'
import { RepoDashboard } from './components/RepoDashboard'
import { fullName, RepoList } from './components/RepoList'
import { TrackForm } from './components/TrackForm'
import type { Repository } from './types'
import { useApi } from './useApi'

/**
 * Layout: track form and tracked repositories on the left, the selected repository's dashboard
 * on the right. State kept here: which repository is selected, and when to reload the list.
 * Everything else lives in the backend.
 */
export default function App() {
  const [reloadKey, setReloadKey] = useState(0)
  const repositories = useApi((signal) => getRepositories(signal), [reloadKey])
  const [selected, setSelected] = useState<string | null>(null)

  // Keep showing the last good list while a reload is in flight, so the page doesn't flash empty
  // every time a repository is tracked or untracked.
  const [lastList, setLastList] = useState<Repository[] | null>(null)
  useEffect(() => {
    if (repositories.status === 'success') setLastList(repositories.data)
  }, [repositories])

  const names = (lastList ?? []).map(fullName)
  // The selection must be a repository that's actually in the list (case-insensitive, like GitHub).
  // Otherwise (nothing picked yet, or the picked one was just untracked) fall back to the first.
  const current = names.find((n) => selected !== null && n.toLowerCase() === selected.toLowerCase()) ?? names[0] ?? null

  function reload() {
    setReloadKey((k) => k + 1)
  }

  return (
    <div className="app">
      <header className="topbar">
        <h1>DevPulse</h1>
        <span className="tagline">GitHub repository health and review turnaround</span>
      </header>

      <div className="layout">
        <aside className="sidebar">
          <TrackForm
            onTracked={(name) => {
              setSelected(name)
              reload()
            }}
          />

          <h2 className="sidebar-title">Tracked</h2>
          {repositories.status === 'error' && (
            <ErrorMessage {...repositories} context="Couldn't load repositories" />
          )}
          {lastList === null && repositories.status === 'loading' && <p className="muted">Loading…</p>}
          {lastList !== null && <RepoList repositories={lastList} selected={current} onSelect={setSelected} />}
        </aside>

        <main className="main">
          {current ? (
            // key={current}: switching repos remounts the dashboard, so no data from the
            // previous repository can ever be shown under the new name.
            <RepoDashboard
              key={current}
              owner={current.split('/')[0]}
              name={current.split('/')[1]}
              onUntracked={() => {
                setSelected(null)
                reload()
              }}
            />
          ) : (
            lastList !== null && <p className="muted">Track a repository to see its dashboard.</p>
          )}
        </main>
      </div>
    </div>
  )
}
