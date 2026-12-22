import {
  Alert, Button, Card, Group, Loader, Modal, Select, SimpleGrid, Stack, Table, Text, TextInput, Textarea, Title,
} from '@mantine/core'
import { notifications } from '@mantine/notifications'
import { Fragment, useCallback, useEffect, useState } from 'react'
import { api } from '../api/client'
import { RefreshButton } from '../components/RefreshButton'
import { StatusBadge } from '../components/StatusBadge'
import { TYPE_LABELS, formatDateTime, formatRange, todayIso, workingDays } from '../format'

const EMPTY = { leaveType: 'ANNUAL', startDate: '', endDate: '', note: '' }

export function EmployeePage() {
  const [requests, setRequests] = useState(null)
  const [loadError, setLoadError] = useState(null)

  // Bumping reloadKey fetches the list again (after a create or cancel).
  const [reloadKey, setReloadKey] = useState(0)
  const load = useCallback(() => setReloadKey((k) => k + 1), [])
  const [refreshing, setRefreshing] = useState(false)

  useEffect(() => {
    let active = true
    api.myRequests()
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
  }, [reloadKey])

  return (
    <Stack gap="xl" py="md">
      <NewRequestForm onCreated={load} />
      <section aria-labelledby="my-requests-title">
        <Group justify="space-between" align="center" mb="sm">
          <Title order={2} size="h3" id="my-requests-title">My requests</Title>
          <RefreshButton
            label="Refresh my requests"
            loading={refreshing}
            onClick={() => {
              setRefreshing(true)
              load()
            }}
          />
        </Group>
        {loadError && (
          <Alert color="red" variant="light" role="alert" mb="sm">
            {loadError} <Button variant="subtle" size="compact-sm" onClick={load}>Try again</Button>
          </Alert>
        )}
        {requests === null && !loadError && <Loader size="sm" aria-label="Loading your requests" />}
        {requests && <MyRequestsTable requests={requests} onChanged={load} />}
      </section>
    </Stack>
  )
}

function NewRequestForm({ onCreated }) {
  const [form, setForm] = useState(EMPTY)
  const [errors, setErrors] = useState({})
  const [formError, setFormError] = useState(null)
  const [saving, setSaving] = useState(false)

  const set = (field) => (value) => {
    setForm((f) => ({ ...f, [field]: value }))
    setErrors((e) => ({ ...e, [field]: undefined }))
  }
  const days = workingDays(form.startDate, form.endDate)
  // Sick leave may start up to 30 days ago (same rule as the server).
  const minStart = form.leaveType === 'SICK'
    ? new Date(Date.parse(`${todayIso()}T00:00:00Z`) - 30 * 86400000).toISOString().slice(0, 10)
    : todayIso()
  // Sick leave booked ahead needs a note, such as the medical certificate (same rule as the server).
  const noteRequired = form.leaveType === 'SICK' && !!form.startDate && form.startDate > todayIso()

  async function onSubmit(e) {
    e.preventDefault()
    setFormError(null)
    const local = {}
    if (!form.startDate) local.startDate = 'Choose a start date.'
    if (!form.endDate) local.endDate = 'Choose an end date.'
    if (noteRequired && !form.note.trim()) {
      local.note = "Sick leave booked ahead needs a note, for example the medical certificate or doctor's note."
    }
    if (Object.keys(local).length) {
      setErrors(local)
      return
    }
    setSaving(true)
    try {
      await api.createRequest({ ...form, note: form.note.trim() || null })
      notifications.show({ color: 'green', title: 'Request sent', message: 'Your request is pending until your manager decides.' })
      setForm(EMPTY)
      setErrors({})
      onCreated()
    } catch (err) {
      setErrors(err.fieldErrors || {})
      setFormError(err.message)
    } finally {
      setSaving(false)
    }
  }

  return (
    <Card withBorder radius="md" padding="lg" component="section" aria-labelledby="new-request-title">
      <Title order={2} size="h3" id="new-request-title" mb="sm">Request time off</Title>
      <form onSubmit={onSubmit} noValidate>
        <Stack>
          {formError && <Alert color="red" variant="light" role="alert">{formError}</Alert>}
          <SimpleGrid cols={{ base: 1, sm: 3 }}>
            <Select
              label="Type"
              data={Object.entries(TYPE_LABELS).map(([value, label]) => ({ value, label }))}
              value={form.leaveType}
              onChange={(v) => set('leaveType')(v ?? 'ANNUAL')}
              allowDeselect={false}
              error={errors.leaveType}
              required
            />
            <TextInput
              label="First day"
              type="date"
              min={minStart}
              value={form.startDate}
              onChange={(e) => {
                const v = e.currentTarget.value
                set('startDate')(v)
                if (!form.endDate || form.endDate < v) set('endDate')(v)
              }}
              error={errors.startDate}
              required
            />
            <TextInput
              label="Last day"
              type="date"
              min={form.startDate || minStart}
              value={form.endDate}
              onChange={(e) => set('endDate')(e.currentTarget.value)}
              error={errors.endDate}
              required
            />
          </SimpleGrid>
          <Textarea
            label={noteRequired ? 'Note' : 'Note (optional)'}
            description={noteRequired
              ? `Required for sick leave booked ahead: mention the medical certificate or doctor's note. ${form.note.length}/500`
              : `${form.note.length}/500`}
            required={noteRequired}
            maxLength={500}
            autosize
            minRows={2}
            value={form.note}
            onChange={(e) => set('note')(e.currentTarget.value)}
            error={errors.note}
          />
          <Group justify="space-between">
            <Text size="sm" c="dimmed" aria-live="polite">
              {form.startDate && form.endDate
                ? `${days} working day${days === 1 ? '' : 's'} (Monday to Friday)`
                : form.leaveType === 'SICK'
                  ? 'Sick leave can start up to 30 days ago.'
                  : 'Weekends are not counted.'}
            </Text>
            <Button type="submit" loading={saving}>Send request</Button>
          </Group>
        </Stack>
      </form>
    </Card>
  )
}

function MyRequestsTable({ requests, onChanged }) {
  const [toCancel, setToCancel] = useState(null)
  const [cancelling, setCancelling] = useState(false)

  if (requests.length === 0) {
    return <Text c="dimmed">You haven't requested any time off yet. Use the form above to send your first request.</Text>
  }

  // The server lists leave that hasn't ended first, then past leave; mark where past leave starts.
  // "Today" is the business time zone, the same as the server's sort.
  const today = todayIso()
  const firstPast = requests.findIndex((r) => r.endDate < today)

  async function confirmCancel() {
    setCancelling(true)
    try {
      await api.cancelRequest(toCancel.id)
      notifications.show({ color: 'gray', title: 'Request cancelled', message: formatRange(toCancel.startDate, toCancel.endDate) })
    } catch (err) {
      // A 401 already sent the user back to sign-in with its own message; don't add a second one.
      if (err.status !== 401) notifications.show({ color: 'red', title: "Couldn't cancel", message: err.message })
    } finally {
      setCancelling(false)
      setToCancel(null)
      onChanged()
    }
  }

  return (
    <>
      <Table.ScrollContainer minWidth={760}>
        <Table striped verticalSpacing="sm" highlightOnHover>
          <Table.Thead>
            <Table.Tr>
              <Table.Th scope="col">Dates</Table.Th>
              <Table.Th scope="col">Type</Table.Th>
              <Table.Th scope="col">Days</Table.Th>
              <Table.Th scope="col">Status</Table.Th>
              <Table.Th scope="col">Manager's decision</Table.Th>
              <Table.Th scope="col"><span className="visually-hidden">Actions</span></Table.Th>
            </Table.Tr>
          </Table.Thead>
          <Table.Tbody>
            {requests.map((r, i) => (
              <Fragment key={r.id}>
                {i === firstPast && (
                  <Table.Tr>
                    <Table.Th scope="colgroup" colSpan={6}>
                      <Text size="xs" fw={700} tt="uppercase" c="dimmed">Past leave</Text>
                    </Table.Th>
                  </Table.Tr>
                )}
                <Table.Tr>
                  <Table.Td>
                    <Text size="sm" fw={500}>{formatRange(r.startDate, r.endDate)}</Text>
                    {r.note && <Text size="xs" c="dimmed">{r.note}</Text>}
                  </Table.Td>
                  <Table.Td>{TYPE_LABELS[r.leaveType]}</Table.Td>
                  <Table.Td>{r.workingDays}</Table.Td>
                  <Table.Td><StatusBadge status={r.status} /></Table.Td>
                  <Table.Td>
                    {r.decidedAt ? (
                      <>
                        {r.decisionComment && <Text size="sm">“{r.decisionComment}”</Text>}
                        <Text size="xs" c="dimmed">{r.decidedBy?.fullName} · {formatDateTime(r.decidedAt)}</Text>
                      </>
                    ) : (
                      <Text size="xs" c="dimmed">{r.status === 'CANCELLED' ? 'You cancelled this request' : 'Waiting for a decision'}</Text>
                    )}
                  </Table.Td>
                  <Table.Td>
                    {r.status === 'PENDING' && (
                      <Button variant="subtle" color="red" c="red.9" size="xs" onClick={() => setToCancel(r)}
                        aria-label={`Cancel request for ${formatRange(r.startDate, r.endDate)}`}>
                        Cancel
                      </Button>
                    )}
                  </Table.Td>
                </Table.Tr>
              </Fragment>
            ))}
          </Table.Tbody>
        </Table>
      </Table.ScrollContainer>
      <Modal opened={!!toCancel} onClose={() => setToCancel(null)} title="Cancel this request?" centered
        closeButtonProps={{ "aria-label": "Close" }}>
        <Text size="sm" mb="md">
          {toCancel && `${TYPE_LABELS[toCancel.leaveType]}, ${formatRange(toCancel.startDate, toCancel.endDate)}.`} This can't be undone.
        </Text>
        <Group justify="flex-end">
          <Button variant="default" onClick={() => setToCancel(null)}>Keep it</Button>
          <Button color="red.9" loading={cancelling} onClick={confirmCancel}>Cancel request</Button>
        </Group>
      </Modal>
    </>
  )
}
