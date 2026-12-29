import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { NoticesPage } from './pages/NoticesPage'
import { applyTheme, preferredTheme } from './utils/theme'
import './styles.css'

applyTheme(preferredTheme())

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <BrowserRouter>
      <NoticesPage />
    </BrowserRouter>
  </StrictMode>,
)
