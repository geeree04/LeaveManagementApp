import { Button } from '@mantine/core'

// Fetches the list again, to pick up changes made by someone else
// (for example the manager's decision while the employee has the page open).
export function RefreshButton({ onClick, loading, label }) {
  return (
    <Button variant="default" size="xs" onClick={onClick} loading={loading} aria-label={label}>
      Refresh
    </Button>
  )
}
