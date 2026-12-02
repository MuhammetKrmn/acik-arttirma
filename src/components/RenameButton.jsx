import { useEffect, useRef, useState } from 'react';
import { createPortal } from 'react-dom';
import { api } from '../api';

// Menüdeki "İsmini değiştir" butonu ve açılan pencere.
// Cevaptaki username ile oturum güncellenir (onRenamed).
export default function RenameButton({ session, onRenamed, onLogout }) {
  const [open, setOpen] = useState(false);
  const [name, setName] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const inputRef = useRef(null);

  const trimmed = name.trim();
  const valid = trimmed.length >= 2 && trimmed.length <= 20;

  const show = () => {
    setName(session.username);
    setError(null);
    setOpen(true);
  };

  useEffect(() => {
    if (!open) return undefined;
    inputRef.current?.select();
    const onKey = (e) => {
      if (e.key === 'Escape') setOpen(false);
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [open]);

  const submit = async (e) => {
    e.preventDefault();
    if (!valid || saving) return;
    if (trimmed === session.username) {
      setOpen(false);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const me = await api.renameMe(session.playerToken, trimmed);
      onRenamed(me.username);
      setOpen(false);
    } catch (err) {
      if (err.code === 'TOKEN_INVALID' || err.code === 'TOKEN_REQUIRED') {
        onLogout();
        return;
      }
      setError(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <>
      <button
        type="button"
        onClick={show}
        className="px-4 py-2 rounded-full bg-slate-800/80 border border-slate-700 text-slate-300 hover:text-white hover:border-slate-500 text-sm font-bold transition-colors"
      >
        İsmini değiştir
      </button>

      {open &&
        createPortal(
          <div
            className="fixed inset-0 z-[60] bg-black/60 flex items-center justify-center p-6 text-white font-sans"
            onClick={() => setOpen(false)}
          >
            <form
              onSubmit={submit}
              onClick={(e) => e.stopPropagation()}
              className="w-full max-w-sm rounded-3xl border border-white/20 p-6 flex flex-col gap-4 shadow-[0_0_50px_rgba(79,70,229,0.4)]"
              style={{ background: 'linear-gradient(to bottom right, #4f46e5, #581c87)' }}
            >
              <h2 className="text-2xl font-black uppercase tracking-wider text-center">İsmini değiştir</h2>

              <div className="bg-black/30 rounded-2xl p-4 flex flex-col gap-2">
                <label htmlFor="new-username" className="text-xs font-bold text-white/70 uppercase tracking-wider">
                  Yeni kullanıcı adın
                </label>
                <input
                  id="new-username"
                  ref={inputRef}
                  maxLength={20}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  className="select-text bg-slate-950/70 border border-white/10 rounded-xl px-4 py-3 text-lg font-bold focus:outline-none focus:border-white/60"
                />
                <p className="text-[11px] text-white/50">2-20 karakter. Başkasıyla aynı ad olabilir.</p>
              </div>

              {error && (
                <div className="bg-red-950/80 border border-red-500/50 text-red-200 px-4 py-2 rounded-xl text-sm font-bold">
                  ⚠️ {error}
                </div>
              )}

              <div className="flex gap-3">
                <button
                  type="button"
                  onClick={() => setOpen(false)}
                  className="flex-1 py-3 rounded-2xl bg-slate-900/60 border border-white/20 font-black uppercase tracking-widest text-sm hover:bg-slate-900 transition-colors"
                >
                  Vazgeç
                </button>
                <button
                  type="submit"
                  disabled={!valid || saving}
                  className="flex-1 py-3 rounded-2xl bg-slate-900 border border-white/10 font-black uppercase tracking-widest text-sm hover:bg-slate-800 transition-colors disabled:opacity-50"
                >
                  {saving ? 'Kaydediliyor...' : 'Kaydet'}
                </button>
              </div>
            </form>
          </div>,
          document.body,
        )}
    </>
  );
}