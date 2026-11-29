import { expect, test, type Page } from '@playwright/test'

/** The value shown on the dashboard card with this label. */
function statValue(page: Page, label: string) {
  return page.locator('.stat-card').filter({ hasText: label }).locator('.stat-value')
}

// One journey through DevPulse, as a user would take it, step by step (the checklist's
// end-to-end scenario). The steps depend on each other, so they live in one test; each step is
// named so a failure report says exactly where the journey broke.
test('track a repository, inspect its review health, sync, and remove it', async ({ page, request }) => {
  const trackInput = page.getByLabel('Track a repository')
  const trackButton = page.getByRole('button', { name: 'Track', exact: true })
  const repoList = page.getByRole('navigation', { name: 'Tracked repositories' })

  await test.step('open DevPulse', async () => {
    await page.goto('/')
    await expect(page.getByRole('heading', { name: 'DevPulse', level: 1 })).toBeVisible()
    await expect(repoList).toBeVisible()
  })

  await test.step('reject an invalid name before any request is sent', async () => {
    await trackInput.fill('not a repository!')
    await trackButton.click()
    await expect(page.getByRole('alert')).toBeVisible()
  })

  await test.step('reject a repository that does not exist on GitHub', async () => {
    await trackInput.fill('ghost/missing')
    await trackButton.click()
    await expect(page.getByRole('alert')).toContainText(/not found/i)
  })

  await test.step('add react/react', async () => {
    await trackInput.fill('react/react')
    await trackButton.click()
    await expect(repoList.getByRole('button', { name: /react\/react/ })).toBeVisible()
    await expect(page.getByRole('heading', { name: 'react/react', level: 2 })).toBeVisible()
  })

  await test.step('load the dashboard with live open-work numbers', async () => {
    await expect(statValue(page, 'Open PRs')).toHaveText('4')
    // Only #101 has a reviewer requested.
    await expect(statValue(page, 'Waiting for review')).toHaveText('1')
  })

  await test.step('trigger a synchronization', async () => {
    const response = await request.post('/api/sync')
    expect(response.ok()).toBeTruthy()
    await page.reload()
    await repoList.getByRole('button', { name: /react\/react/ }).click()
  })

  await test.step('inspect review statistics', async () => {
    // Reviewed PRs: #102 after 5 hours, #90 after 2 hours. #103's only review came from a bot,
    // so it doesn't count. Median of 2h and 5h is 3.5h; P90 interpolates to 4.7h.
    await expect(statValue(page, 'Median to first review')).toHaveText('3.5h')
    await expect(statValue(page, '90% reviewed within')).toHaveText('4.7h')
    await expect(statValue(page, 'Awaiting first review')).toHaveText('2')
  })

  await test.step('open a pending PR on GitHub', async () => {
    const link = page.getByRole('link', { name: '#101' })
    await expect(link).toHaveAttribute('href', 'https://github.com/react/react/pull/101')
    await expect(link).toHaveAttribute('target', '_blank')
    await expect(link).toHaveAttribute('rel', /noopener/)
    // The bot-only review doesn't count, so #103 is still waiting too.
    await expect(page.getByRole('link', { name: '#103' })).toBeVisible()
  })

  await test.step('view historical trends', async () => {
    const history = page.getByRole('region', { name: /Backlog over time/ })
    await expect(history.getByText('One snapshot so far', { exact: false })).toBeVisible()
  })

  await test.step('remove the repository after confirming', async () => {
    await page.getByRole('button', { name: 'Untrack' }).click()
    await page.getByRole('button', { name: 'Yes, untrack' }).click()
    await expect(repoList.getByRole('button', { name: /react\/react/ })).toHaveCount(0)
  })

  await test.step('verify its stored history was deleted', async () => {
    const response = await request.get('/api/repositories/react/react/history?days=30')
    expect(response.status()).toBe(404)
  })
})
