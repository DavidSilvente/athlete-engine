import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useState } from 'react'
import { Route, Routes } from 'react-router'
import HomePage from '@/pages/HomePage'
import OccurrencePage from '@/pages/OccurrencePage'

export default function App() {
  const [queryClient] = useState(
    () => new QueryClient({ defaultOptions: { queries: { retry: false } } }),
  )
  return (
    <QueryClientProvider client={queryClient}>
      <main className="mx-auto flex min-h-dvh max-w-lg flex-col gap-4 p-4">
        <Routes>
          <Route path="/" element={<HomePage />} />
          <Route path="/sessions/:sessionId/:date" element={<OccurrencePage />} />
        </Routes>
      </main>
    </QueryClientProvider>
  )
}
