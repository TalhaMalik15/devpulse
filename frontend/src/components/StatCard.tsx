interface StatCardProps {
  label: string
  value: string
  hint?: string
}

/** One number on the dashboard, with a label and an optional explanation underneath. */
export function StatCard({ label, value, hint }: StatCardProps) {
  return (
    <div className="stat-card">
      <div className="stat-label">{label}</div>
      <div className="stat-value">{value}</div>
      {hint && <div className="stat-hint">{hint}</div>}
    </div>
  )
}
