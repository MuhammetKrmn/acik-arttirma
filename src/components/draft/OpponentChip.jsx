import { BUBBLE_MS } from '../../constants/draft';

// Üstteki rakip kutusu: avatar, isim, bütçe ve kadro sayısı.
// En yüksek teklif ondaysa çerçeve yanar; çekildiyse ya da koptuysa soluk görünür.
export default function OpponentChip({ player, leading, withdrawn, message }) {
  const filled = Object.keys(player.squad).length;
  const faded = withdrawn || !player.connected;
  let note = `${player.budget}M € · ${filled}/11`;
  if (!player.connected) note = 'Bağlantısı koptu';
  else if (withdrawn) note = 'Çekildi';

  return (
    <div
      className="ui-panel relative flex items-center gap-2 p-2 min-w-0"
      style={{
        opacity: faded ? 0.55 : 1,
        outline: leading ? '3px solid var(--ring)' : undefined,
        outlineOffset: leading ? '2px' : undefined,
      }}
    >
      <span className="ui-accent-bg w-9 h-9 shrink-0 flex items-center justify-center text-xl" style={{ borderRadius: 'var(--chip-radius)' }} aria-hidden="true">
        {player.avatar}
      </span>
      <span className="flex flex-col min-w-0 leading-tight">
        <span className="font-bold text-sm truncate">{player.name}</span>
        <span className="ui-muted text-xs truncate">{leading ? 'En yüksek teklif' : note}</span>
      </span>

      {message && (
        <span
          key={message.id}
          className="ui-bubble absolute -top-3 right-1 px-2 py-1 text-xs font-bold whitespace-nowrap pointer-events-none max-w-[90%] truncate"
          style={{ animation: `chat-bubble ${BUBBLE_MS}ms ease both` }}
        >
          {message.text}
        </span>
      )}
    </div>
  );
}
