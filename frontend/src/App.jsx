import { useEffect, useState } from 'react'

// Skeleton page for task #2: proves the browser reaches the backend through /api.
// It is replaced by the real sign-in and leave screens in tasks #7 and #8.
export default function App() {
  const [status, setStatus] = useState('checking…')

  useEffect(() => {
    fetch('/api/health')
      .then((res) => (res.ok ? res.json() : Promise.reject(res.status)))
      .then((body) => setStatus(body.status))
      .catch(() => setStatus('unreachable'))
  }, [])

  return (
    <main style={{ maxWidth: 640, margin: '4rem auto', padding: '0 1rem' }}>
      <h1>Leave Management</h1>
      <p>
        Backend status: <strong>{status}</strong>
      </p>
    </main>
  )
}
