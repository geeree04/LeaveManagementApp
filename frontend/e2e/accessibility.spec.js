import AxeBuilder from '@axe-core/playwright'
import { expect, test } from '@playwright/test'
import { ALICE, MARIA, signIn } from './helpers'

// Automatic accessibility scan (axe-core, WCAG 2.1 A and AA rules) of each screen and dialog.
// It finds problems like missing labels, low contrast or broken ARIA; it can't judge everything,
// so the keyboard tests and a manual pass are still needed.
async function scan(page) {
  await page.waitForTimeout(500) // let dialogs finish fading in, or half-transparent text looks low-contrast
  const results = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa']).analyze()
  const summary = results.violations.map((v) =>
    `${v.id} (${v.impact}): ${v.help} -> ${v.nodes.map((n) => n.html.slice(0, 80)).join(' | ')}`)
  expect(summary, summary.join('\n')).toEqual([])
}

test('sign-in page, including the error state', async ({ page }) => {
  await page.goto('/')
  await scan(page)
  await signIn(page, ALICE, 'wrong-password')
  await expect(page.getByRole('alert')).toBeVisible()
  await scan(page)
})

test('employee page, including field errors and the cancel dialog', async ({ page }) => {
  await signIn(page, ALICE)
  await expect(page.getByRole('heading', { name: 'My requests' })).toBeVisible()
  await scan(page)
  await page.getByRole('button', { name: 'Send request' }).click() // empty form: field errors
  await expect(page.getByText('Choose a start date.')).toBeVisible()
  await scan(page)
  await page.getByRole('button', { name: /Cancel request for/ }).first().click()
  await expect(page.getByRole('dialog')).toBeVisible()
  await scan(page)
})

test('manager page, each filter and the reject dialog', async ({ page }) => {
  await signIn(page, MARIA)
  await expect(page.getByRole('heading', { name: 'Leave requests' })).toBeVisible()
  await scan(page)
  for (const filter of ['Approved', 'Rejected', 'All']) {
    await page.getByText(filter, { exact: true }).click()
    await scan(page)
  }
  await page.getByText('To review', { exact: true }).click()
  await page.getByRole('button', { name: /^Reject/ }).first().click()
  await page.getByRole('dialog').getByRole('button', { name: 'Reject request' }).click()
  await expect(page.getByRole('dialog').getByText('Please say why the request is rejected.')).toBeVisible()
  await scan(page)
})
