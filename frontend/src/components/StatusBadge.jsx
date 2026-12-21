import { Badge } from '@mantine/core'
import { STATUS } from '../format'

// The badge never shrinks below its word (D14): in a table, a long comment in
// another column used to squeeze it to "APPROV…".
const NO_SHRINK = { root: { minWidth: 'max-content', flexShrink: 0 } }

export function StatusBadge({ status }) {
  const s = STATUS[status] ?? { label: status, color: 'gray' }
  return (
    <Badge color={s.color} c="gray.9" variant="light" size="md" radius="sm" styles={NO_SHRINK}>
      {s.label}
    </Badge>
  )
}
