import { useState } from 'react';
import { api } from '../../api';
import { accountErrorText, isValidPassword, PASSWORD_MAX, PASSWORD_MIN } from '../../game/accountRules';
import { FormError, PasswordField } from './fields';

// Şifre değiştir. Ayarlar'da ve şifresi sıfırlanan hesabın zorunlu ekranında kullanılır
// (orada "mevcut şifre" = yöneticinin verdiği geçici şifre).
export default function ChangePasswordForm({ session, currentLabel = 'Mevcut şifre', submitText = 'Şifreyi değiştir', onDone, onCancel, onAuthError }) {
  const [current, setCurrent] = useState('');
  const [next, setNext] = useState('');
  const [again, setAgain] = useState('');
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState(null);

  const mismatch = again.length > 0 && again !== next;
  const valid = current.length > 0 && isValidPassword(next) && again === next;

  const submit = async (e) => {
    e.preventDefault();
    if (!valid || saving) return;
    setSaving(true);
    setError(null);
    try {
      const profile = await api.changePassword(session.playerToken, current, next);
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
      <PasswordField id="pw-current" label={currentLabel} autoFocus value={current} onChange={(e) => setCurrent(e.target.value)} autoComplete="current-password" maxLength={PASSWORD_MAX} />
      <PasswordField
        id="pw-new"
        label="Yeni şifre"
        value={next}
        onChange={(e) => setNext(e.target.value)}
        autoComplete="new-password"
        maxLength={PASSWORD_MAX}
        hint={`En az ${PASSWORD_MIN} karakter.`}
      />
      <PasswordField
        id="pw-again"
        label="Yeni şifre (tekrar)"
        value={again}
        onChange={(e) => setAgain(e.target.value)}
        autoComplete="new-password"
        maxLength={PASSWORD_MAX}
        error={mismatch ? 'Şifreler aynı değil.' : null}
      />
      <FormError>{error}</FormError>
      <div className={onCancel ? 'grid grid-cols-2 gap-3' : 'flex'}>
        {onCancel && (
          <button type="button" onClick={onCancel} className="ui-btn-alt ui-press h-11 font-bold">
            Vazgeç
          </button>
        )}
        <button type="submit" disabled={!valid || saving} className="ui-btn-primary ui-press h-11 font-bold flex-1">
          {saving ? 'Kaydediliyor…' : submitText}
        </button>
      </div>
    </form>
  );
}
