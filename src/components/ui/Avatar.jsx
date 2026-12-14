import { avatarIdOf, avatarUrl } from '../../game/avatars';

// Oyuncu avatarı (public/avatars/N.svg). Resmin köşeleri zaten yuvarlak; round ile daire olur.
// Süs olduğu için ekran okuyucuya gösterilmez (yanında hep isim yazar).
// id yoksa koltuk numarasına (seat) göre farklı bir varsayılan gösterilir.
export default function Avatar({ id, seat, size = 40, round = false, className = '' }) {
  const n = avatarIdOf(id, seat);
  return (
    <img
      src={avatarUrl(n)}
      alt=""
      aria-hidden="true"
      width={size}
      height={size}
      draggable={false}
      className={`shrink-0 select-none ${round ? 'rounded-full' : ''} ${className}`}
      style={{ width: size, height: size }}
    />
  );
}
