interface ErrorMessageProps {
  message: string
  backendUnreachable: boolean
  context?: string
}

/**
 * One consistent way to show a failed request. The "is the backend running?" hint appears only
 * when the backend really couldn't be reached. When the backend answered with an error (rate
 * limit, not found, ...), its own message is shown instead, since that's the actual reason.
 */
export function ErrorMessage({ message, backendUnreachable, context }: ErrorMessageProps) {
  const text = backendUnreachable
    ? "Couldn't reach the DevPulse backend. Is it running on port 8080?"
    : context
      ? `${context}: ${message}`
      : message
  return (
    <p role="alert" className="error">
      {text}
    </p>
  )
}
