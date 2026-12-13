import { useState } from 'react';
import { api } from '../api';
import { useTheme } from '../theme/themes';

// Uygulama açılınca ilk ekran: misafir girişi. E-postayla kayıt backend'de hesap sistemi gelince eklenecek.
export default function LoginScreen({ onLoggedIn }) {
  const theme = useTheme();
  const [username, setUsername] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  const trimmed = username.trim();
  const valid = trimmed.length >= 2 && trimmed.length <= 20;

  const submit = async (e) => {
    e.preventDefault();
    if (!valid || loading) return;
    setLoading(true);
    setError(null);
    try {
      const data = await api.guestLogin(trimmed);
      onLoggedIn({ userId: data.userId, username: data.username, playerToken: data.playerToken });
    } catch (err) {
      setError(err.code === 'RATE_LIMITED' ? 'Çok sık denedin. Bir dakika bekleyip tekrar dene.' : err.message);
      setLoading(false);
    }
  };

  return (
    <div className="ui-app min-h-dvh flex items-center justify-center animate-fade-in">
      <div className="w-full max-w-md flex flex-col gap-8 px-4 py-[max(2rem,env(safe-area-inset-top))]">
        <div className="flex flex-col items-start gap-4">
          <span className="ui-kicker text-xs px-3 py-1">{theme.kicker}</span>
          <h1 className="ui-hero m-0">
            Açık
            <br />
            <span className="ui-hero-accent">Arttırma</span>
          </h1>
          <p className="ui-muted text-base leading-relaxed mt-2">3 oyuncu · tek bütçe · 22 ihale · 11 kişilik kadro</p>
        </div>

        <form onSubmit={submit} className="ui-panel flex flex-col gap-4 p-5">
          <div className="flex flex-col gap-2">
            <label htmlFor="username" className="font-bold">
              Nickname
            </label>
            <input
              id="username"
              autoFocus
              maxLength={20}
              value={username}
              onChange={(e) => setUsername(e.target.value)}
              placeholder="ör. Kursat"
              autoComplete="nickname"
              className="ui-input select-text h-14 px-4 text-lg font-bold outline-none"
            />
            <p className="ui-muted text-xs">2-20 karakter. Hesap gerekmez, misafir olarak girersin. E-postayla kayıt yakında.</p>
          </div>

          {error && (
            <p role="alert" className="ui-danger text-sm font-bold">
              {error}
            </p>
          )}

          <button type="submit" disabled={!valid || loading} className="ui-btn-primary ui-press ui-display h-14 text-xl sm:text-2xl">
            {loading ? 'Giriliyor…' : 'Misafir olarak gir'}
          </button>
        </form>
      </div>
    </div>
  );
}
