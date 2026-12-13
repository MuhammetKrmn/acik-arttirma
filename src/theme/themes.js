import { useSyncExternalStore } from 'react';

// Üç tema. Ekranların yerleşimi her temada aynı; tema sadece "kostümü" değiştirir:
// renkler, yazı tipleri, kenarlıklar, gölgeler (değerler index.css'te [data-theme] altında).
// Seçilen tema cihazda saklanır. Hesaplar gelince hesaba taşınacak.
export const THEMES = [
  {
    id: 'stadyum',
    name: 'Stadyum Gecesi',
    sub: 'Varsayılan',
    themeColor: '#05140f',
    kicker: 'Transfer gecesi başladı',
    tagline: 'Üç menajer, tek bütçe, 22 ihale. Kadronu kur, rakiplerini parasız bırak.',
  },
  {
    id: 'album',
    name: 'Çıkartma Albümü',
    sub: 'Renkli ve eğlenceli',
    themeColor: '#f4ead5',
    kicker: 'Albümünü doldur!',
    tagline: 'Albümüne 11 çıkartma lazım. Rakiplerin aynı kartın peşinde, parayı akıllı harca!',
  },
  {
    id: 'gazete',
    name: 'Spor Gazetesi',
    sub: 'Sade, gazete kâğıdı',
    themeColor: '#f3f0e8',
    kicker: 'Son dakika',
    tagline: 'Üç menajer aynı oyunculara talip. Tokmak inmeden son teklifi veren kazanır.',
  },
];

export const DEFAULT_THEME = 'stadyum';
const STORAGE_KEY = 'acikArttirma.theme';

function isTheme(id) {
  return THEMES.some((t) => t.id === id);
}

function readStored() {
  try {
    const v = localStorage.getItem(STORAGE_KEY);
    return isTheme(v) ? v : DEFAULT_THEME;
  } catch {
    return DEFAULT_THEME;
  }
}

let current = readStored();
const listeners = new Set();

function apply(id) {
  if (typeof document === 'undefined') return;
  document.documentElement.dataset.theme = id;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', THEMES.find((t) => t.id === id).themeColor);
}

// Sayfa açılır açılmaz uygula: React çizmeden önce doğru renkler gelsin, yanıp sönme olmasın.
apply(current);

export function getTheme() {
  return current;
}

export function setTheme(id) {
  if (!isTheme(id) || id === current) return;
  current = id;
  try {
    localStorage.setItem(STORAGE_KEY, id);
  } catch {
    // Depolama kapalıysa (gizli mod) tema sadece bu oturumda geçerli olur.
  }
  apply(id);
  listeners.forEach((l) => l());
}

function subscribe(listener) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

/** Seçili temanın bilgisi ({ id, name, kicker, tagline, ... }). Tema değişince bileşen yeniden çizilir. */
export function useTheme() {
  const id = useSyncExternalStore(subscribe, getTheme, getTheme);
  return THEMES.find((t) => t.id === id);
}
