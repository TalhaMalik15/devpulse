import { describe, expect, it } from 'vitest'
import { formatAxisTime, formatCount, formatDays, formatHours, parseRepoInput, safeGitHubUrl } from './format'

describe('parseRepoInput', () => {
  it.each([
    ['facebook/react', 'facebook', 'react'],
    ['  facebook/react  ', 'facebook', 'react'],
    ['https://github.com/facebook/react', 'facebook', 'react'],
    ['https://github.com/facebook/react/pulls?q=1', 'facebook', 'react'],
    ['https://github.com/socketio/socket.io.git', 'socketio', 'socket.io'],
  ])('accepts %s', (input, owner, name) => {
    expect(parseRepoInput(input)).toEqual({ ok: true, owner, name })
  })

  it.each([
    ['', 'Enter a repository'],
    ['react', 'Repository name'],
    ['-bad/react', 'Owner'],
    ['facebook/..', 'Repository name'],
    ['face book/react', 'Owner'],
    ['https://gitlab.com/a/b', 'Only github.com'],
    ['https://github.com.evil.example/a/b', 'Only github.com'],
  ])('rejects %j with a helpful message', (input, messageStart) => {
    const result = parseRepoInput(input)
    expect(result.ok).toBe(false)
    expect(result.ok ? '' : result.error).toContain(messageStart)
  })
})

describe('formatHours', () => {
  it.each([
    [null, '—'],
    [0.5, '30m'],
    [1, '1h'],
    [7.5, '7.5h'],
    [47.9, '47.9h'],
    [52, '2.2d'],
  ])('%s hours -> %s', (hours, expected) => {
    expect(formatHours(hours)).toBe(expected)
  })
})

describe('formatAxisTime', () => {
  it('shows the time for short spans and just the date for long ones', () => {
    const iso = '2026-11-04T18:00:00Z'
    expect(formatAxisTime(iso, 11 * 3600_000)).toMatch(/\d{1,2}:\d{2}\s?[AP]M$/)
    expect(formatAxisTime(iso, 10 * 24 * 3600_000)).not.toMatch(/[AP]M/)
  })
})

describe('formatCount and formatDays', () => {
  it('formats compactly', () => {
    expect(formatCount(235000)).toBe('235K')
    expect(formatCount(42)).toBe('42')
  })

  it('shows a dash for missing values', () => {
    expect(formatDays(null)).toBe('—')
    expect(formatDays(12)).toBe('12d')
  })
})

describe('safeGitHubUrl', () => {
  it('allows HTTPS GitHub links', () => {
    expect(safeGitHubUrl('https://github.com/facebook/react/pull/1')).toBe('https://github.com/facebook/react/pull/1')
  })

  it.each([
    'javascript:alert(1)',
    'http://github.com/facebook/react',
    'https://github.com.evil.example/x',
    'https://evil.example/github.com',
    'not a url',
    '',
    null,
  ])('rejects %s', (url) => {
    expect(safeGitHubUrl(url)).toBeUndefined()
  })
})
