import { expect, test } from '@playwright/test'
import { ALICE, BOB, MARIA, requestLeave, shot, signIn } from './helpers'

// Creates a request as an employee in a separate browser session; returns its note (unique).
async function createRequest(browser, email, note) {
  const context = await browser.newContext()
  const page = await context.newPage()
  await signIn(page, email)
  await requestLeave(page, { note, lengthDays: 2 })
  return { context, page }
}

test('manager approves a request and the employee sees the decision', async ({ browser, page }) => {
  const note = `Approve me ${Date.now()}`
  const alice = await createRequest(browser, ALICE, note)

  await signIn(page, MARIA)
  await expect(page.getByText('Maria Test (manager) · Manager')).toBeVisible()
  const row = page.getByRole('row').filter({ hasText: note })
  await expect(row).toBeVisible()
  await shot(page, '8-01-manager-queue')

  await row.getByRole('button', { name: /^Approve/ }).click()
  await page.getByRole('dialog').getByLabel('Comment (optional)').fill('Enjoy your break')
  await shot(page, '8-02-approve-dialog')
  await page.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(page.getByText('Request approved')).toBeVisible()
  await expect(row).toHaveCount(0) // gone from the queue

  await page.getByText('Approved', { exact: true }).click() // the filter
  await expect(page.getByRole('row').filter({ hasText: note }).getByText('Enjoy your break')).toBeVisible()
  await shot(page, '8-03-approved-list')

  await alice.page.reload()
  const aliceRow = alice.page.getByRole('row').filter({ hasText: note })
  await expect(aliceRow.getByText('Approved', { exact: true })).toBeVisible()
  await expect(aliceRow.getByText('“Enjoy your break”')).toBeVisible()
  await alice.context.close()
})

test('rejecting needs a reason, and the employee sees it', async ({ browser, page }) => {
  const note = `Reject me ${Date.now()}`
  const bob = await createRequest(browser, BOB, note)

  await signIn(page, MARIA)
  const row = page.getByRole('row').filter({ hasText: note })
  await row.getByRole('button', { name: /^Reject/ }).click()
  const dialog = page.getByRole('dialog')
  await dialog.getByRole('button', { name: 'Reject request' }).click()
  await expect(dialog.getByText('Please say why the request is rejected.')).toBeVisible()
  await shot(page, '8-04-reject-needs-reason')

  await dialog.getByLabel(/Reason/).fill('Release week, please pick other dates')
  await dialog.getByRole('button', { name: 'Reject request' }).click()
  await expect(page.getByText('Request rejected')).toBeVisible()

  await bob.page.reload()
  const bobRow = bob.page.getByRole('row').filter({ hasText: note })
  await expect(bobRow.getByText('Rejected', { exact: true })).toBeVisible()
  await expect(bobRow.getByText('“Release week, please pick other dates”')).toBeVisible()
  await shot(bob.page, '8-05-employee-sees-rejection')
  await bob.context.close()
})

test('if the employee cancels first, the manager gets a clear message', async ({ browser, page }) => {
  const note = `Cancel race ${Date.now()}`
  const alice = await createRequest(browser, ALICE, note)

  await signIn(page, MARIA)
  const row = page.getByRole('row').filter({ hasText: note })
  await expect(row).toBeVisible() // manager's list loaded while still pending

  const aliceRow = alice.page.getByRole('row').filter({ hasText: note })
  await aliceRow.getByRole('button', { name: /Cancel request for/ }).click()
  await alice.page.getByRole('dialog').getByRole('button', { name: 'Cancel request' }).click()
  await expect(aliceRow.getByText('Cancelled', { exact: true })).toBeVisible()

  await row.getByRole('button', { name: /^Approve/ }).click()
  await page.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(page.getByText('Already changed')).toBeVisible()
  await expect(page.getByText(/This request is already cancelled/)).toBeVisible()
  await shot(page, '8-06-already-changed')
  await expect(row).toHaveCount(0) // list refreshed
  await alice.context.close()
})

test('manager can review with the keyboard only', async ({ browser, page }) => {
  const note = `Keyboard ${Date.now()}`
  const alice = await createRequest(browser, ALICE, note)
  await signIn(page, MARIA)
  const approve = page.getByRole('row').filter({ hasText: note }).getByRole('button', { name: /^Approve/ })
  await approve.focus()
  await page.keyboard.press('Enter')
  await expect(page.getByRole('dialog').getByLabel('Comment (optional)')).toBeFocused()
  await page.keyboard.type('OK')
  await page.keyboard.press('Tab') // Back
  await page.keyboard.press('Tab') // Approve request
  await page.keyboard.press('Enter')
  await expect(page.getByText('Request approved')).toBeVisible()
  await alice.context.close()
})

test('when reviewing, the manager sees who else is off on the same dates (task #9)', async ({ browser, page }) => {
  const stamp = Date.now()
  const alice = await createRequest(browser, ALICE, `Overlap A ${stamp}`)
  // Bob asks for the same two days as Alice.
  const bob = await (await browser.newContext()).newPage()
  await signIn(bob, BOB)
  const aliceRow = alice.page.getByRole('row').filter({ hasText: `Overlap A ${stamp}` })
  const dates = await aliceRow.locator('p').first().innerText() // e.g. "Mon, 4 Nov 2030 – Tue, 5 Nov 2030"
  const [start, end] = dates.split(' – ').map((d) => new Date(`${d.replace(/^\w+, /, '')} UTC`).toISOString().slice(0, 10))
  await bob.getByLabel('First day').fill(start)
  await bob.getByLabel('Last day').fill(end)
  await bob.getByLabel('Note (optional)').fill(`Overlap B ${stamp}`)
  await bob.getByRole('button', { name: 'Send request' }).click()
  await expect(bob.getByText('Request sent')).toBeVisible()

  await signIn(page, MARIA)
  const row = page.getByRole('row').filter({ hasText: `Overlap A ${stamp}` })
  await expect(row.getByText(/Also off: Bob Test \(employee\), .* \(pending\)/)).toBeVisible()
  await shot(page, '9-01-who-else-is-off')
  await row.getByRole('button', { name: /^Approve/ }).click()
  await expect(page.getByRole('dialog').getByText(/Also off: Bob Test/)).toBeVisible()
  await shot(page, '9-02-who-else-is-off-dialog')
  await page.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(page.getByText('Request approved')).toBeVisible()

  // Bob's row now says Alice is off (approved).
  const bobRow = page.getByRole('row').filter({ hasText: `Overlap B ${stamp}` })
  await expect(bobRow.getByText(/Also off: Alice Test \(employee\), .* \(approved\)/)).toBeVisible()
  await alice.context.close()
})
