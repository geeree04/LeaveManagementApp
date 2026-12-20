import { AppShell, Button, Container, Group, Text, Title } from '@mantine/core'
import { useAuth } from '../auth/useAuth'

// Page frame: app name, who is signed in, and Sign out.
export function Layout({ children }) {
  const { user, logout } = useAuth()
  return (
    <AppShell header={{ height: 60 }} padding="md">
      <AppShell.Header>
        <Container size="lg" h="100%">
          <Group h="100%" justify="space-between">
            <Title order={1} size="h3">Leave Management</Title>
            {user && (
              <Group gap="md">
                <Text size="sm" c="dimmed" visibleFrom="sm">
                  {user.fullName} · {user.role === 'MANAGER' ? 'Manager' : 'Employee'}
                </Text>
                <Button variant="default" size="xs" onClick={logout}>
                  Sign out
                </Button>
              </Group>
            )}
          </Group>
        </Container>
      </AppShell.Header>
      <AppShell.Main>
        <Container size="lg">
          {children}
        </Container>
      </AppShell.Main>
    </AppShell>
  )
}
