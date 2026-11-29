// Pure helpers for chart axes, kept out of component files so they're easy to test and reuse.

/** A round number at or above `value`, so the y-axis tops out at 10, 20, 50, 100... not 47. */
export function niceCeiling(value: number): number {
  if (value <= 1) return 1
  const magnitude = 10 ** Math.floor(Math.log10(value))
  for (const step of [1, 2, 2.5, 5, 10]) {
    if (step * magnitude >= value) return step * magnitude
  }
  return 10 * magnitude
}
