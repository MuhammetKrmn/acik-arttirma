import { useState } from 'react';
import { api } from '../../api';
import { accountErrorText, isValidEmail, isValidName, isValidPassword, nameHint, NAME_MAX, PASSWORD_MAX, PASSWORD_MIN } from '../../game/accountRules';
import { FormError, PasswordField, TextField } from './fields';

// Misafir hesabını kaydet: aynı hesap e-posta ve şifreyle kalıcı olur.
// Token, nickname, puanlar ve geçmiş değişmez (POST /api/me/register).
export default function SaveAccountForm({ session, onDone, onCancel, onAuthError }) {
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  const valid = isValidName(name) && isValidEmail(email) && isValidPassword(password);

  const submit = async (e) => {
    e.preventDefault();
    if (!valid || saving) return;
    setSaving(true);
    setError(null);
    try {
      const profile = await api.saveGuestAccount(session.playerToken, { email: email.trim(), password, name });
      onDone(profile);
    } catch (err) {
      if (err.status === 401) {
        onAuthError?.();
        return;
      }
      setError(accountErrorText(err));
      setSaving(false);
    }
  };

  return (
    <form onSubmit={submit} className="flex flex-col gap-3" noValidate>
      <TextField
        id="save-name"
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
        id="save-email"
        label="E-posta"
        type="email"
        inputMode="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        placeholder="ornek@mail.com"
        autoComplete="email"
        autoCapitalize="none"
        spellCheck={false}
      />
      <PasswordField
        id="save-password"
        label="Şifre"
        value={password}
        onChange={(e) => setPassword(e.target.value)}
        autoComplete="new-password"
        maxLength={PASSWORD_MAX}
        hint={`En az ${PASSWORD_MIN} karakter.`}
      />
      <FormError>{error}</FormError>
      <div className="grid grid-cols-2 gap-3">
        <button type="button" onClick={onCancel} className="ui-btn-alt ui-press h-11 font-bold">
          Vazgeç
        </button>
        <button type="submit" disabled={!valid || saving} className="ui-btn-primary ui-press h-11 font-bold">
          {saving ? 'Kaydediliyor…' : 'Hesabı kaydet'}
        </button>
      </div>
    </form>
  );
}
