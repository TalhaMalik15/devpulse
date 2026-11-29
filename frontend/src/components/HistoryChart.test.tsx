import { fireEvent, render, screen, within } from '@testing-library/react'
import { describe, expect, it } from 'vitest'
import type { Snapshot } from '../types'
import { niceCeiling } from '../chartScale'
import { HistoryChart } from './HistoryChart'

function snapshot(capturedAt: string, waiting: number, stale: number): Snapshot {
  return {
    capturedAt,
    stars: 1,
    openIssues: 0,
    staleIssues: 0,
    oldestOpenIssueAgeDays: null,
    openPullRequests: 0,
    draftPullRequests: 0,
    pullRequestsWaitingForReview: waiting,
    stalePullRequests: stale,
    oldestWaitingPullRequestAgeDays: null,
    medianOpenPullRequestAgeDays: null,
    truncated: false,
  }
}

const three = [
  snapshot('2026-11-04T18:00:00Z', 40, 130),
  snapshot('2026-11-04T19:00:00Z', 44, 135),
  snapshot('2026-11-04T20:00:00Z', 47, 140),
]

describe('niceCeiling', () => {
  it.each([
    [0, 1],
    [1, 1],
    [7, 10],
    [47, 50],
    [140, 200],
    [201, 250],
    [999, 1000],
  ])('%s -> %s', (value, expected) => {
    expect(niceCeiling(value)).toBe(expected)
  })
})

describe('HistoryChart', () => {
  it('explains when there is no history yet', () => {
    render(<HistoryChart snapshots={[]} />)

    expect(screen.getByText(/No history yet/)).toBeInTheDocument()
  })

  it('draws one line per series with direct labels and a legend', () => {
    const { container } = render(<HistoryChart snapshots={three} />)

    expect(container.querySelectorAll('polyline')).toHaveLength(2)
    expect(container.querySelectorAll('circle')).toHaveLength(6) // a marker per point per series
    const legend = screen.getByRole('list', { name: 'Legend' })
    expect(within(legend).getByText('Waiting for review')).toBeInTheDocument()
    expect(screen.getByText('Waiting for review 47')).toBeInTheDocument() // direct label: latest value
    expect(screen.getByText('Stale PRs 140')).toBeInTheDocument()
  })

  it('shows markers but no line for a single snapshot, with a note', () => {
    const { container } = render(<HistoryChart snapshots={[three[0]]} />)

    expect(container.querySelectorAll('polyline')).toHaveLength(0)
    expect(container.querySelectorAll('circle')).toHaveLength(2)
    expect(screen.getByText(/One snapshot so far/)).toBeInTheDocument()
  })

  it('reads values with the keyboard', () => {
    render(<HistoryChart snapshots={three} />)
    const chart = screen.getByRole('img')

    fireEvent.focus(chart) // focus starts at the latest point
    expect(screen.getByRole('status')).toHaveTextContent('Waiting for review: 47')
    fireEvent.keyDown(chart, { key: 'ArrowLeft' })
    fireEvent.keyDown(chart, { key: 'ArrowLeft' })
    expect(screen.getByRole('status')).toHaveTextContent('Waiting for review: 40')
    expect(screen.getByRole('status')).toHaveTextContent('Stale PRs: 130')
    fireEvent.keyDown(chart, { key: 'ArrowLeft' }) // can't go before the first point
    expect(screen.getByRole('status')).toHaveTextContent('Waiting for review: 40')
    fireEvent.keyDown(chart, { key: 'Escape' })
    expect(screen.queryByRole('status')).not.toBeInTheDocument()
  })

  it('offers every value in a data table', () => {
    render(<HistoryChart snapshots={three} />)

    const rows = screen.getAllByRole('row')
    expect(rows).toHaveLength(4) // header + 3 snapshots
    expect(within(rows[3]).getByText('47')).toBeInTheDocument()
    expect(within(rows[3]).getByText('140')).toBeInTheDocument()
  })

  it('keeps the y-axis at a round number above the largest value', () => {
    render(<HistoryChart snapshots={three} />)

    expect(screen.getByText('200')).toBeInTheDocument() // max 140 -> axis top 200
    expect(screen.getByText('100')).toBeInTheDocument()
  })
})
