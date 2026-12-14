import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'

// Tema en başta uygulanır: ilk çizimde doğru renkler gelsin.
import './theme/themes.js'
// "Telefona yükle" olayını erkenden yakala ve service worker'ı kaydet
import './pwa/install.js'
import App from './App.jsx'
import ServerStatus from './components/ServerStatus.jsx'
import './index.css'
createRoot(document.getElementById('root')).render(
  <StrictMode>
    <ServerStatus />
    <App />
  </StrictMode>,
)
