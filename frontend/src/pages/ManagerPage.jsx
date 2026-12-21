import { Alert, Button, Group, Loader, Modal, SegmentedControl, Stack, Table, Text, Textarea, Title } from '@mantine/core'
import { notifications } from '@mantine/notifications'
import { useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import { RefreshButton } from '../components/RefreshButton'
import { StatusBadge } from '../components/StatusBadge'
import { TYPE_LABELS, formatDateTime, formatRange } from '../format'

const VIEWS = [
  { value: 'PENDING', label: 'To review' },
  { value: 'APPROVED', label: 'Approved' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'ALL', label: 'All' },
]

export function ManagerPage() {
  const [view, setView] = useState('PENDING')
  const [requests, setRequests] = useState(null)
  const [loadError, setLoadError] = useState(null)
  const [reloadKey, setReloadKey] = useState(0)
  const reload = useCallback(() => setReloadKey((k) => k + 1), [])
  const [refreshing, setRefreshing] = useState(false)
  const [deciding, setDeciding] = useState(null) // { request, action: 'approve' | 'reject' }

  useEffect(() => {
    let active = true
    api.allRequests(view === 'ALL' ? [] : [view])
      .then((list) => {
        if (!active) return
        setRequests(list)
        setLoadError(null)
      })
      .catch((e) => active && setLoadError(e.message))
      .finally(() => active && setRefreshing(false))
    return () => {
      active = false
    }
  }, [view, reloadKey])

  const pending = view === 'PENDING'

  return (
    <Stack gap="md" py="md">
      <Group justify="space-between" align="flex-end">
        <div>
          <Title order={2} size="h3">Leave requests</Title>
          <Text size="sm" c="dimmed">
            {pending ? 'Oldest first, so nobody waits longest.' : 'Every request with this status.'}
          </Text>
        </div>
        <Group gap="sm" align="center">
          <RefreshButton
            label="Refresh requests"
            loading={refreshing}
            onClick={() => {
              setRefreshing(true)
              reload()
            }}
          />
          <SegmentedControl
            aria-label="Show requests"
            data={VIEWS}
            value={view}
            onChange={(v) => {
              setRequests(null)
              setView(v)
            }}
          />
        </Group>
      </Group>

      {loadError && (
        <Alert color="red" variant="light" role="alert">
          {loadError} <Button variant="subtle" size="compact-sm" onClick={reload}>Try again</Button>
        </Alert>
      )}
      {requests === null && !loadError && <Loader size="sm" aria-label="Loading requests" />}
      {requests && requests.length === 0 && (
        <Text c="dimmed">{pending ? 'Nothing to review. All requests have a decision.' : 'No requests here yet.'}</Text>
      )}
      {requests && requests.length > 0 && (
        <Table.ScrollContainer minWidth={860}>
          <Table striped verticalSpacing="sm" highlightOnHover>
            <Table.Thead>
              <Table.Tr>
                <Table.Th scope="col">Employee</Table.Th>
                <Table.Th scope="col">Dates</Table.Th>
                <Table.Th scope="col">Type</Table.Th>
                <Table.Th scope="col">Days</Table.Th>
                <Table.Th scope="col">{pending ? 'Requested' : 'Status'}</Table.Th>
                <Table.Th scope="col">{pending ? <span className="visually-hidden">Actions</span> : 'Decision'}</Table.Th>
              </Table.Tr>
            </Table.Thead>
            <Table.Tbody>
              {requests.map((r) => (
                <Table.Tr key={r.id}>
                  <Table.Td>
                    <Text size="sm" fw={500}>{r.employee.fullName}</Text>
                    <Text size="xs" c="dimmed">{r.employee.email}</Text>
                  </Table.Td>
                  <Table.Td>
                    <Text size="sm">{formatRange(r.startDate, r.endDate)}</Text>
                    {r.note && <Text size="xs" c="dimmed">{r.note}</Text>}
                    {r.status === 'PENDING' && <AlsoOff people={r.alsoOff} />}
                  </Table.Td>
                  <Table.Td>{TYPE_LABELS[r.leaveType]}</Table.Td>
                  <Table.Td>{r.workingDays}</Table.Td>
                  <Table.Td>
                    {pending ? <Text size="sm">{formatDateTime(r.createdAt)}</Text> : <StatusBadge status={r.status} />}
                  </Table.Td>
                  <Table.Td>
                    {r.status === 'PENDING' ? (
                      <Group gap="xs" wrap="nowrap">
                        <Button size="xs" color="teal.9" onClick={() => setDeciding({ request: r, action: 'approve' })}
                          aria-label={`Approve ${r.employee.fullName}, ${formatRange(r.startDate, r.endDate)}`}>
                          Approve
                        </Button>
                        <Button size="xs" color="red.9" variant="outline" onClick={() => setDeciding({ request: r, action: 'reject' })}
                          aria-label={`Reject ${r.employee.fullName}, ${formatRange(r.startDate, r.endDate)}`}>
                          Reject
                        </Button>
                      </Group>
                    ) : r.decidedAt ? (
                      <>
                        {r.decisionComment && <Text size="sm">“{r.decisionComment}”</Text>}
                        <Text size="xs" c="dimmed">{r.decidedBy?.fullName} · {formatDateTime(r.decidedAt)}</Text>
                      </>
                    ) : (
                      <Text size="xs" c="dimmed">Cancelled by the employee</Text>
                    )}
                  </Table.Td>
                </Table.Tr>
              ))}
            </Table.Tbody>
          </Table>
        </Table.ScrollContainer>
      )}

      <DecisionDialog
        key={deciding ? `${deciding.request.id}-${deciding.action}` : 'none'}
        deciding={deciding}
        onClose={() => setDeciding(null)}
        onDone={() => {
          setDeciding(null)
          reload()
        }}
      />
    </Stack>
  )
}

// Who else is off on overlapping dates (pending or approved), to help judge team cover.
function AlsoOff({ people }) {
  if (!people?.length) return null
  return (
    // Dark orange: about 7:1 contrast on white (WCAG AA needs 4.5:1).
    <Text size="xs" c="#9a3412" mt={4}>
      Also off:{' '}
      {people
        .map((p) => `${p.fullName}, ${formatRange(p.startDate, p.endDate)} (${p.status === 'APPROVED' ? 'approved' : 'pending'})`)
        .join('; ')}
    </Text>
  )
}

function DecisionDialog({ deciding, onClose, onDone }) {
  const [comment, setComment] = useState('')
  const [error, setError] = useState(null)
  const [saving, setSaving] = useState(false)
  const reject = deciding?.action === 'reject'
  const r = deciding?.request

  async function submit(e) {
    e.preventDefault()
    setError(null)
    if (reject && !comment.trim()) {
      setError('Please say why the request is rejected.')
      return
    }
    setSaving(true)
    try {
      const text = comment.trim() || null
      if (reject) await api.reject(r.id, text)
      else await api.approve(r.id, text)
      notifications.show({
        color: reject ? 'red' : 'green',
        title: reject ? 'Request rejected' : 'Request approved',
        message: `${r.employee.fullName}, ${formatRange(r.startDate, r.endDate)}`,
      })
      onDone()
    } catch (err) {
      if (err.status === 409) {
        // Someone (the employee or another tab) changed it first: show it and refresh the list.
        notifications.show({ color: 'orange', title: 'Already changed', message: err.message })
        onDone()
      } else {
        setError(err.fieldErrors?.comment || err.message)
        setSaving(false)
      }
    }
  }

  return (
    <Modal opened={!!deciding} onClose={onClose} centered closeButtonProps={{ "aria-label": "Close" }}
      title={reject ? 'Reject this request?' : 'Approve this request?'}>
      {r && (
        <form onSubmit={submit} noValidate>
          <Stack>
            <div>
              <Text size="sm">
                {r.employee.fullName}: {TYPE_LABELS[r.leaveType]}, {formatRange(r.startDate, r.endDate)} ({r.workingDays} working day{r.workingDays === 1 ? '' : 's'})
              </Text>
              <AlsoOff people={r.alsoOff} />
            </div>
            <Textarea
              label={reject ? 'Reason (the employee will see this)' : 'Comment (optional)'}
              description={`${comment.length}/500`}
              maxLength={500}
              autosize
              minRows={2}
              required={reject}
              data-autofocus
              value={comment}
              onChange={(e) => {
                setComment(e.currentTarget.value)
                setError(null)
              }}
              error={error}
            />
            <Group justify="flex-end">
              <Button variant="default" onClick={onClose}>Back</Button>
              <Button type="submit" color={reject ? "red.9" : "teal.9"} loading={saving}>
                {reject ? 'Reject request' : 'Approve request'}
              </Button>
            </Group>
          </Stack>
        </form>
      )}
    </Modal>
  )
}
