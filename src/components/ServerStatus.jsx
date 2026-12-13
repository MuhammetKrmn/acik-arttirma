import { useEffect, useState } from 'react';
import { api } from '../api';

// Ücretsiz sunucu 15 dk boşta kalınca uyur, ilk istekte yaklaşık 1 dk'da uyanır.
// Sunucu cevap verene kadar ekranın üstünde bir bilgi bandı gösterir.
export default function ServerStatus() {
  const [state, setState] = useState('checking'); // checking | waking | slow | up

  useEffect(() => {
    let alive = true;
    let timer;
    const started = Date.now();

    const check = async () => {
      const ok = await api.health();
      if (!alive) return;
      if (ok) {
        setState('up');
        return;
      }
      setState(Date.now() - started > 180_000 ? 'slow' : 'waking');
      timer = setTimeout(check, 3000);
    };

    check();
    return () => {
      alive = false;
      clearTimeout(timer);
    };
  }, []);

  if (state === 'checking' || state === 'up') return null;

  return (
    <div role="status" className="fixed top-0 inset-x-0 z-[100] text-center text-sm font-bold py-2 px-4 shadow-lg" style={{ background: 'var(--kicker-bg)', color: 'var(--kicker-fg)' }}>
      {state === 'waking'
        ? '⏳ Sunucu uyanıyor, bu ilk açılışta 1 dakika kadar sürebilir...'
        : '⚠️ Sunucu hâlâ cevap vermiyor. Biraz bekleyip sayfayı yenile.'}
    </div>
  );
}