// Display helpers. Leave dates are plain dates (no time), so they are formatted in UTC
// to avoid shifting a day. Decision times are instants, shown in the business time zone.

const dateFmt = new Intl.DateTimeFormat('en-GB', {
  weekday: 'short', day: 'numeric', month: 'short', year: 'numeric', timeZone: 'UTC',
})
const dateTimeFmt = new Intl.DateTimeFormat('en-GB', {
  day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit',
  timeZone: 'Indian/Mauritius',
})

export const formatDate = (iso) => (iso ? dateFmt.format(new Date(`${iso}T00:00:00Z`)) : '')
export const formatDateTime = (iso) => (iso ? dateTimeFmt.format(new Date(iso)) : '')

export function formatRange(start, end) {
  return start === end ? formatDate(start) : `${formatDate(start)} – ${formatDate(end)}`
}

export const TYPE_LABELS = { ANNUAL: 'Annual leave', SICK: 'Sick leave', OTHER: 'Other' }

export const STATUS = {
  PENDING: { label: 'Pending', color: 'yellow' },
  APPROVED: { label: 'Approved', color: 'green' },
  REJECTED: { label: 'Rejected', color: 'red' },
  CANCELLED: { label: 'Cancelled', color: 'gray' },
}

// Same rule as the server (LeaveRules.workingDays): Monday to Friday, both ends included.
export function workingDays(start, end) {
  if (!start || !end || end < start) return 0
  let days = 0
  for (let d = new Date(`${start}T00:00:00Z`); d <= new Date(`${end}T00:00:00Z`); d.setUTCDate(d.getUTCDate() + 1)) {
    const wd = d.getUTCDay()
    if (wd !== 0 && wd !== 6) days++
  }
  return days
}

// Today in the business time zone, as YYYY-MM-DD (for the date inputs' min value).
export function todayIso() {
  return new Intl.DateTimeFormat('en-CA', { timeZone: 'Indian/Mauritius' }).format(new Date())
}
