// Liderlik tablosunun bir satırı: sıra, isim (benzersiz isim, nickname değil), oyun / birincilik, puan.
// İlk üç sıra madalya rengiyle, senin satırın vurguyla çizilir.
import Avatar from '../ui/Avatar';
const MEDAL = { 1: 'var(--gold)', 2: 'var(--muted)', 3: 'var(--accent)' };

export default function LeaderRow({ entry, mine = false, compact = false }) {
  return (
    <li
      className={`flex items-center gap-3 ${compact ? 'py-1.5' : 'py-2 px-2'} ${mine ? 'ui-chat-me px-2' : 'ui-row-line'}`}
      aria-current={mine ? 'true' : undefined}
    >
      <span
        className="ui-display w-8 shrink-0 text-center text-xl leading-none"
        style={{ fontStyle: 'normal', color: mine ? undefined : MEDAL[entry.rank] }}
      >
        {entry.rank}
      </span>
      <Avatar id={entry.avatarId} size={compact ? 26 : 34} round />
      <span className="flex-1 min-w-0 flex flex-col leading-tight">
        <span className="font-bold truncate">
          {entry.name}
          {mine ? ' (sen)' : ''}
        </span>
        {!compact && (
          <span className={`text-xs ${mine ? '' : 'ui-muted'}`}>
            {entry.games} oyun · {entry.wins} birincilik
          </span>
        )}
      </span>
      <span className="ui-display text-xl leading-none shrink-0" style={{ fontStyle: 'normal' }}>
        {entry.points}
        <span className="text-xs font-bold"> P</span>
      </span>
    </li>
  );
}
