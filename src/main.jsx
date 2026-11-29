import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'

import App from './App.jsx'
import ServerStatus from './components/ServerStatus.jsx'
import './index.css'
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <ServerStatus />
    <App />
  </StrictMode>,
)
