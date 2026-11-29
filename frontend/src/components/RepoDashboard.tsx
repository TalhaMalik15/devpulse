import { getHistory, getReviews, getSummary } from '../api'
import { formatDays, formatHours, safeGitHubUrl } from '../format'
import { useApi } from '../useApi'
import type { ReviewReport, RepositorySummary } from '../types'
import { ErrorMessage } from './ErrorMessage'
import { HistoryChart } from './HistoryChart'
import { StatCard } from './StatCard'
import { UntrackButton } from './UntrackButton'

interface RepoDashboardProps {
  owner: string
  name: string
  onUntracked: () => void
}

const WINDOW_DAYS = 30

/** Everything about one repository: open work, review turnaround, longest-waiting PRs, history. */
export function RepoDashboard({ owner, name, onUntracked }: RepoDashboardProps) {
  // Independent requests: if one fails, the other sections still show.
  const summary = useApi((signal) => getSummary(owner, name, signal), [owner, name])
  const reviews = useApi((signal) => getReviews(owner, name, WINDOW_DAYS, signal), [owner, name])
  const history = useApi((signal) => getHistory(owner, name, WINDOW_DAYS, signal), [owner, name])

  return (
    <div className="dashboard">
      <div className="dashboard-header">
        <h2>
          {owner}/{name}
        </h2>
        <UntrackButton owner={owner} name={name} onUntracked={onUntracked} />
      </div>

      <section aria-labelledby="open-work">
        <h3 id="open-work">Open work</h3>
        {summary.status === 'loading' && <p className="muted">Loading…</p>}
        {summary.status === 'error' && <ErrorMessage {...summary} />}
        {summary.status === 'success' && <SummaryCards summary={summary.data} />}
      </section>

      <section aria-labelledby="backlog-history">
        <h3 id="backlog-history">Backlog over time · last {WINDOW_DAYS} days</h3>
        {history.status === 'loading' && <p className="muted">Loading…</p>}
        {history.status === 'error' && <ErrorMessage {...history} />}
        {history.status === 'success' && <HistoryChart snapshots={history.data.snapshots} />}
      </section>

      <section aria-labelledby="review-turnaround">
        <h3 id="review-turnaround">Review turnaround · last {WINDOW_DAYS} days</h3>
        {reviews.status === 'loading' && <p className="muted">Loading…</p>}
        {reviews.status === 'error' && <ErrorMessage {...reviews} />}
        {reviews.status === 'success' && <ReviewSection report={reviews.data} />}
      </section>
    </div>
  )
}

function SummaryCards({ summary }: { summary: RepositorySummary }) {
  return (
    <>
      <div className="stat-grid">
        <StatCard
          label="Open PRs"
          value={String(summary.openPullRequests)}
          hint={`${summary.draftPullRequests} drafts`}
        />
        <StatCard
          label="Waiting for review"
          value={String(summary.pullRequestsWaitingForReview)}
          hint={`oldest ${formatDays(summary.oldestWaitingPullRequestAgeDays)}`}
        />
        <StatCard label="Median PR age" value={formatDays(summary.medianOpenPullRequestAgeDays)} hint="ready PRs" />
        <StatCard
          label="Stale issues"
          value={String(summary.staleIssues)}
          hint={`of ${summary.openIssues} open · ${summary.staleThresholdDays}+ days quiet`}
        />
      </div>
      {summary.truncated && (
        <p className="note">Large repository: counts include the oldest 300 items per list, so they're lower bounds.</p>
      )}
    </>
  )
}

function ReviewSection({ report }: { report: ReviewReport }) {
  return (
    <>
      <div className="stat-grid">
        <StatCard
          label="Median to first review"
          value={formatHours(report.medianHoursToFirstReview)}
          hint={`${report.pullRequestsReviewed} reviewed PR${report.pullRequestsReviewed === 1 ? '' : 's'}`}
        />
        <StatCard label="90% reviewed within" value={formatHours(report.p90HoursToFirstReview)} />
        <StatCard label="Awaiting first review" value={String(report.awaitingFirstReview)} />
        <StatCard label="Not yet checked" value={String(report.notYetChecked)} hint="looked up a few per hourly sync" />
      </div>

      {report.pullRequestsReviewed < 5 && (
        <p className="note">
          Only {report.pullRequestsReviewed} reviewed PR{report.pullRequestsReviewed === 1 ? '' : 's'} so far, so these
          numbers will settle as more data is collected.
        </p>
      )}

      <h4>Longest waiting for a first review</h4>
      {report.longestWaiting.length === 0 ? (
        <p className="muted">No checked PRs are waiting right now.</p>
      ) : (
        <div className="table-wrap">
          <table className="table">
            <thead>
              <tr>
                <th scope="col">PR</th>
                <th scope="col">Title</th>
                <th scope="col">Author</th>
                <th scope="col" className="num">
                  Waiting
                </th>
              </tr>
            </thead>
            <tbody>
              {report.longestWaiting.map((pr) => {
                const [owner, name] = report.repository.split('/').map(encodeURIComponent)
                const href = safeGitHubUrl(`https://github.com/${owner}/${name}/pull/${pr.number}`)
                return (
                  <tr key={pr.number}>
                    <td>
                      {href ? (
                        <a href={href} target="_blank" rel="noopener noreferrer">
                          #{pr.number}
                        </a>
                      ) : (
                        `#${pr.number}`
                      )}
                    </td>
                    <td>{pr.title ?? '(no title)'}</td>
                    <td>{pr.author ?? 'unknown'}</td>
                    <td className="num">{formatHours(pr.hoursWaiting)}</td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </>
  )
}
