import { expect, test } from '@playwright/test'
import { ALICE, MARIA, requestLeave, signIn } from './helpers'

// Script text typed into a note or comment must show as plain text and never run.
test('script text in a note and a comment is shown as text and never runs', async ({ browser, page }) => {
  const dialogs = []
  const cspErrors = []
  page.on('dialog', (d) => { dialogs.push(d.message()); d.dismiss() })
  page.on('console', (m) => { if (/Content.Security.Policy/i.test(m.text())) cspErrors.push(m.text()) })

  const payload = `<img src=x onerror=alert(1)><script>alert(2)</script> ${Date.now()}`
  await signIn(page, ALICE)
  await requestLeave(page, { note: payload })
  await expect(page.getByText(payload)).toBeVisible() // the raw text is on screen

  const manager = await browser.newPage()
  manager.on('dialog', (d) => { dialogs.push(d.message()); d.dismiss() })
  await signIn(manager, MARIA)
  const row = manager.getByRole('row').filter({ hasText: payload })
  await row.getByRole('button', { name: /^Reject/ }).click()
  await manager.getByRole('dialog').getByLabel(/Reason/).fill(payload)
  await manager.getByRole('dialog').getByRole('button', { name: 'Reject request' }).click()
  await expect(manager.getByText('Request rejected')).toBeVisible()

  await page.reload()
  await expect(page.getByText(`“${payload}”`)).toBeVisible()
  expect(dialogs).toEqual([])
  expect(await page.locator('main img[src="x"]').count()).toBe(0)
  expect(cspErrors).toEqual([]) // the app itself works within its Content-Security-Policy
  await manager.close()
})

test('the app sends its security headers', async ({ page }) => {
  const response = await page.goto('/')
  const h = response.headers()
  expect(h['content-security-policy']).toContain("script-src 'self'")
  expect(h['x-frame-options']).toBe('DENY')
  expect(h['x-content-type-options']).toBe('nosniff')
})
