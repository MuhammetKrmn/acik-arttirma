import { useRef, useState } from 'react';
import { api } from '../api';
import { THEMES, setTheme, useTheme } from '../theme/themes';
import { accountErrorText, isValidNickname, NICK_MAX } from '../game/accountRules';
import Sheet from './ui/Sheet';
import InstallSection from './InstallSection';
import ChangePasswordForm from './account/ChangePasswordForm';
import SaveAccountForm from './account/SaveAccountForm';
import AvatarPicker from './account/AvatarPicker';
import Avatar from './ui/Avatar';
import { avatarName } from '../game/avatars';
import { IconCheck, IconChevronRight, IconLogout } from './ui/icons';

const isAuthError = (err) => err.status === 401 || err.code === 'TOKEN_INVALID' || err.code === 'TOKEN_REQUIRED';

// Ayarlar: profil (nickname), hesabı kaydet / şifre değiştir, tema ve çıkış.
// Başarılarım ayrı pencerede açılır (onOpenStats). Avatar profil kutusunun içinde seçilir.
// onProfile(profile): sunucudan dönen Profile ile oturumu günceller.
export default function SettingsSheet({ session, onClose, onProfile, onLogout, onOpenStats }) {
  const theme = useTheme();
  const guest = session.guest !== false;
  // Açık olan form: 'nickname' | 'avatar' | 'save' | 'password' | null
  const [open, setOpen] = useState(null);
  const [nick, setNick] = useState(session.username);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);
  const [done, setDone] = useState(null); // başarı yazısı
  const [confirmLogout, setConfirmLogout] = useState(false);
  const profileRef = useRef(null);

  const trimmed = nick.trim();

  const openForm = (id) => {
    setError(null);
    setDone(null);
    setConfirmLogout(false);
    if (id === 'nickname') setNick(session.username);
    setOpen(id);
  };

  const finish = (profile, text) => {
    onProfile(profile);
    setOpen(null);
    setDone(text);
  };

  const saveNickname = async (e) => {
    e.preventDefault();
    if (!isValidNickname(nick) || saving) return;
    if (trimmed === session.username) {
      setOpen(null);
      return;
    }
    setSaving(true);
    setError(null);
    try {
      finish(await api.setNickname(session.playerToken, trimmed), null);
    } catch (err) {
      if (isAuthError(err)) {
        onLogout();
        return;
      }
      setError(accountErrorText(err));
    } finally {
      setSaving(false);
    }
  };

  return (
    <Sheet title="Ayarlar" onClose={onClose}>
      {/* Profil */}
      <section ref={profileRef} className="ui-panel p-4 flex flex-col gap-3 scroll-mt-4">
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => openForm(open === 'avatar' ? null : 'avatar')}
            aria-label={`Avatarını değiştir (şu an ${avatarName(session.avatarId ?? 1)})`}
            aria-expanded={open === 'avatar'}
            className="ui-press shrink-0"
          >
            <Avatar id={session.avatarId} size={56} />
          </button>
          <div className="flex-1 min-w-0 flex flex-col">
            <span className="font-bold text-lg truncate">{session.username}</span>
            <span className="ui-muted text-xs truncate">
              {/* Misafirin otomatik ismi (m + 8 rakam) gösterilmez, kayıtlıda @isim · e-posta */}
              {guest ? 'Misafir hesabı' : `${session.name ? `@${session.name} · ` : ''}${session.email || 'Kayıtlı hesap'}`}
            </span>
          </div>
          {open !== 'nickname' && (
            <button type="button" onClick={() => openForm('nickname')} className="ui-btn-alt ui-press px-3 h-10 text-sm font-bold">
              Değiştir
            </button>
          )}
        </div>

        {open === 'nickname' && (
          <form onSubmit={saveNickname} className="flex flex-col gap-2">
            <label htmlFor="nickname" className="text-sm font-bold ui-muted">
              Yeni nickname
            </label>
            <input
              id="nickname"
              autoFocus
              maxLength={NICK_MAX}
              value={nick}
              onChange={(e) => setNick(e.target.value)}
              className="ui-input select-text px-3 h-12 text-lg font-bold outline-none"
            />
            <p className="ui-muted text-xs">2-20 karakter. Oyunda ve lobide bu görünür, istediğin kadar değiştirebilirsin.</p>
            {error && <p role="alert" className="ui-danger text-sm font-bold">{error}</p>}
            <div className="grid grid-cols-2 gap-3">
              <button type="button" onClick={() => setOpen(null)} className="ui-btn-alt ui-press h-11 font-bold">
                Vazgeç
              </button>
              <button type="submit" disabled={!isValidNickname(nick) || saving} className="ui-btn-primary ui-press h-11 font-bold">
                {saving ? 'Kaydediliyor...' : 'Kaydet'}
              </button>
            </div>
          </form>
        )}

        {open === 'avatar' && <AvatarPicker session={session} onDone={(p) => onProfile(p)} onAuthError={onLogout} />}

        {done && (
          <p role="status" className="text-sm font-bold m-0 flex items-center gap-2" style={{ color: 'var(--ok)' }}>
            <IconCheck width={18} height={18} />
            {done}
          </p>
        )}
      </section>

      {/* Hesap: misafirse kaydet, kayıtlıysa şifre değiştir */}
      {guest ? (
        <section className="ui-panel p-4 flex flex-col gap-3" aria-labelledby="save-title">
          <div className="flex flex-col gap-1">
            <h3 id="save-title" className="ui-display text-lg m-0">
              Hesabını kaydet
            </h3>
            <p className="ui-muted text-sm m-0">
              E-posta ve şifre ekle: puanların ve geçmişin kaybolmaz, başka bir cihazdan da girebilirsin. Nickname'in aynı kalır.
            </p>
          </div>
          {open === 'save' ? (
            <SaveAccountForm
              session={session}
              onDone={(p) => finish(p, 'Hesabın kaydedildi. Artık e-postan ve şifrenle girebilirsin.')}
              onCancel={() => setOpen(null)}
              onAuthError={onLogout}
            />
          ) : (
            <button type="button" onClick={() => openForm('save')} className="ui-btn-primary ui-press h-12 font-bold">
              Hesabımı kaydet
            </button>
          )}
        </section>
      ) : open === 'password' ? (
        <section className="ui-panel p-4 flex flex-col gap-3" aria-labelledby="pw-title">
          <h3 id="pw-title" className="ui-display text-lg m-0">
            Şifreyi değiştir
          </h3>
          <ChangePasswordForm
            session={session}
            onDone={(p) => finish(p, 'Şifren değiştirildi.')}
            onCancel={() => setOpen(null)}
            onAuthError={onLogout}
          />
        </section>
      ) : (
        <button type="button" onClick={() => openForm('password')} className="ui-btn-alt ui-press h-14 px-4 flex items-center justify-between text-left">
          <span className="flex flex-col">
            <span className="font-bold">Şifreyi değiştir</span>
            <span className="ui-sub text-xs">{session.email}</span>
          </span>
          <IconChevronRight width={20} height={20} />
        </button>
      )}

      <section className="flex flex-col gap-2">
        <button type="button" onClick={onOpenStats} className="ui-btn-alt ui-press h-14 px-4 flex items-center justify-between text-left">
          <span className="flex flex-col">
            <span className="font-bold">Başarılarım</span>
            <span className="ui-sub text-xs">Oyun geçmişin ve istatistiklerin</span>
          </span>
          <IconChevronRight width={20} height={20} />
        </button>
        <button
          type="button"
          onClick={() => {
            openForm('avatar');
            // Seçici profil kutusunda açılır: oraya kaydır
            profileRef.current?.scrollIntoView({ behavior: 'smooth', block: 'start' });
          }}
          aria-expanded={open === 'avatar'}
          className="ui-btn-alt ui-press h-14 px-4 flex items-center justify-between text-left"
        >
          <span className="flex flex-col">
            <span className="font-bold">Avatar seç</span>
            <span className="ui-sub text-xs">30 figür: futbolcular, maskotlar, objeler</span>
          </span>
          <IconChevronRight width={20} height={20} />
        </button>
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

      {/* Çıkış: misafir hesabına bir daha girilemeyeceği için önce uyar ve kaydetmeyi öner */}
      {confirmLogout ? (
        <section role="alertdialog" aria-labelledby="logout-title" className="ui-panel p-4 flex flex-col gap-3">
          <h3 id="logout-title" className="font-bold">Çıkmak istediğine emin misin?</h3>
          <p className="ui-muted text-sm">
            {guest
              ? 'Misafir hesabındasın. Çıkarsan bu hesaba ve puanlarına bir daha giremezsin. Önce hesabını kaydet.'
              : 'Tekrar girmek için e-postan ve şifren gerekecek.'}
          </p>
          <div className="grid grid-cols-2 gap-3">
            {guest ? (
              <button type="button" onClick={() => openForm('save')} className="ui-btn-primary ui-press h-11 font-bold">
                Hesabımı kaydet
              </button>
            ) : (
              <button type="button" onClick={() => setConfirmLogout(false)} className="ui-btn-alt ui-press h-11 font-bold">
                Vazgeç
              </button>
            )}
            <button type="button" onClick={onLogout} className={`${guest ? 'ui-btn-alt' : 'ui-btn-primary'} ui-press h-11 font-bold`}>
              {guest ? 'Yine de çık' : 'Çıkış yap'}
            </button>
          </div>
          {guest && (
            <button type="button" onClick={() => setConfirmLogout(false)} className="ui-muted text-sm font-bold underline self-center">
              Vazgeç
            </button>
          )}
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
