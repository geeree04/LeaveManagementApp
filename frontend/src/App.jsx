import { Center, Loader } from '@mantine/core'
import { useAuth } from './auth/useAuth'
import { Layout } from './components/Layout'
import { EmployeePage } from './pages/EmployeePage'
import { LoginPage } from './pages/LoginPage'
import { ManagerPage } from './pages/ManagerPage'

// No router needed: the signed-in user's role decides the page.
export default function App() {
  const { user, loading } = useAuth()

  if (loading) {
    return (
      <Center mih="100vh">
        <Loader aria-label="Loading" />
      </Center>
    )
  }
  if (!user) return <LoginPage />
  return <Layout>{user.role === 'MANAGER' ? <ManagerPage /> : <EmployeePage />}</Layout>
}
