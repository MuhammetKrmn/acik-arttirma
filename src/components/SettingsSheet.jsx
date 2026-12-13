import { useState } from 'react';
import { api } from '../api';
import { THEMES, setTheme, useTheme } from '../theme/themes';
import Sheet from './ui/Sheet';
import InstallSection from './InstallSection';
import { IconCheck, IconLogout, IconPerson } from './ui/icons';

const isAuthError = (err) => err.code === 'TOKEN_INVALID' || err.code === 'TOKEN_REQUIRED';

// Ayarlar: nickname, tema ve çıkış. Avatar, Başarılarım ve Hesabını kaydet
// backend'de hesap sistemi gelince açılacak, şimdilik "Yakında".
export default function SettingsSheet({ session, onClose, onRenamed, onLogout }) {
  const theme = useTheme();
  const [editing, setEditing] = useState(false);
  const [name, setName] = useState(session.username);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [confirmLogout, setConfirmLogout] = useState(false);

  const trimmed = name.trim();
  const valid = trimmed.length >= 2 && trimmed.length <= 20;

  const startEdit = () => {
    setName(session.username);
    setError(null);
    setEditing(true);
  };

  const saveName = async (e) => {
    e.preventDefault();
    if (!valid || saving) return;
    if (trimmed === session.username) {
      setEditing(false);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      const me = await api.renameMe(session.playerToken, trimmed);
      onRenamed(me.username);
      setEditing(false);
    } catch (err) {
      if (isAuthError(err)) {
        onLogout();
        return;
      }
      setError(err.message);
    } finally {
      setSaving(false);
    }
  };

  return (
    <Sheet title="Ayarlar" onClose={onClose}>
      {/* Profil */}
      <section className="ui-panel p-4 flex flex-col gap-3">
        <div className="flex items-center gap-3">
          <div className="ui-accent-bg w-14 h-14 shrink-0 flex items-center justify-center" style={{ borderRadius: 'var(--chip-radius)' }} aria-hidden="true">
            <IconPerson width={34} height={34} />
          </div>
          <div className="flex-1 min-w-0 flex flex-col">
            <span className="font-bold text-lg truncate">{session.username}</span>
            <span className="ui-muted text-xs">Misafir hesabı</span>
          </div>
          {!editing && (
            <button type="button" onClick={startEdit} className="ui-btn-alt ui-press px-3 h-10 text-sm font-bold">
              Değiştir
            </button>
          )}
        </div>

        {editing && (
          <form onSubmit={saveName} className="flex flex-col gap-2">
            <label htmlFor="nickname" className="text-sm font-bold ui-muted">
              Yeni nickname
            </label>
            <input
              id="nickname"
              autoFocus
              maxLength={20}
              value={name}
              onChange={(e) => setName(e.target.value)}
              className="ui-input select-text px-3 h-12 text-lg font-bold outline-none"
            />
            <p className="ui-muted text-xs">2-20 karakter. Oyunda ve lobide bu görünür, istediğin kadar değiştirebilirsin.</p>
            {error && <p role="alert" className="ui-danger text-sm font-bold">{error}</p>}
            <div className="grid grid-cols-2 gap-3">
              <button type="button" onClick={() => setEditing(false)} className="ui-btn-alt ui-press h-11 font-bold">
                Vazgeç
              </button>
              <button type="submit" disabled={!valid || saving} className="ui-btn-primary ui-press h-11 font-bold">
                {saving ? 'Kaydediliyor...' : 'Kaydet'}
              </button>
            </div>
          </form>
        )}
      </section>

      {/* Yakında gelecekler */}
      <section className="flex flex-col gap-2">
        {[
          ['Avatar seç', 'Hazır figürler arasından'],
          ['Başarılarım', 'Oyun geçmişin ve istatistiklerin'],
          ['Hesabını kaydet', 'E-postayla kaydol, puanların kaybolmasın'],
        ].map(([label, sub]) => (
          <button
            key={label}
            type="button"
            disabled
            className="ui-btn-alt h-14 px-4 flex items-center justify-between text-left opacity-60 cursor-not-allowed"
          >
            <span className="flex flex-col">
              <span className="font-bold">{label}</span>
              <span className="ui-sub text-xs">{sub}</span>
            </span>
            <span className="text-xs font-bold uppercase tracking-wider">Yakında</span>
          </button>
        ))}
      </section>

      <InstallSection />

      {/* Tema */}
      <section className="flex flex-col gap-3" aria-labelledby="theme-title">
        <h3 id="theme-title" className="ui-display text-lg">
          Tema
        </h3>
        {THEMES.map((t) => {
          const selected = t.id === theme.id;
          return (
            // data-theme: her seçenek kendi temasıyla çizilir, seçmeden nasıl görüneceği belli olsun
            <button
              key={t.id}
              type="button"
              data-theme={t.id}
              aria-pressed={selected}
              onClick={() => setTheme(t.id)}
              className="ui-app ui-press min-h-16 px-3 py-2 flex items-center gap-3 text-left"
              style={{
                border: 'var(--panel-border)',
                boxShadow: 'var(--panel-shadow)',
                ...(selected ? { outline: '3px solid var(--ring)', outlineOffset: '3px' } : {}),
              }}
            >
              <span className="flex gap-1" aria-hidden="true">
                <span className="w-3.5 h-8" style={{ background: 'var(--p-bg)' }} />
                <span className="w-3.5 h-8" style={{ background: 'var(--accent)' }} />
                <span className="w-3.5 h-8" style={{ background: 'var(--bg)', border: 'var(--chip-border)' }} />
              </span>
              <span className="flex-1 flex flex-col leading-tight">
                <span className="ui-display text-lg leading-tight">{t.name}</span>
                <span className="ui-muted text-xs">{t.sub}</span>
              </span>
              {selected && (
                <span className="ui-btn-primary w-8 h-8 flex items-center justify-center" style={{ clipPath: 'none', boxShadow: 'none' }}>
                  <IconCheck width={18} height={18} />
                </span>
              )}
            </button>
          );
        })}
      </section>

      {/* Çıkış: misafir hesabına bir daha girilemeyeceği için önce uyar */}
      {confirmLogout ? (
        <section role="alertdialog" aria-labelledby="logout-title" className="ui-panel p-4 flex flex-col gap-3">
          <h3 id="logout-title" className="font-bold">Çıkmak istediğine emin misin?</h3>
          <p className="ui-muted text-sm">
            Misafir hesabındasın. Çıkarsan bu hesaba ve puanlarına bir daha giremezsin. Hesap kaydetme yakında geliyor.
          </p>
          <div className="grid grid-cols-2 gap-3">
            <button type="button" onClick={() => setConfirmLogout(false)} className="ui-btn-alt ui-press h-11 font-bold">
              Vazgeç
            </button>
            <button type="button" onClick={onLogout} className="ui-btn-primary ui-press h-11 font-bold">
              Yine de çık
            </button>
          </div>
        </section>
      ) : (
        <button
          type="button"
          onClick={() => setConfirmLogout(true)}
          className="ui-danger ui-press h-12 flex items-center justify-center gap-2 font-bold"
        >
          <IconLogout width={20} height={20} />
          Çıkış yap
        </button>
      )}
    </Sheet>
  );
}
