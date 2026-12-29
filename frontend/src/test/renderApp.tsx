import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import App from '@/App'

export const renderApp = (path = '/app/') =>
  render(
    <MemoryRouter basename="/app" initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
