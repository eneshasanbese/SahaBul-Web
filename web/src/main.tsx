import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { createBrowserRouter } from 'react-router'
import { RouterProvider } from 'react-router/dom'
import { App } from './App'
import { MenuBadgeProvider } from './components/MenuBadgeProvider'
import { StripProvider } from './components/StripProvider'
import { SessionProvider } from './session/SessionProvider'
import './styles/theme.css'
import './styles/base.css'

// Sayfaların adresleri App'tedir. Ödeme'deki çıkış onayı (`useBlocker`) bu tür yönlendirici ister
const router = createBrowserRouter([
  {
    path: '*',
    element: (
      <StripProvider>
        <SessionProvider>
          <MenuBadgeProvider>
            <App />
          </MenuBadgeProvider>
        </SessionProvider>
      </StripProvider>
    ),
  },
])

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <RouterProvider router={router} />
  </StrictMode>,
)
