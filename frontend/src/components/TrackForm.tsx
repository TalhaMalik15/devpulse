import { useState, type FormEvent } from 'react'
import { trackRepository } from '../api'
import { parseRepoInput } from '../format'

interface TrackFormProps {
  /** Called with the repository's name as GitHub spells it, once the backend has saved it. */
  onTracked: (fullName: string) => void
}

/** "Track a repository" box: accepts owner/name or a GitHub URL. */
export function TrackForm({ onTracked }: TrackFormProps) {
  const [value, setValue] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function handleSubmit(event: FormEvent) {
    event.preventDefault()
    if (busy) return                                   // ignore double-submits while a request is in flight
    const parsed = parseRepoInput(value)
    if (!parsed.ok) {
      setError(parsed.error)                           // caught before any request is sent
      return
    }
    setBusy(true)
    setError(null)
    try {
      const repo = await trackRepository(parsed.owner, parsed.name)
      setValue('')
      onTracked(`${repo.owner}/${repo.name}`)
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Could not track that repository')
    } finally {
      setBusy(false)
    }
  }

  return (
    <form className="track-form" onSubmit={handleSubmit} noValidate>
      <label htmlFor="track-input" className="sidebar-title">
        Track a repository
      </label>
      <div className="track-row">
        <input
          id="track-input"
          type="text"
          placeholder="owner/name"
          autoComplete="off"
          spellCheck={false}
          maxLength={200}
          value={value}
          onChange={(e) => setValue(e.target.value)}
          aria-invalid={error !== null}
          aria-describedby={error ? 'track-error' : undefined}
        />
        <button type="submit" className="button-primary" disabled={busy}>
          {busy ? 'Adding…' : 'Track'}
        </button>
      </div>
      {error && (
        <p id="track-error" role="alert" className="error small">
          {error}
        </p>
      )}
    </form>
  )
}
