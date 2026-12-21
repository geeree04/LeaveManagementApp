import { expect } from '@playwright/test'
export const PASSWORD = 'Password123!'
export const ALICE = 'alice.employee@example.test'
export const BOB = 'bob.employee@example.test'
export const MARIA = 'maria.manager@example.test'

export async function signIn(page, email, password = PASSWORD) {
  await page.goto('/')
  await page.getByLabel('Email').fill(email)
  await page.getByRole('textbox', { name: 'Password' }).fill(password)
  await page.getByRole('button', { name: 'Sign in' }).click()
}

// A random Monday 2 to 40 years ahead, so re-runs never collide with earlier data.
export function randomMonday() {
  const d = new Date()
  d.setUTCDate(d.getUTCDate() + ((8 - d.getUTCDay()) % 7 || 7) + 7 * (100 + Math.floor(Math.random() * 1900)))
  return d
}

export function iso(date, plusDays = 0) {
  const d = new Date(date)
  d.setUTCDate(d.getUTCDate() + plusDays)
  return d.toISOString().slice(0, 10)
}

export async function shot(page, name) {
  if (process.env.EVIDENCE_DIR) {
    await page.waitForTimeout(600) // let button and toast animations finish so the picture is clean
    await page.screenshot({ path: `${process.env.EVIDENCE_DIR}/${name}.png`, fullPage: true })
  }
}

// Fills the request form for a random free week and sends it. If an earlier test run already
// used that week (overlap message), it tries another week. Returns the Monday it used.
export async function requestLeave(page, { note, lengthDays = 1 }) {
  for (let attempt = 0; attempt < 5; attempt++) {
    const monday = randomMonday()
    await page.getByLabel('First day').fill(iso(monday))
    await page.getByLabel('Last day').fill(iso(monday, lengthDays - 1))
    if (note !== undefined) await page.getByLabel('Note (optional)').fill(note)
    // Count the "Request sent" toasts first: an earlier one may still be on screen (D15).
    const sent = page.getByText('Request sent', { exact: true })
    const overlap = page.getByText('These dates overlap one of your pending or approved requests.')
    const before = await sent.count()
    await page.getByRole('button', { name: 'Send request' }).click()
    await expect.poll(async () => (await sent.count()) > before || (await overlap.isVisible())).toBe(true)
    if ((await sent.count()) > before) return monday
  }
  throw new Error('Could not find a free week after 5 tries')
}
