import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { useState } from 'react'
import { Route, Routes } from 'react-router'
import { TabBar } from '@/components/TabBar'
import BodyPage from '@/pages/BodyPage'
import SessionPage from '@/pages/SessionPage'
import StatsPage from '@/pages/StatsPage'
import PriorityPage from '@/pages/PriorityPage'
import TodayPage from '@/pages/TodayPage'
import UnplannedPage from '@/pages/UnplannedPage'
import UnplannedSessionPage from '@/pages/UnplannedSessionPage'
import PlanEditPage from '@/pages/PlanEditPage'
import PlanPage from '@/pages/PlanPage'

export default function App() {
  const [queryClient] = useState(
    () => new QueryClient({ defaultOptions: { queries: { retry: false } } }),
  )
  return (
    <QueryClientProvider client={queryClient}>
      <main className="mx-auto flex min-h-dvh max-w-[40rem] flex-col gap-4 px-5 pt-6 pb-28">
        <Routes>
          <Route path="/" element={<TodayPage />} />
          <Route path="/sessions/:sessionId/:date/:step?" element={<SessionPage />} />
          <Route path="/body" element={<BodyPage />} />
          <Route path="/stats" element={<StatsPage />} />
          <Route path="/priority" element={<PriorityPage />} />
          <Route path="/sessions/unplanned" element={<UnplannedPage />} />
          <Route
            path="/sessions/unplanned/:date/:time/:step?"
            element={<UnplannedSessionPage />}
          />
          <Route path="/plan" element={<PlanPage />} />
          <Route path="/plan/edit" element={<PlanEditPage />} />
        </Routes>
      </main>
      <TabBar />
    </QueryClientProvider>
  )
}
