import { useState } from 'react';
import { IconEye, IconEyeOff } from '../ui/icons';

// Hesap formlarının ortak kutuları. Etiket üstte, ipucu ya da hata altta.
export function TextField({ id, label, hint, error, className = '', ...inputProps }) {
  const hintId = `${id}-hint`;
  return (
    <div className={`flex flex-col gap-1.5 ${className}`}>
      <label htmlFor={id} className="text-sm font-bold">
        {label}
      </label>
      <input
        id={id}
        aria-invalid={Boolean(error) || undefined}
        aria-describedby={hint || error ? hintId : undefined}
        className="ui-input select-text h-12 px-3 text-base font-bold outline-none"
        {...inputProps}
      />
      {(error || hint) && (
        <p id={hintId} className={`text-xs m-0 ${error ? 'ui-danger font-bold' : 'ui-muted'}`}>
          {error || hint}
        </p>
      )}
    </div>
  );
}

// Şifre kutusu: göz butonu ile yazılanı göster / gizle.
export function PasswordField({ id, label, hint, error, ...inputProps }) {
  const [shown, setShown] = useState(false);
  const hintId = `${id}-hint`;
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-bold">
        {label}
      </label>
      <div className="relative">
        <input
          id={id}
          type={shown ? 'text' : 'password'}
          aria-invalid={Boolean(error) || undefined}
          aria-describedby={hint || error ? hintId : undefined}
          className="ui-input select-text h-12 w-full pl-3 pr-12 text-base font-bold outline-none"
          {...inputProps}
        />
        <button
          type="button"
          onClick={() => setShown((v) => !v)}
          aria-label={shown ? 'Şifreyi gizle' : 'Şifreyi göster'}
          aria-pressed={shown}
          className="absolute right-0 top-0 h-12 w-12 flex items-center justify-center ui-muted"
        >
          {shown ? <IconEyeOff width={20} height={20} /> : <IconEye width={20} height={20} />}
        </button>
      </div>
      {(error || hint) && (
        <p id={hintId} className={`text-xs m-0 ${error ? 'ui-danger font-bold' : 'ui-muted'}`}>
          {error || hint}
        </p>
      )}
    </div>
  );
}

export function FormError({ children }) {
  if (!children) return null;
  return (
    <p role="alert" className="ui-danger text-sm font-bold m-0">
      {children}
    </p>
  );
}
