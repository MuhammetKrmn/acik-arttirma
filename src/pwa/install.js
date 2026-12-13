import { useSyncExternalStore } from 'react';

// "Telefona yükle" (PWA) yardımcıları.
// Android Chrome yüklemeye hazır olunca beforeinstallprompt gönderir; olayı saklarız, kullanıcı
// Ayarlar'daki butona basınca gösteririz. iPhone'da bu olay yok: kullanıcıya Safari'deki adımlar anlatılır.

let deferredPrompt = null;
const listeners = new Set();
const notify = () => listeners.forEach((l) => l());

if (typeof window !== 'undefined') {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault(); // tarayıcının kendi kendine açtığı bandı gösterme, butona basınca açacağız
    deferredPrompt = e;
    notify();
  });
  window.addEventListener('appinstalled', () => {
    deferredPrompt = null;
    notify();
  });

  // Service worker sadece canlı sürümde (geliştirirken önbellek karışıklığı olmasın)
  if (import.meta.env.PROD && 'serviceWorker' in navigator) {
    window.addEventListener('load', () => {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    });
  }
}

function snapshot() {
  return deferredPrompt;
}

function subscribe(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Uygulama zaten ana ekrandan (yüklü olarak) mı açıldı? */
export function isInstalled() {
  if (typeof window === 'undefined') return false;
  return window.matchMedia?.('(display-mode: standalone)').matches || window.navigator.standalone === true;
}

/** iPhone / iPad mi? (yükleme sadece Safari'nin Paylaş menüsünden yapılabiliyor) */
export function isIos() {
  if (typeof navigator === 'undefined') return false;
  return /iphone|ipad|ipod/i.test(navigator.userAgent) || (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
}

/** { canPrompt, prompt } — canPrompt: tarayıcı tek tıkla yüklemeye hazır */
export function useInstallPrompt() {
  const evt = useSyncExternalStore(subscribe, snapshot, () => null);
  const prompt = async () => {
    if (!evt) return false;
    evt.prompt();
    const { outcome } = await evt.userChoice;
    deferredPrompt = null;
    notify();
    return outcome === 'accepted';
  };
  return { canPrompt: Boolean(evt), prompt };
}
