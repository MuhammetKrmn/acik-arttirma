import { useEffect, useId, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { IconClose } from './icons';

// Temaya uyan pencere. Telefonda alttan açılan panel, geniş ekranda ortada pencere.
// Escape, X ve arka plana tıklama kapatır. Açılınca odak pencereye (ya da autoFocus'lu kutuya) gider,
// kapatılınca pencereyi açan butona döner.
export default function Sheet({ title, onClose, children, wide = false }) {
  const titleId = useId();
  const panelRef = useRef(null);
  // Pencere açılmadan önce odakta olan öğe (ilk çizimde, autoFocus'tan önce okunur)
  const [opener] = useState(() => document.activeElement);

  const close = () => {
    if (opener instanceof HTMLElement) opener.focus();
    onClose();
  };
  const closeRef = useRef(close);
  useEffect(() => {
    closeRef.current = close;
  });

  useEffect(() => {
    // İçerideki bir kutu kendi odağını aldıysa (autoFocus) ona dokunma, yoksa pencereye odaklan
    if (!panelRef.current?.contains(document.activeElement)) panelRef.current?.focus();
    const onKey = (e) => {
      if (e.key === 'Escape') closeRef.current();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, []);

  return createPortal(
    <div
      className="ui-overlay fixed inset-0 z-[60] flex items-end sm:items-center justify-center sm:p-6 animate-fade-in"
      onClick={close}
    >
      <div
        ref={panelRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby={titleId}
        tabIndex={-1}
        onClick={(e) => e.stopPropagation()}
        className={`ui-sheet w-full ${wide ? 'sm:max-w-2xl' : 'sm:max-w-md'} max-h-[92dvh] overflow-y-auto outline-none flex flex-col gap-5 p-5 sm:p-6 pb-[max(1.25rem,env(safe-area-inset-bottom))]`}
      >
        <div className="flex items-center justify-between gap-3">
          <h2 id={titleId} className="ui-display text-3xl leading-none">
            {title}
          </h2>
          <button type="button" onClick={close} aria-label="Kapat" className="ui-chip ui-press w-11 h-11 shrink-0 flex items-center justify-center">
            <IconClose />
          </button>
        </div>
        {children}
      </div>
    </div>,
    document.body,
  );
}
