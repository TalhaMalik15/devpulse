import { useState } from 'react'
import { untrackRepository } from '../api'

interface UntrackButtonProps {
  owner: string
  name: string
  onUntracked: () => void
}

/**
 * Untracking deletes the repository's stored history, which can't be undone, so it takes two
 * clicks: "Untrack", then an explicit confirmation that says exactly what will be lost.
 * (An inline confirmation instead of the browser's confirm() popup, which blocks the page.)
 */
export function UntrackButton({ owner, name, onUntracked }: UntrackButtonProps) {
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<string | null>(null)

  async function confirm() {
    setBusy(true)
    setError(null)
    try {
      await untrackRepository(owner, name)
      onUntracked()
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not untrack')
      setBusy(false)
    }
  }

  if (!confirming) {
    return (
      <button type="button" className="button-secondary" onClick={() => setConfirming(true)}>
        Untrack
      </button>
    )
  }
  return (
    <div className="confirm" role="group" aria-label="Confirm untrack">
      <span>Stop tracking and delete its history?</span>
      <button type="button" className="button-danger" onClick={() => void confirm()} disabled={busy}>
        {busy ? 'Removing…' : 'Yes, untrack'}
      </button>
      <button type="button" className="button-secondary" onClick={() => setConfirming(false)} disabled={busy}>
        Cancel
      </button>
      {error && (
        <span role="alert" className="error small">
          {error}
        </span>
      )}
    </div>
  )
}
