import { useState } from 'react';
import { api } from '../api';
import { useTheme } from '../theme/themes';
import { accountErrorText, isValidEmail, isValidName, isValidNickname, isValidPassword, nameHint, NAME_MAX, NICK_MAX, PASSWORD_MAX, PASSWORD_MIN } from '../game/accountRules';
import { FormError, PasswordField, TextField } from './account/fields';

const TABS = [
  { id: 'guest', label: 'Misafir' },
  { id: 'login', label: 'Giriş yap' },
  { id: 'register', label: 'Kayıt ol' },
];

// Uygulama açılınca ilk ekran: misafir girişi, e-postayla giriş ya da kayıt.
// Üçü de aynı cevabı (AuthResponse) döner, onLoggedIn ona göre oturumu kurar.
export default function LoginScreen({ onLoggedIn }) {
  const theme = useTheme();
  const [tab, setTab] = useState('guest');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);

  // Sekmeler arasında ortak kutular: e-posta ve şifre girişten kayda geçince kaybolmasın.
  const [nickname, setNickname] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [name, setName] = useState('');

  const switchTab = (id) => {
    setTab(id);
    setError(null);
  };

  const run = async (call) => {
    if (loading) return;
    setLoading(true);
    setError(null);
    try {
      onLoggedIn(await call());
    } catch (err) {
      setError(accountErrorText(err));
      setLoading(false);
    }
  };

  const valid = {
    guest: isValidNickname(nickname),
    login: isValidEmail(email) && password.length > 0,
    register: isValidName(name) && isValidEmail(email) && isValidPassword(password) && (!nickname.trim() || isValidNickname(nickname)),
  }[tab];

  const submit = (e) => {
    e.preventDefault();
    if (!valid) return;
    if (tab === 'guest') run(() => api.guestLogin(nickname.trim()));
    else if (tab === 'login') run(() => api.login(email.trim(), password));
    else run(() => api.register({ email: email.trim(), password, name, nickname: nickname.trim() }));
  };

  const buttonText = {
    guest: loading ? 'Giriliyor…' : 'Misafir olarak gir',
    login: loading ? 'Giriliyor…' : 'Giriş yap',
    register: loading ? 'Kaydediliyor…' : 'Kayıt ol',
  }[tab];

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

        <div className="ui-panel flex flex-col gap-4 p-5">
          <div role="tablist" aria-label="Giriş türü" className="grid grid-cols-3 gap-2">
            {TABS.map((t) => (
              <button
                key={t.id}
                type="button"
                role="tab"
                id={`tab-${t.id}`}
                aria-selected={tab === t.id}
                aria-controls="login-form"
                onClick={() => switchTab(t.id)}
                className={`${tab === t.id ? 'ui-btn-primary' : 'ui-btn-alt'} ui-press h-11 px-1 text-sm font-bold`}
                style={{ clipPath: 'none' }}
              >
                {t.label}
              </button>
            ))}
          </div>

          <form id="login-form" role="tabpanel" aria-labelledby={`tab-${tab}`} onSubmit={submit} className="flex flex-col gap-4" noValidate>
            {tab === 'guest' && (
              <TextField
                id="nickname"
                label="Nickname"
                autoFocus
                maxLength={NICK_MAX}
                value={nickname}
                onChange={(e) => setNickname(e.target.value)}
                placeholder="ör. Kursat"
                autoComplete="nickname"
                hint="2-20 karakter. Hesap gerekmez. Puanların kaybolmasın istersen sonra Ayarlar'dan hesabını kaydedebilirsin."
              />
            )}

            {tab === 'register' && (
              <>
                <TextField
                  id="name"
                  label="İsim"
                  autoFocus
                  maxLength={NAME_MAX}
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  placeholder="ör. kursat_10"
                  autoComplete="username"
                  autoCapitalize="none"
                  spellCheck={false}
                  error={nameHint(name)}
                  hint="Liderlik tablosunda görünür, başkası alamaz. Sonradan değiştirilemez."
                />
                <TextField
                  id="nickname"
                  label="Nickname (isteğe bağlı)"
                  maxLength={NICK_MAX}
                  value={nickname}
                  onChange={(e) => setNickname(e.target.value)}
                  placeholder="ör. Kursat"
                  autoComplete="nickname"
                  hint="Oyunda görünen ad, istediğin zaman değişir. Boş bırakırsan isim kullanılır."
                />
              </>
            )}

            {tab !== 'guest' && (
              <>
                <TextField
                  id="email"
                  label="E-posta"
                  type="email"
                  inputMode="email"
                  autoFocus={tab === 'login'}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="ornek@mail.com"
                  autoComplete="email"
                  autoCapitalize="none"
                  spellCheck={false}
                />
                <PasswordField
                  id="password"
                  label="Şifre"
                  maxLength={PASSWORD_MAX}
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete={tab === 'login' ? 'current-password' : 'new-password'}
                  hint={tab === 'register' ? `En az ${PASSWORD_MIN} karakter.` : null}
                />
              </>
            )}

            <FormError>{error}</FormError>

            <button type="submit" disabled={!valid || loading} className="ui-btn-primary ui-press ui-display h-14 text-xl sm:text-2xl">
              {buttonText}
            </button>

            {tab === 'login' && (
              <p className="ui-muted text-xs m-0">
                Şifreni unuttuysan oyunun yöneticisine isminle yaz, sana geçici bir şifre versin. Onunla girince yeni şifreni belirlersin.
              </p>
            )}
          </form>
        </div>
      </div>
    </div>
  );
}
