import { useState, type KeyboardEvent, type PointerEvent } from 'react'
import { formatAxisTime, formatDateTime } from '../format'
import type { Snapshot } from '../types'

/**
 * Line chart of a repository's backlog over time, drawn as plain SVG.
 *
 * Hand-written rather than a charting library: two lines don't justify dozens of extra
 * packages (each one a supply-chain risk), and every part of this is ours to test.
 *
 * Design rules followed (see the dataviz guidance):
 *  - both series share one unit (number of PRs), so one y-axis; never a dual axis
 *  - identity never by color alone: a legend plus direct labels at the line ends
 *  - text in text colors; series colors only on the marks
 *  - hover crosshair snaps to the nearest snapshot; keyboard arrows do the same
 *  - a data table for screen readers and exact values
 */

const SERIES = [
  { key: 'pullRequestsWaitingForReview', label: 'Waiting for review', className: 'series-1' },
  { key: 'stalePullRequests', label: 'Stale PRs', className: 'series-2' },
] as const

type SeriesKey = (typeof SERIES)[number]['key']

const WIDTH = 640
const HEIGHT = 240
const MARGIN = { top: 16, right: 150, bottom: 28, left: 44 }
const PLOT_W = WIDTH - MARGIN.left - MARGIN.right
const PLOT_H = HEIGHT - MARGIN.top - MARGIN.bottom
const MIN_LABEL_GAP = 14

/** A round number at or above `value`, so the y-axis tops out at 10, 20, 50, 100... not 47. */
export function niceCeiling(value: number): number {
  if (value <= 1) return 1
  const magnitude = 10 ** Math.floor(Math.log10(value))
  for (const step of [1, 2, 2.5, 5, 10]) {
    if (step * magnitude >= value) return step * magnitude
  }
  return 10 * magnitude
}

interface HistoryChartProps {
  snapshots: Snapshot[]
}

export function HistoryChart({ snapshots }: HistoryChartProps) {
  const [active, setActive] = useState<number | null>(null)

  if (snapshots.length === 0) {
    return <p className="muted">No history yet. The sync saves a snapshot every hour, so the first point appears soon.</p>
  }

  const times = snapshots.map((s) => new Date(s.capturedAt).getTime())
  const t0 = times[0]
  const t1 = times[times.length - 1]
  const yMax = niceCeiling(Math.max(...snapshots.flatMap((s) => SERIES.map((series) => s[series.key]))))

  const x = (i: number) => MARGIN.left + (t1 === t0 ? PLOT_W / 2 : ((times[i] - t0) / (t1 - t0)) * PLOT_W)
  const y = (value: number) => MARGIN.top + PLOT_H - (value / yMax) * PLOT_H
  const value = (i: number, key: SeriesKey) => snapshots[i][key]
  const last = snapshots.length - 1

  // Direct labels at the right end of each line, nudged apart if they'd overlap.
  const labelY = SERIES.map((series) => y(value(last, series.key)))
  if (Math.abs(labelY[0] - labelY[1]) < MIN_LABEL_GAP) {
    const mid = (labelY[0] + labelY[1]) / 2
    const upper = labelY[0] <= labelY[1] ? 0 : 1
    labelY[upper] = mid - MIN_LABEL_GAP / 2
    labelY[1 - upper] = mid + MIN_LABEL_GAP / 2
  }

  function nearestIndex(event: PointerEvent<SVGSVGElement>): number {
    const rect = event.currentTarget.getBoundingClientRect()
    if (rect.width === 0) return last
    const px = ((event.clientX - rect.left) / rect.width) * WIDTH
    let best = 0
    for (let i = 1; i < snapshots.length; i++) {
      if (Math.abs(x(i) - px) < Math.abs(x(best) - px)) best = i
    }
    return best
  }

  function handleKey(event: KeyboardEvent<SVGSVGElement>) {
    if (event.key === 'ArrowLeft') setActive((i) => Math.max(0, (i ?? last) - 1))
    else if (event.key === 'ArrowRight') setActive((i) => Math.min(last, (i ?? last) + 1))
    else if (event.key === 'Escape') setActive(null)
    else return
    event.preventDefault()
  }

  return (
    <div className="chart">
      <ul className="legend" aria-label="Legend">
        {SERIES.map((series) => (
          <li key={series.key}>
            <span className={`swatch ${series.className}`} aria-hidden="true" />
            {series.label}
          </li>
        ))}
      </ul>

      <div className="chart-frame">
        <div className="chart-inner">
        <svg
          viewBox={`0 0 ${WIDTH} ${HEIGHT}`}
          role="img"
          aria-label={`Pull request backlog over ${snapshots.length} snapshot${snapshots.length === 1 ? '' : 's'}. Use the arrow keys to read values, or open the data table below.`}
          tabIndex={0}
          onPointerMove={(e) => setActive(nearestIndex(e))}
          onPointerLeave={() => setActive(null)}
          onFocus={() => setActive(last)}
          onBlur={() => setActive(null)}
          onKeyDown={handleKey}
        >
          {/* Recessive grid and y-axis labels: 0, half, max. */}
          {[0, yMax / 2, yMax].map((tick) => (
            <g key={tick}>
              <line className="grid" x1={MARGIN.left} x2={MARGIN.left + PLOT_W} y1={y(tick)} y2={y(tick)} />
              <text className="axis-label" x={MARGIN.left - 8} y={y(tick)} dy="0.32em" textAnchor="end">
                {Number.isInteger(tick) ? tick : tick.toFixed(1)}
              </text>
            </g>
          ))}

          {/* X-axis: first and last date. */}
          <text className="axis-label" x={x(0)} y={HEIGHT - 6} textAnchor={snapshots.length === 1 ? 'middle' : 'start'}>
            {formatAxisTime(snapshots[0].capturedAt, t1 - t0)}
          </text>
          {snapshots.length > 1 && (
            <text className="axis-label" x={x(last)} y={HEIGHT - 6} textAnchor="end">
              {formatAxisTime(snapshots[last].capturedAt, t1 - t0)}
            </text>
          )}

          {active !== null && (
            <line className="crosshair" x1={x(active)} x2={x(active)} y1={MARGIN.top} y2={MARGIN.top + PLOT_H} />
          )}

          {SERIES.map((series, s) => (
            <g key={series.key} className={series.className}>
              {snapshots.length > 1 && (
                <polyline
                  className="line"
                  points={snapshots.map((_, i) => `${x(i)},${y(value(i, series.key))}`).join(' ')}
                />
              )}
              {/* Markers only while there are few points; on a long series they'd be clutter. */}
              {(snapshots.length <= 48 ? snapshots.map((_, i) => i) : active !== null ? [active] : []).map((i) => (
                <circle key={i} className="marker" cx={x(i)} cy={y(value(i, series.key))} r={4} />
              ))}
              <text className="direct-label" x={x(last) + 10} y={labelY[s]} dy="0.32em">
                {series.label} {value(last, series.key)}
              </text>
            </g>
          ))}
        </svg>

        {active !== null && (
          <div
            className="tooltip"
            style={{ left: `${(x(active) / WIDTH) * 100}%` }}
            role="status"
            aria-live="polite"
          >
            <div className="tooltip-title">{formatDateTime(snapshots[active].capturedAt)}</div>
            {SERIES.map((series) => (
              <div key={series.key} className="tooltip-row">
                <span className={`swatch ${series.className}`} aria-hidden="true" />
                {series.label}: <strong>{value(active, series.key)}</strong>
              </div>
            ))}
          </div>
        )}
        </div>
      </div>

      {snapshots.length === 1 && (
        <p className="note">One snapshot so far. Lines appear after the next hourly sync.</p>
      )}

      <details className="data-table">
        <summary>Show data table</summary>
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">Captured</th>
                {SERIES.map((series) => (
                  <th key={series.key} scope="col" className="num">
                    {series.label}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {snapshots.map((snapshot, i) => (
                <tr key={snapshot.capturedAt + i}>
                  <td>{formatDateTime(snapshot.capturedAt)}</td>
                  {SERIES.map((series) => (
                    <td key={series.key} className="num">
                      {snapshot[series.key]}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </details>
    </div>
  )
}
