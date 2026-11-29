// TypeScript shapes of the JSON the Spring backend returns.
// Each one mirrors a Java record; if a backend record changes, change it here too.

/** GitRepository.java */
export interface Repository {
  owner: string
  name: string
  url: string
  stars: number
  openIssuesCount: number
  lastUpdatedAt: string | null
}

/** RepositorySummary.java */
export interface RepositorySummary {
  repository: string
  generatedAt: string
  openIssues: number
  staleIssues: number
  oldestOpenIssueAgeDays: number | null
  openPullRequests: number
  draftPullRequests: number
  pullRequestsWaitingForReview: number
  stalePullRequests: number
  oldestWaitingPullRequestAgeDays: number | null
  medianOpenPullRequestAgeDays: number | null
  staleThresholdDays: number
  truncated: boolean
}

/** PullRequestStore.ReviewerCount */
export interface ReviewerCount {
  reviewer: string
  firstReviews: number
}

/** ReviewReport.WaitingPullRequestView */
export interface WaitingPullRequest {
  number: number
  title: string | null
  author: string | null
  createdAt: string
  hoursWaiting: number
}

/** ReviewReport.java */
export interface ReviewReport {
  repository: string
  days: number
  since: string
  trackedSince: string
  pullRequestsOpened: number
  pullRequestsReviewed: number
  pullRequestsMerged: number
  awaitingFirstReview: number
  notYetChecked: number
  averageHoursToFirstReview: number | null
  medianHoursToFirstReview: number | null
  p90HoursToFirstReview: number | null
  topFirstReviewers: ReviewerCount[]
  longestWaiting: WaitingPullRequest[]
}

/** RepositorySnapshot.java: one point in a repository's history. */
export interface Snapshot {
  capturedAt: string
  stars: number
  openIssues: number
  staleIssues: number
  oldestOpenIssueAgeDays: number | null
  openPullRequests: number
  draftPullRequests: number
  pullRequestsWaitingForReview: number
  stalePullRequests: number
  oldestWaitingPullRequestAgeDays: number | null
  medianOpenPullRequestAgeDays: number | null
  truncated: boolean
}

/** HistoryResponse.java */
export interface HistoryResponse {
  repository: string
  days: number
  count: number
  snapshots: Snapshot[]
}

/** Spring's Problem Details error body (RFC 9457). */
export interface ProblemDetail {
  title?: string
  status?: number
  detail?: string
}
