import { expect, test } from '@playwright/test'
import { ALICE, iso, requestLeave, shot, signIn } from './helpers'

test('wrong password shows an error and stays on sign-in', async ({ page }) => {
  await signIn(page, ALICE, 'wrong-password')
  await expect(page.getByRole('alert')).toHaveText('Wrong email or password.')
  await expect(page.getByRole('button', { name: 'Sign in' })).not.toHaveAttribute('data-loading')
  await shot(page, '7-01-login-wrong-password')
})

test('employee requests leave, sees it pending, then cancels it', async ({ page }) => {
  await signIn(page, ALICE)
  await expect(page.getByText('Alice Test (employee) · Employee')).toBeVisible()
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  await shot(page, '7-02-employee-page')

  // The working-days hint, before sending (Mon to Sun counts 5).
  await page.getByLabel('First day').fill('2040-01-02')
  await page.getByLabel('Last day').fill('2040-01-08')
  await expect(page.getByText('5 working days (Monday to Friday)')).toBeVisible()

  // Sent on a free random week; the helper tries another week if an earlier run used it (D15).
  const note = `E2E trip ${Date.now()}` // unique, so earlier runs' rows don't match
  const monday = await requestLeave(page, { note, lengthDays: 7 })
  const row = page.getByRole('row').filter({ hasText: note })
  await expect(row.getByText('Pending', { exact: true })).toBeVisible()
  await expect(row.getByText('Waiting for a decision')).toBeVisible()
  await shot(page, '7-03-request-sent')

  // The same dates again overlap the pending request: the server's message is shown.
  await page.getByLabel('First day').fill(iso(monday, 1))
  await page.getByLabel('Last day').fill(iso(monday, 2))
  await page.getByRole('button', { name: 'Send request' }).click()
  await expect(page.getByText('These dates overlap one of your pending or approved requests.')).toBeVisible()
  await shot(page, '7-04-overlap-refused')

  await row.getByRole('button', { name: /Cancel request for/ }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Cancel request' }).click()
  await expect(row.getByText('Cancelled', { exact: true })).toBeVisible()
  await expect(row.getByRole('button', { name: /Cancel request for/ })).toHaveCount(0)
})

test('past dates for annual leave are refused by the server with a field message', async ({ page }) => {
  await signIn(page, ALICE)
  // Bypass the date picker's minimum to prove the server enforces the rule too.
  await page.getByLabel('First day').evaluate((el) => el.removeAttribute('min'))
  await page.getByLabel('First day').fill('2020-01-06')
  await page.getByLabel('Last day').evaluate((el) => el.removeAttribute('min'))
  await page.getByLabel('Last day').fill('2020-01-07')
  await page.getByRole('button', { name: 'Send request' }).click()
  await expect(page.getByText("Start date can't be in the past")).toBeVisible()
  await shot(page, '7-05-past-date-refused')
})

test('the whole flow works with the keyboard only', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByLabel('Email')).toBeFocused()
  await page.keyboard.type(ALICE) // email field has focus on load
  await page.keyboard.press('Tab')
  await page.keyboard.type('Password123!')
  await page.keyboard.press('Enter')
  await expect(page.getByRole('heading', { name: 'Request time off' })).toBeVisible()
  // Tab reaches Sign out, the form fields and the submit button.
  const reached = new Set()
  for (let i = 0; i < 12; i++) {
    await page.keyboard.press('Tab')
    reached.add(await page.evaluate(() => document.activeElement?.getAttribute('aria-label')
      || document.activeElement?.textContent?.trim() || document.activeElement?.id))
  }
  expect([...reached].join('|')).toContain('Sign out')
  expect([...reached].join('|')).toContain('Send request')
})

test('signing out returns to sign-in, and the API refuses the old session', async ({ page }) => {
  await signIn(page, ALICE)
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page.getByText('You have signed out.')).toBeVisible()
  const status = await page.evaluate(async () => (await fetch('/api/leave-requests/mine')).status)
  expect(status).toBe(401)
  await shot(page, '7-06-signed-out')
})

test('an expired session returns to sign-in with one clear message (D12)', async ({ page, context }) => {
  await signIn(page, ALICE)
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  await context.clearCookies({ name: 'JSESSIONID' }) // what the 30-minute timeout looks like to the browser
  await page.getByRole('button', { name: /Cancel request for/ }).first().click()
  await page.getByRole('dialog').getByRole('button', { name: 'Cancel request' }).click()
  await expect(page.getByText('Your session has expired. Please sign in again.')).toBeVisible()
  await expect(page.getByText("Couldn't cancel")).toHaveCount(0)
})

test('sick leave booked ahead asks for a note, such as the medical certificate', async ({ page }) => {
  await signIn(page, ALICE)
  const note = page.getByRole('textbox', { name: /^Note/ })
  await expect(page.getByText('Note (optional)')).toBeVisible()

  await page.getByRole('combobox', { name: 'Type' }).click()
  await page.getByRole('option', { name: 'Sick leave' }).click()
  await page.getByLabel('First day').fill('2041-03-04')
  await page.getByLabel('Last day').fill('2041-03-05')
  await expect(note).toHaveAttribute('required', '')
  await expect(page.getByText(/Required for sick leave booked ahead/)).toBeVisible()

  await note.fill('   ') // spaces only don't count
  await page.getByRole('button', { name: 'Send request' }).click()
  await expect(page.getByText("Sick leave booked ahead needs a note, for example the medical certificate or doctor's note.")).toBeVisible()
  await shot(page, 'sick-note-required')

  // Back to annual leave: the note is optional again.
  await page.getByRole('combobox', { name: 'Type' }).click()
  await page.getByRole('option', { name: 'Annual leave' }).click()
  await expect(page.getByText('Note (optional)')).toBeVisible()
})

test('a "Past leave" heading separates past leave from leave still to come', async ({ page }) => {
  await signIn(page, ALICE)
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  // The seed data always has past leave for Alice (two weeks before the database was made), so the heading shows.
  const divider = page.getByRole('columnheader', { name: 'Past leave' })
  await expect(divider).toBeVisible()

  // It sits right after the requests that haven't ended yet (today in Mauritius time).
  const mine = await page.evaluate(() => fetch('/api/leave-requests/mine').then((r) => r.json()))
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Indian/Mauritius' }).format(new Date())
  const notEnded = mine.filter((r) => r.endDate >= today).length
  const rows = page.locator('tbody tr')
  await expect(rows.nth(notEnded)).toHaveText('Past leave')
  await expect(page.getByRole('columnheader', { name: 'Past leave' })).toHaveCount(1)
  await shot(page, 'past-leave-heading')
})
