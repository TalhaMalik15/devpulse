// Fails if package-lock.json contains a package version published less than 7 days ago.
//
// Why: most malicious npm releases are discovered and removed within days, so DevPulse only
// adopts versions that have been public for at least a week. npm has no reliable built-in setting
// for this, so CI enforces it. When a check fails, install as of a week ago instead:
//   npm install --before="$(date -u -d '7 days ago' +%Y-%m-%dT%H:%M:%SZ)"     (Linux/macOS)
//
// Usage: node scripts/check-dependency-age.mjs [baseline-lockfile]
// With a baseline (e.g. main's lockfile), only packages added or changed since then are checked,
// which keeps the check fast. Without one, every package is checked.
// Uses only Node's standard library.
import { readFileSync } from 'node:fs'

const MIN_AGE_DAYS = 7
const CONCURRENCY = 16
const registry = 'https://registry.npmjs.org'

function packagesIn(lockfilePath) {
    const lock = JSON.parse(readFileSync(lockfilePath, 'utf8'))
    const found = new Map()
    for (const [path, entry] of Object.entries(lock.packages ?? {})) {
        if (!path || entry.link || !entry.version || !entry.resolved?.startsWith(`${registry}/`)) continue
        const name = path.slice(path.lastIndexOf('node_modules/') + 'node_modules/'.length)
        found.set(`${name}@${entry.version}`, { name, version: entry.version })
    }
    return found
}

const current = packagesIn('package-lock.json')
const baselinePath = process.argv[2]
const baseline = baselinePath ? packagesIn(baselinePath) : new Map()
const toCheck = [...current.entries()].filter(([key]) => !baseline.has(key)).map(([, pkg]) => pkg)

const cutoff = Date.now() - MIN_AGE_DAYS * 24 * 3600 * 1000
const tooNew = []
const failed = []

async function check({ name, version }) {
    const response = await fetch(`${registry}/${encodeURIComponent(name)}`, {
        headers: { accept: 'application/json' },
    })
    if (!response.ok) {
        failed.push(`${name}@${version} (registry answered ${response.status})`)
        return
    }
    const published = (await response.json()).time?.[version]
    if (!published) failed.push(`${name}@${version} (no publish date)`)
    else if (Date.parse(published) > cutoff) tooNew.push(`${name}@${version} published ${published}`)
}

const queue = [...toCheck]
await Promise.all(
    Array.from({ length: CONCURRENCY }, async () => {
        while (queue.length > 0) await check(queue.pop())
    }),
)

console.log(`Checked ${toCheck.length} of ${current.size} locked packages (minimum age ${MIN_AGE_DAYS} days).`)
for (const line of failed) console.error(`Could not check: ${line}`)
for (const line of tooNew) console.error(`Too new: ${line}`)
if (tooNew.length > 0 || failed.length > 0) process.exit(1)
