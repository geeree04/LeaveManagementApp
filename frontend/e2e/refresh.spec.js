import { expect, test } from '@playwright/test'
import { ALICE, MARIA, requestLeave, signIn } from './helpers'

// Both people keep their page open. The Refresh button picks up the other person's
// change without reloading the tab: the manager sees a new request, the employee sees the decision.
test('Refresh shows the other person’s changes on both pages', async ({ browser }) => {
  const note = `Refresh check ${Date.now()}`

  const manager = await (await browser.newContext()).newPage()
  await signIn(manager, MARIA)
  await expect(manager.getByRole('heading', { name: 'Leave requests' })).toBeVisible()

  const employee = await (await browser.newContext()).newPage()
  await signIn(employee, ALICE)
  await requestLeave(employee, { note })

  // The manager's page was open before the request existed.
  const row = manager.getByRole('row').filter({ hasText: note })
  await expect(row).toHaveCount(0)
  await manager.getByRole('button', { name: 'Refresh requests' }).click()
  await expect(row).toBeVisible()

  await row.getByRole('button', { name: /^Approve/ }).click()
  await manager.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(manager.getByText('Request approved')).toBeVisible()

  // The employee still sees Pending until they refresh, using only the keyboard.
  const mine = employee.getByRole('row').filter({ hasText: note })
  await expect(mine.getByText('Pending', { exact: true })).toBeVisible()
  await employee.getByRole('button', { name: 'Refresh my requests' }).focus()
  await employee.keyboard.press('Enter')
  await expect(mine.getByText('Approved', { exact: true })).toBeVisible()
  await expect(employee.getByRole('button', { name: 'Refresh my requests' })).not.toHaveAttribute('data-loading')
})
