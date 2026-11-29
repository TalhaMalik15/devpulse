import type { Repository } from '../types'
import { formatCount } from '../format'

interface RepoListProps {
  repositories: Repository[]
  selected: string | null
  onSelect: (fullName: string) => void
}

export function fullName(repo: Repository): string {
  return `${repo.owner}/${repo.name}`
}

/** Sidebar list of tracked repositories. */
export function RepoList({ repositories, selected, onSelect }: RepoListProps) {
  if (repositories.length === 0) {
    return <p className="muted">No repositories tracked yet.</p>
  }
  return (
    <nav aria-label="Tracked repositories">
      <ul className="repo-list">
        {repositories.map((repo) => {
          const key = fullName(repo)
          return (
            <li key={key}>
              <button
                type="button"
                className={key === selected ? 'repo-item active' : 'repo-item'}
                aria-current={key === selected ? 'true' : undefined}
                title={key}
                onClick={() => onSelect(key)}
              >
                <span className="repo-name">{key}</span>
                <span className="repo-stars">★ {formatCount(repo.stars)}</span>
              </button>
            </li>
          )
        })}
      </ul>
    </nav>
  )
}
