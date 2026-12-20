import { Badge } from '@mantine/core'
import { STATUS } from '../format'

export function StatusBadge({ status }) {
  const s = STATUS[status] ?? { label: status, color: 'gray' }
  return (
    <Badge color={s.color} variant="light" size="md" radius="sm">
      {s.label}
    </Badge>
  )
}
