import { render } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import App from '@/App'
import { basename } from '@/basename'

export const renderApp = (path = '/app/') =>
  render(
    <MemoryRouter basename={basename} initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  )
