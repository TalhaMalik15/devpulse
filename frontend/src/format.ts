// Small display helpers, kept pure so they're trivial to test.

import type { Repository } from './types'

const compact = new Intl.NumberFormat('en-US', { notation: 'compact', maximumFractionDigits: 1 })

/** 235000 -> "235K" */
export function formatCount(value: number): string {
  return compact.format(value)
}

/** Hours with a sensible unit: 0.5 -> "30m", 7.5 -> "7.5h", 52 -> "2.2d"; null -> "—". */
export function formatHours(hours: number | null): string {
  if (hours === null) return '—'
  if (hours < 1) return `${Math.round(hours * 60)}m`
  if (hours < 48) return `${Number(hours.toFixed(1))}h`
  return `${Number((hours / 24).toFixed(1))}d`
}

/** Days, or "—" when the backend reported null (nothing to measure). */
export function formatDays(days: number | null): string {
  return days === null ? '—' : `${days}d`
}

// The same naming rules the backend enforces (RepositoryNames.java). Checking here is only for
// instant feedback while typing; the backend still validates everything it receives.
const OWNER_PATTERN = /^[A-Za-z0-9][A-Za-z0-9-]{0,38}$/
const NAME_PATTERN = /^[A-Za-z0-9._-]{1,100}$/

export type ParsedRepo = { ok: true; owner: string; name: string } | { ok: false; error: string }

/**
 * Accepts "owner/name" or a GitHub URL ("https://github.com/owner/name", with or without a
 * trailing path or ".git") and returns the owner and name, or a message explaining what's wrong.
 */
export function parseRepoInput(input: string): ParsedRepo {
  let text = input.trim()
  if (text === '') return { ok: false, error: 'Enter a repository as owner/name, e.g. facebook/react' }

  if (/^https?:\/\//i.test(text)) {
    let url: URL
    try {
      url = new URL(text)
    } catch {
      return { ok: false, error: 'That URL is not valid' }
    }
    if (url.hostname !== 'github.com') return { ok: false, error: 'Only github.com repositories can be tracked' }
    text = url.pathname.replace(/^\/+/, '')
  }

  const [owner = '', rawName = ''] = text.split('/')
  const name = rawName.replace(/\.git$/, '')
  if (!OWNER_PATTERN.test(owner)) {
    return { ok: false, error: 'Owner must be 1-39 letters, digits or hyphens, not starting with a hyphen' }
  }
  if (!NAME_PATTERN.test(name) || name === '.' || name === '..') {
    return { ok: false, error: "Repository name must be 1-100 letters, digits, '.', '-' or '_'" }
  }
  return { ok: true, owner, name }
}

const dateTime = new Intl.DateTimeFormat('en-US', {
  month: 'short',
  day: 'numeric',
  hour: 'numeric',
  minute: '2-digit',
})
const dateOnly = new Intl.DateTimeFormat('en-US', { month: 'short', day: 'numeric' })

/** "Nov 4, 6:00 PM" in the viewer's own time zone. */
export function formatDateTime(iso: string): string {
  return dateTime.format(new Date(iso))
}

/** "Nov 4" */
export function formatDate(iso: string): string {
  return dateOnly.format(new Date(iso))
}

const timeOnly = new Intl.DateTimeFormat('en-US', { hour: 'numeric', minute: '2-digit' })

/**
 * An axis label suited to the span being shown: times when everything falls within about two
 * days (otherwise both ends would read "Nov 4"), dates for longer spans.
 */
export function formatAxisTime(iso: string, spanMs: number): string {
  const TWO_DAYS = 48 * 60 * 60 * 1000
  return spanMs < TWO_DAYS ? `${dateOnly.format(new Date(iso))}, ${timeOnly.format(new Date(iso))}` : formatDate(iso)
}

/**
 * Only allow links to GitHub over HTTPS. URLs come from our API (which copies them from
 * GitHub), but rendering an unchecked URL as a link would let a "javascript:" value run
 * code when clicked, so we never trust it blindly.
 */
export function safeGitHubUrl(url: string | null | undefined): string | undefined {
  if (!url) return undefined
  try {
    const parsed = new URL(url)
    return parsed.protocol === 'https:' && parsed.hostname === 'github.com' ? parsed.href : undefined
  } catch {
    return undefined
  }
}

/** "owner/name", the way GitHub writes a repository's full name. */
export function fullName(repo: Pick<Repository, 'owner' | 'name'>): string {
  return `${repo.owner}/${repo.name}`
}
