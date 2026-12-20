import { expect, test } from '@playwright/test'
import { ALICE, BOB, MARIA, requestLeave, signIn } from './helpers'

// Screenshots of every screen and state from README 1.5b, for the QA table.
// Not part of the normal test run:   SCREENS_DIR=../docs/evidence/screens npx playwright test e2e/screens.spec.js
// Run on a freshly reset database (docker compose down -v; docker compose up -d --wait) so the data is clean.
// States that are hard to reach on purpose (empty lists, server down, slow save) use a stubbed API reply;
// those files end in "-stubbed" and say so in the QA table.
const DIR = process.env.SCREENS_DIR
test.skip(!DIR, 'set SCREENS_DIR to take the screenshots')
test.describe.configure({ mode: 'serial' })

async function snap(page, name) {
  await page.waitForTimeout(700) // let dialogs and toasts finish animating
  await page.screenshot({ path: `${DIR}/${name}.png`, fullPage: true })
}

test('sign-in states', async ({ page }) => {
  await page.goto('/')
  await expect(page.getByLabel('Email')).toBeFocused()
  await snap(page, '01-sign-in')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await snap(page, '02-sign-in-empty-fields')
  await signIn(page, ALICE, 'wrong-password')
  await expect(page.getByText('Wrong email or password.')).toBeVisible()
  await snap(page, '03-sign-in-wrong-password')
  await page.route('**/api/auth/login', (route) => route.abort())
  await signIn(page, ALICE)
  await expect(page.getByRole('alert')).toBeVisible()
  await snap(page, '04-sign-in-server-unreachable-stubbed')
})

test('session expired returns to sign-in with a message', async ({ page, context }) => {
  await signIn(page, ALICE)
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  await context.clearCookies({ name: 'JSESSIONID' }) // same as the 30-minute timeout from the browser's view
  await page.getByRole('button', { name: /Cancel request for/ }).first().click()
  await page.getByRole('dialog').getByRole('button', { name: 'Cancel request' }).click()
  await expect(page.getByText('Your session has expired. Please sign in again.')).toBeVisible()
  await snap(page, '05-session-expired')
})

test('employee page states', async ({ page }) => {
  await signIn(page, ALICE)
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  await snap(page, '10-employee-page')
  await page.getByRole('button', { name: 'Send request' }).click()
  await snap(page, '11-employee-form-empty-fields')
  await page.getByRole('combobox', { name: 'Type' }).click()
  await page.getByRole('option', { name: 'Sick leave' }).click()
  await snap(page, '12-employee-sick-leave-hint')
  await page.getByRole('combobox', { name: 'Type' }).click()
  await page.getByRole('option', { name: 'Annual leave' }).click()

  await page.route('**/api/leave-requests', async (route) => {
    if (route.request().method() === 'POST') await new Promise((r) => setTimeout(r, 3000))
    await route.continue()
  })
  const monday = new Date(Date.UTC(2031, 2, 3)) // a fixed Monday far ahead
  await page.getByLabel('First day').fill(monday.toISOString().slice(0, 10))
  await page.getByLabel('Last day').fill(new Date(Date.UTC(2031, 2, 7)).toISOString().slice(0, 10))
  await page.getByLabel('Note (optional)').fill('Holiday with family')
  await page.getByRole('button', { name: 'Send request' }).click()
  await page.waitForTimeout(300)
  await page.screenshot({ path: `${DIR}/13-employee-saving-slowed.png`, fullPage: true })
  await expect(page.getByText('Request sent')).toBeVisible()
  await snap(page, '14-employee-request-sent')
  await page.unroute('**/api/leave-requests')

  await page.getByLabel('First day').fill('2031-03-05')
  await page.getByLabel('Last day').fill('2031-03-05')
  await page.getByRole('button', { name: 'Send request' }).click()
  await expect(page.getByText(/overlap/)).toBeVisible()
  await snap(page, '15-employee-overlap-refused')

  await page.getByRole('row').filter({ hasText: 'Holiday with family' }).getByRole('button', { name: /Cancel request for/ }).click()
  await snap(page, '16-employee-cancel-dialog')
  await page.keyboard.press('Escape')
  await page.keyboard.press('Tab')
  await snap(page, '17-employee-keyboard-focus')
})

test('employee empty list', async ({ page }) => {
  await page.route('**/api/leave-requests/mine', (route) => route.fulfill({ json: [] }))
  await signIn(page, BOB)
  await expect(page.getByText(/haven't requested any time off yet/)).toBeVisible()
  await snap(page, '18-employee-empty-list-stubbed')
})

test('employee page on a phone', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 })
  await signIn(page, ALICE)
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  await snap(page, '19-employee-phone')
})

test('manager page states', async ({ page, browser }) => {
  // Bob asks for the same days as Alice's request from the employee test, so "Also off" shows.
  const bob = await (await browser.newContext()).newPage()
  await signIn(bob, BOB)
  await bob.getByLabel('First day').fill('2031-03-04')
  await bob.getByLabel('Last day').fill('2031-03-04')
  await bob.getByLabel('Note (optional)').fill('Dentist')
  await bob.getByRole('button', { name: 'Send request' }).click()
  await expect(bob.getByText('Request sent')).toBeVisible()

  await signIn(page, MARIA)
  await expect(page.getByRole('heading', { name: 'Leave requests' })).toBeVisible()
  await snap(page, '20-manager-queue')
  const dentist = page.getByRole('row').filter({ hasText: 'Dentist' })
  await dentist.getByRole('button', { name: /^Approve/ }).click()
  await page.getByRole('dialog').getByLabel('Comment (optional)').fill('Fine, get well')
  await snap(page, '21-manager-approve-dialog')
  await page.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(page.getByText('Request approved')).toBeVisible()
  await snap(page, '22-manager-approved-toast')

  const holiday = page.getByRole('row').filter({ hasText: 'Holiday with family' })
  await holiday.getByRole('button', { name: /^Reject/ }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Reject request' }).click()
  await snap(page, '23-manager-reject-needs-reason')
  await page.getByRole('dialog').getByLabel(/Reason/).fill('Bob is already off that week; could you move it by one week?')
  await page.getByRole('dialog').getByRole('button', { name: 'Reject request' }).click()
  await expect(page.getByText('Request rejected')).toBeVisible()

  for (const [filter, n] of [['Approved', 24], ['Rejected', 25], ['All', 26]]) {
    await page.getByText(filter, { exact: true }).click()
    await snap(page, `${n}-manager-filter-${filter.toLowerCase()}`)
  }

  // 409: Alice cancels while the manager still has the queue open.
  await page.getByText('To review', { exact: true }).click()
  const alice = await (await browser.newContext()).newPage()
  await signIn(alice, ALICE)
  const note = `Conflict ${Date.now()}`
  await requestLeave(alice, { note })
  await page.reload()
  const row = page.getByRole('row').filter({ hasText: note })
  await expect(row).toBeVisible()
  await alice.getByRole('row').filter({ hasText: note }).getByRole('button', { name: /Cancel request for/ }).click()
  await alice.getByRole('dialog').getByRole('button', { name: 'Cancel request' }).click()
  await expect(alice.getByRole('row').filter({ hasText: note }).getByText('Cancelled', { exact: true })).toBeVisible()
  await row.getByRole('button', { name: /^Reject/ }).click()
  await page.getByRole('dialog').getByLabel(/Reason/).fill('Too late')
  await page.getByRole('dialog').getByRole('button', { name: 'Reject request' }).click()
  await expect(page.getByText('Already changed')).toBeVisible()
  await snap(page, '27-manager-already-changed-409')

  await alice.reload()
  await snap(alice, '28-employee-sees-decisions')
})

test('manager empty queue and phone view', async ({ page }) => {
  await signIn(page, MARIA)
  await page.setViewportSize({ width: 390, height: 844 })
  await expect(page.getByRole('heading', { name: 'Leave requests' })).toBeVisible()
  await snap(page, '29-manager-phone')
  await page.setViewportSize({ width: 1280, height: 800 })
  await page.route('**/api/leave-requests?status=PENDING', (route) => route.fulfill({ json: [] }))
  await page.reload()
  await expect(page.getByText('Nothing to review')).toBeVisible()
  await snap(page, '30-manager-empty-queue-stubbed')
})
