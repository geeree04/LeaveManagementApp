import { expect, test } from '@playwright/test'
import { ALICE, MARIA, requestLeave, signIn } from './helpers'

// D14: a long manager comment squeezed the Status column and cut the badge to "APPROV…".
// Every status badge must show its whole word, whatever the other columns hold.
test('status badges are never cut off, even next to a long comment (D14)', async ({ browser }) => {
  const note = `Badge check ${Date.now()}`
  const comment = 'Approved, but please hand over the release checklist to Bob before you go and make sure the on-call rota is updated for both weeks. '.repeat(3).trim()

  const employee = await (await browser.newContext()).newPage()
  await signIn(employee, ALICE)
  await requestLeave(employee, { note })

  const manager = await (await browser.newContext()).newPage()
  await signIn(manager, MARIA)
  const row = manager.getByRole('row').filter({ hasText: note })
  await row.getByRole('button', { name: /^Approve/ }).click()
  await manager.getByRole('dialog').getByLabel(/Comment/).fill(comment)
  await manager.getByRole('dialog').getByRole('button', { name: 'Approve request' }).click()
  await expect(manager.getByText('Request approved')).toBeVisible()

  for (const width of [1280, 1024]) {
    await employee.setViewportSize({ width, height: 800 })
    await employee.reload()
    await expect(employee.getByRole('row').filter({ hasText: note }).getByText('Approved', { exact: true })).toBeVisible()
    const cut = await employee.locator('.mantine-Badge-label').evaluateAll((labels) =>
      labels.filter((l) => l.scrollWidth > l.clientWidth + 1).map((l) => l.textContent))
    expect(cut, `cut-off badges at ${width}px`).toEqual([])
  }
})
