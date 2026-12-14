import { useState } from 'react';
import { api } from '../api';
import { useTheme } from '../theme/themes';
import RoomCard from './RoomCard';
import SettingsSheet from './SettingsSheet';
import { IconArrowRight, IconMenu, IconPerson, IconTrophy } from './ui/icons';

const isAuthError = (err) => err.code === 'TOKEN_INVALID' || err.code === 'TOKEN_REQUIRED';

// Ana menü: sol üstte liderlik, sağ üstte profil ve ayarlar, ortada üç mod.
// Yerleşim her temada aynı, görünümü tema belirler (index.css, src/theme/themes.js).
export default function MainMenu({ session, notice, onDismissNotice, onJoined, onLogout, onProfile }) {
  const theme = useTheme();
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const [roomMode, setRoomMode] = useState(null); // null | 'create' | 'join'
  const [settingsOpen, setSettingsOpen] = useState(false);

  // Rekabetçi Mod: açık bir odaya sokar, yoksa yeni oda kurar.
  const play = async () => {
    if (loading) return;
    setLoading(true);
    setError(null);
    try {
      const room = await api.quickJoin(session.playerToken);
      onJoined(room);
    } catch (err) {
      // Veritabanı sıfırlandıysa eski token geçersiz olur: yeniden giriş gerekir.
      if (isAuthError(err)) {
        onLogout();
        return;
      }
      setError(err.code === 'RATE_LIMITED' ? 'Çok sık denedin. Biraz bekleyip tekrar dene.' : err.message);
      setLoading(false);
    }
  };

  return (
    <div className="ui-app min-h-dvh flex flex-col relative overflow-x-hidden animate-fade-in">
      <header className="flex items-center justify-between gap-3 px-4 sm:px-10 pt-[max(1rem,env(safe-area-inset-top))] pb-4">
        {/* Liderlik tablosu backend'de sezon sistemi gelince açılacak */}
        <button
          type="button"
          disabled
          title="Liderlik tablosu yakında"
          className="ui-chip ui-display h-11 px-4 flex items-center gap-2 text-sm sm:text-base opacity-70 cursor-not-allowed"
          style={{ fontStyle: 'normal' }}
        >
          <IconTrophy width={20} height={20} />
          Liderlik
          <span className="text-[10px] tracking-wider opacity-80">· Yakında</span>
        </button>

        <div className="flex items-center gap-2 sm:gap-3 min-w-0">
          <div className="hidden sm:flex items-center gap-2 min-w-0">
            <div className="ui-accent-bg w-10 h-10 shrink-0 flex items-center justify-center" style={{ borderRadius: 'var(--chip-radius)' }}>
              <IconPerson width={26} height={26} />
            </div>
            <span className="font-bold truncate max-w-[12rem]">{session.username}</span>
          </div>
          <button
            type="button"
            onClick={() => setSettingsOpen(true)}
            aria-label="Ayarlar"
            className="ui-chip ui-press w-11 h-11 shrink-0 flex items-center justify-center"
          >
            <IconMenu />
          </button>
        </div>
      </header>

      {notice && (
        <div role="status" className="mx-4 sm:mx-10 mb-2 ui-panel px-4 py-3 flex items-center justify-between gap-3 font-bold text-sm">
          <span>{notice}</span>
          <button type="button" onClick={onDismissNotice} aria-label="Bildirimi kapat" className="ui-chip ui-press w-9 h-9 shrink-0 flex items-center justify-center">
            ✕
          </button>
        </div>
      )}

      <main className="flex-1 w-full max-w-6xl mx-auto flex flex-col lg:flex-row lg:items-center gap-10 lg:gap-14 px-4 sm:px-10 pt-4 pb-[max(2.5rem,env(safe-area-inset-bottom))]">
        <section className="flex-1 min-w-0 flex flex-col gap-7">
          <div className="flex flex-col items-start gap-4">
            <span className="ui-kicker text-xs sm:text-sm px-3 py-1">{theme.kicker}</span>
            <h1 className="ui-hero m-0">
              Açık
              <br />
              <span className="ui-hero-accent">Arttırma</span>
            </h1>
            <p className="ui-muted text-base sm:text-lg max-w-md leading-relaxed mt-2">{theme.tagline}</p>
          </div>

          <div className="flex flex-col gap-3 sm:gap-4 w-full max-w-xl">
            <button
              type="button"
              onClick={play}
              disabled={loading}
              className="ui-btn-primary ui-press w-full flex items-center justify-between gap-4 px-5 sm:px-6 py-4 sm:py-5 text-left"
            >
              <span className="flex flex-col gap-1">
                <span className="ui-display text-3xl sm:text-4xl leading-none">{loading ? 'Oda aranıyor…' : 'Rekabetçi Mod'}</span>
                <span className="text-sm font-medium">Rastgele konsept ve zorluk · puan kazandırır</span>
              </span>
              <IconArrowRight width={34} height={34} className="shrink-0" />
            </button>

            {error && (
              <p role="alert" className="ui-panel ui-danger px-4 py-2 text-sm font-bold">
                {error}
              </p>
            )}

            <div className="grid grid-cols-2 gap-3 sm:gap-4">
              <button
                type="button"
                onClick={() => setRoomMode('create')}
                className="ui-btn-secondary ui-press flex flex-col items-start gap-1 px-4 py-3 sm:py-4 text-left"
              >
                <span className="ui-display text-xl sm:text-2xl leading-none" style={{ fontStyle: 'normal' }}>Oda Kur</span>
                <span className="ui-sub text-xs sm:text-sm">Arkadaşlarınla oyna</span>
              </button>
              <button
                type="button"
                onClick={() => setRoomMode('join')}
                className="ui-btn-alt ui-press flex flex-col items-start gap-1 px-4 py-3 sm:py-4 text-left"
              >
                <span className="ui-display text-xl sm:text-2xl leading-none" style={{ fontStyle: 'normal' }}>Odaya Katıl</span>
                <span className="ui-sub text-xs sm:text-sm">6 haneli kodla</span>
              </button>
            </div>
          </div>
        </section>

        <aside className="ui-panel w-full lg:w-[360px] shrink-0 p-5 flex flex-col gap-3">
          <div className="flex items-baseline justify-between gap-3">
            <h2 className="ui-display text-xl" style={{ fontStyle: 'normal' }}>Sezon tablosu</h2>
            <span className="ui-muted text-xs font-bold uppercase tracking-wider">Yakında</span>
          </div>
          <p className="ui-muted text-sm leading-relaxed">
            Rekabetçi Mod oyunları puan kazandıracak. Her sezon 45 gün sürecek, en iyiler burada görünecek.
          </p>
          <div className="flex gap-3">
            <div className="flex-1 ui-row-line pb-2 flex flex-col">
              <span className="ui-display text-3xl leading-none" style={{ color: 'var(--gold)' }}>+30</span>
              <span className="ui-muted text-xs">Birinciye</span>
            </div>
            <div className="flex-1 ui-row-line pb-2 flex flex-col">
              <span className="ui-display text-3xl leading-none">+10</span>
              <span className="ui-muted text-xs">İkinciye</span>
            </div>
          </div>
        </aside>
      </main>

      {roomMode && (
        <RoomCard
          key={roomMode}
          session={session}
          mode={roomMode}
          onClose={() => setRoomMode(null)}
          onJoined={onJoined}
          onLogout={onLogout}
        />
      )}

      {settingsOpen && (
        <SettingsSheet
          session={session}
          onClose={() => setSettingsOpen(false)}
          onProfile={onProfile}
          onLogout={onLogout}
        />
      )}
    </div>
  );
}
