import { expect, test } from '@playwright/test'
import { ALICE, MARIA, requestLeave, shot, signIn } from './helpers'

// The whole journey from the brief, in one test with two people in two browsers:
// the employee sends two requests; the manager rejects one with a reason and approves the other;
// the employee sees both outcomes, and nothing is left in the manager's queue.
test('full journey: request, reject with a reason, approve, employee sees both', async ({ browser }) => {
  const stamp = Date.now()
  const tripNote = `Journey trip ${stamp}`
  const courseNote = `Journey course ${stamp}`

  const employee = await (await browser.newContext()).newPage()
  await signIn(employee, ALICE)
  await requestLeave(employee, { note: tripNote, lengthDays: 5 })
  await requestLeave(employee, { note: courseNote, lengthDays: 1 })
  for (const note of [tripNote, courseNote]) {
    await expect(employee.getByRole('row').filter({ hasText: note }).getByText('Pending', { exact: true })).toBeVisible()
  }

  const manager = await (await browser.newContext()).newPage()
  await signIn(manager, MARIA)
  const tripRow = manager.getByRole('row').filter({ hasText: tripNote })
  const courseRow = manager.getByRole('row').filter({ hasText: courseNote })
  await expect(tripRow).toBeVisible()
  await expect(courseRow).toBeVisible()

  await tripRow.getByRole('button', { name: /^Reject/ }).click()
  await manager.getByRole('dialog').getByLabel(/Reason/).fill('Team release that week, please pick other dates')
  await manager.getByRole('dialog').getByRole('button', { name: 'Reject request' }).click()
  await expect(manager.getByText('Request rejected')).toBeVisible()

  await courseRow.getByRole('button', { name: /^Approve/ }).click()
  await manager.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(manager.getByText('Request approved')).toBeVisible()
  await expect(tripRow).toHaveCount(0)
  await expect(courseRow).toHaveCount(0)

  await employee.reload()
  const trip = employee.getByRole('row').filter({ hasText: tripNote })
  const course = employee.getByRole('row').filter({ hasText: courseNote })
  await expect(trip.getByText('Rejected', { exact: true })).toBeVisible()
  await expect(trip.getByText('“Team release that week, please pick other dates”')).toBeVisible()
  await expect(trip.getByText(/Maria Test \(manager\)/)).toBeVisible()
  await expect(course.getByText('Approved', { exact: true })).toBeVisible()
  await expect(trip.getByRole('button', { name: /Cancel/ })).toHaveCount(0) // decided: no cancel
  await shot(employee, 'journey-employee-sees-outcomes')
})
