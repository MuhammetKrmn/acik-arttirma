import { useState } from 'react';
import { api } from '../../api';
import { AVATAR_GROUPS, AVATARS } from '../../game/avatars';
import { accountErrorText } from '../../game/accountRules';
import Avatar from '../ui/Avatar';
import { IconCheck } from '../ui/icons';

// Avatar seç: 30 figür, gruplar halinde. Dokununca hemen kaydedilir (PATCH /api/me/avatar).
export default function AvatarPicker({ session, onDone, onAuthError }) {
  const [saving, setSaving] = useState(null); // kaydedilen avatarId
  const [error, setError] = useState(null);
  const current = session.avatarId ?? 1;

  const pick = async (id) => {
    if (saving || id === current) return;
    setSaving(id);
    setError(null);
    try {
      onDone(await api.setAvatar(session.playerToken, id));
    } catch (err) {
      if (err.status === 401) {
        onAuthError?.();
        return;
      }
      setError(accountErrorText(err));
    } finally {
      setSaving(null);
    }
  };

  return (
    <div className="flex flex-col gap-4">
      {AVATAR_GROUPS.map((g) => (
        <section key={g.id} className="flex flex-col gap-2" aria-label={g.name}>
          <h4 className="ui-muted text-xs font-bold uppercase tracking-wider m-0">{g.name}</h4>
          <div role="radiogroup" aria-label={g.name} className="grid grid-cols-6 gap-2">
            {AVATARS.filter((a) => a.group === g.id).map((a) => {
              const selected = a.id === current;
              return (
                <button
                  key={a.id}
                  type="button"
                  role="radio"
                  aria-checked={selected}
                  aria-label={a.name}
                  title={a.name}
                  disabled={Boolean(saving)}
                  onClick={() => pick(a.id)}
                  className="ui-press relative aspect-square p-0.5"
                  style={{
                    outline: selected ? '3px solid var(--ring)' : undefined,
                    outlineOffset: '2px',
                    borderRadius: '24%',
                    opacity: saving && saving !== a.id ? 0.5 : 1,
                  }}
                >
                  <Avatar id={a.id} size="100%" />
                  {selected && (
                    <span className="ui-btn-primary absolute -right-1 -bottom-1 w-6 h-6 flex items-center justify-center rounded-full" style={{ clipPath: 'none', boxShadow: 'none' }}>
                      <IconCheck width={14} height={14} />
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        </section>
      ))}
      {error && (
        <p role="alert" className="ui-danger text-sm font-bold m-0">
          {error}
        </p>
      )}
    </div>
  );
}
