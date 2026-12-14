import { useEffect, useRef, useState } from 'react';
import useCountdown from '../../hooks/useCountdown';
import { BUDGET_CARD_S } from '../../constants/draft';
import { signedMoney } from '../../game/labels';
import Avatar from '../ui/Avatar';

// Bütçe kartı turu (docs/olay-sozlesmesi.md bölüm 14). Tur açıkken ihale yok, arena yerine bu ekran görünür.
// Önce 3 kapalı karttan biri seçilir (seç + onayla), sunucu budget_card_picked gönderince kart açılır.
// Kartın değeri ve bütçe sadece sunucudan gelir; butona basınca ekranda hiçbir değer değişmez.

const KIND = {
  gain: { label: 'KÂR', title: 'Kâr kartını açtın!', color: 'var(--gain)' },
  loss: { label: 'ZARAR', title: 'Zarar kartı çıktı', color: 'var(--loss)' },
  zero: { label: 'BOŞ', title: 'Boş kart, bütçen değişmedi', color: 'var(--muted)' },
};
const kindOf = (value) => (value > 0 ? KIND.gain : value < 0 ? KIND.loss : KIND.zero);

// Kapalı kartların yelpaze dizilişi: sol, orta, sağ
const FAN = [
  { left: '0%', top: 44, rotate: -14 },
  { left: '50%', top: 14, rotate: 0, center: true },
  { left: '100%', top: 44, rotate: 14 },
];

function Timer({ secondsLeft }) {
  const ratio = secondsLeft !== null ? Math.min(1, secondsLeft / BUDGET_CARD_S) : 0;
  const danger = secondsLeft !== null && secondsLeft <= 3;
  return (
    <div
      role="timer"
      aria-label={`${secondsLeft ?? 0} saniye kaldı`}
      className="w-[4.5rem] h-[4.5rem] rounded-full flex items-center justify-center shrink-0"
      style={{
        background: `conic-gradient(${danger ? 'var(--danger)' : 'var(--accent)'} 0 ${ratio * 100}%, color-mix(in srgb, var(--fg) 15%, transparent) ${ratio * 100}% 100%)`,
      }}
    >
      <span
        className={`w-14 h-14 rounded-full flex flex-col items-center justify-center leading-none ${danger ? 'animate-pulse' : ''}`}
        style={{ background: 'var(--bg)', color: danger ? 'var(--danger)' : 'var(--fg)' }}
      >
        <span className="ui-display text-2xl" style={{ fontStyle: 'normal' }}>
          {secondsLeft ?? '–'}
        </span>
        <span className="text-[10px] font-bold">SANİYE</span>
      </span>
    </div>
  );
}

function CardBack({ index, pos, selected, disabled, onSelect }) {
  return (
    <button
      type="button"
      aria-label={`${index + 1}. kart`}
      aria-pressed={selected}
      disabled={disabled}
      onClick={onSelect}
      className="absolute w-28 h-40 flex items-center justify-center ui-press"
      style={{
        left: pos.left,
        top: pos.top,
        transform: `translateX(-${pos.center ? 50 : pos.left === '0%' ? 0 : 100}%) rotate(${pos.rotate}deg) ${selected ? 'translateY(-8px) scale(1.05)' : ''}`,
        transition: 'transform 0.18s ease, box-shadow 0.18s ease',
        zIndex: selected ? 3 : pos.center ? 2 : 1,
        backgroundColor: 'var(--back-bg)',
        backgroundImage: 'var(--back-image)',
        backgroundSize: '14px 14px',
        border: 'var(--back-border)',
        boxShadow: selected ? '0 0 0 4px var(--ring), 0 18px 30px rgba(0,0,0,0.35)' : 'var(--panel-shadow)',
      }}
    >
      <span className="ui-display text-6xl" style={{ color: 'var(--back-mark)', fontStyle: 'normal' }} aria-hidden="true">
        ?
      </span>
    </button>
  );
}

function CardFace({ value, mine }) {
  const kind = kindOf(value);
  return (
    <div
      className={`animate-card-flip flex flex-col items-center justify-center box-border ${mine ? 'w-[8.75rem] h-52 gap-2' : 'w-[5.25rem] h-32 gap-1 opacity-60'}`}
      style={{
        background: 'var(--card-bg)',
        border: 'var(--card-border)',
        color: kind.color,
        boxShadow: mine ? '0 0 0 4px var(--ring), 0 18px 30px rgba(0,0,0,0.35)' : undefined,
      }}
    >
      <span className={`${mine ? 'text-xs' : 'text-[10px]'} font-bold tracking-wider`}>{kind.label}</span>
      <span className={`ui-display leading-none ${mine ? 'text-4xl' : 'text-2xl'}`} style={{ fontStyle: 'normal' }}>
        {signedMoney(value)}
      </span>
      {mine && (
        <span className="text-[11px] font-bold" style={{ color: 'var(--card-fg)' }}>
          SENİN KARTIN
        </span>
      )}
    </div>
  );
}

export default function BudgetRoundScreen({ round, me, opponents, onPick }) {
  const [selected, setSelected] = useState(null);
  const [sent, setSent] = useState(false);
  const sentTimer = useRef(null);
  const secondsLeft = useCountdown(round.finished ? null : round.deadlineLocal);

  // Ekrandan çıkınca bekleyen zamanlayıcıyı temizle
  useEffect(() => {
    const timer = sentTimer;
    return () => clearTimeout(timer.current);
  }, []);

  const myPick = round.picks[me.id];
  const range =
    round.minValue != null && round.maxValue != null ? ` Değerler ${signedMoney(round.minValue)} ile ${signedMoney(round.maxValue)} arası.` : '';

  const confirm = () => {
    if (selected === null || sent || myPick) return;
    if (!onPick(selected)) return;
    setSent(true);
    // Cevap gelmezse (ör. hata döndü) 3 sn sonra tekrar seçilebilsin
    clearTimeout(sentTimer.current);
    sentTimer.current = setTimeout(() => setSent(false), 3000);
  };

  const kicker = (
    <span className="ui-kicker text-xs px-2.5 py-1 self-center" style={{ letterSpacing: '1px' }}>
      Bütçe kartı · {round.round}. tur
    </span>
  );

  // Rakiplerin durumu: seçti mi, ne çıktı
  const rivals = (
    <div className="ui-panel flex flex-col gap-2 px-4 py-3">
      <span className="ui-display text-sm uppercase" style={{ fontStyle: 'normal' }}>
        Rakipler
      </span>
      {opponents.map((p) => {
        const pick = round.picks[p.id];
        return (
          <div key={p.id} className="flex items-center justify-between gap-3 text-sm">
            <span className="flex items-center gap-2 min-w-0">
              <Avatar id={p.avatarId} seat={p.seatNumber} size={24} round />
              <span className="truncate">{p.name}</span>
            </span>
            {pick ? (
              <span className="flex items-baseline gap-2 shrink-0">
                <b className="animate-fade-in" style={{ color: kindOf(pick.value).color }}>
                  {signedMoney(pick.value)} €
                </b>
                <span className="ui-muted text-xs">
                  {pick.auto ? 'otomatik · ' : ''}
                  {pick.budget}M €
                </span>
              </span>
            ) : (
              <span className="ui-muted text-xs font-bold shrink-0">Seçiyor…</span>
            )}
          </div>
        );
      })}
    </div>
  );

  if (myPick) {
    const kind = kindOf(myPick.value);
    const before = myPick.budget - myPick.applied;
    return (
      <div className="flex-1 flex flex-col gap-4 animate-fade-in" role="region" aria-label="Bütçe kartı sonucu">
        <div className="flex flex-col items-center gap-1.5 text-center pt-2">
          {kicker}
          <span className="text-base font-bold mt-2" role="status">
            {myPick.auto ? 'Süre doldu, rastgele açıldı · ' : ''}
            {kind.title}
          </span>
          <span className="ui-display text-7xl leading-none" style={{ color: kind.color }}>
            {signedMoney(myPick.value)} €
          </span>
          <span className="ui-muted text-sm">
            Bütçen {before}M € → <b style={{ color: 'var(--fg)' }}>{myPick.budget}M €</b>
          </span>
          {myPick.applied !== myPick.value && <span className="ui-muted text-xs">Bütçe 0'ın altına düşmez, {signedMoney(myPick.applied)} yansıdı.</span>}
        </div>

        <div className="flex-1 min-h-[14rem] flex items-center justify-center gap-3">
          {myPick.cards.map((v, i) => (
            <CardFace key={i} value={v} mine={i === myPick.cardIndex} />
          ))}
        </div>

        {rivals}
        <p className="ui-muted text-sm text-center m-0" role="status">
          {round.finished ? 'İhale birazdan devam ediyor' : `Diğerleri seçiyor${secondsLeft !== null ? ` · ${secondsLeft} sn` : ''}`}
        </p>
      </div>
    );
  }

  return (
    <div className="flex-1 flex flex-col gap-3 animate-fade-in" role="region" aria-label="Bütçe kartı seçimi">
      <div className="flex flex-col items-center gap-2 text-center pt-1">
        {kicker}
        <h2 className="ui-display text-4xl leading-none m-0 whitespace-nowrap">Bir kart seç</h2>
        <p className="ui-muted text-sm m-0 max-w-xs">Biri kesin kâr, biri kesin zarar, biri sürpriz.{range}</p>
      </div>

      <div className="flex justify-center">
        <Timer secondsLeft={secondsLeft} />
      </div>

      <div className="flex-1 flex flex-col items-center justify-end gap-4">
        <div className="relative w-full max-w-[19rem] h-52">
          {FAN.map((pos, i) => (
            <CardBack key={i} index={i} pos={pos} selected={selected === i} disabled={sent || round.finished} onSelect={() => setSelected(i)} />
          ))}
        </div>
        <button
          type="button"
          onClick={confirm}
          disabled={selected === null || sent || round.finished}
          className="ui-btn-primary ui-press ui-display w-48 h-14 text-2xl"
        >
          {sent ? 'Açılıyor…' : selected === null ? 'Kart seç' : 'Seç'}
        </button>
      </div>

      <div className="ui-panel flex items-center justify-between gap-3 px-4 py-2.5">
        <span className="ui-muted text-xs max-w-[11rem]">Süre dolarsa rastgele bir kart açılır.</span>
        <span className="flex flex-col items-end leading-tight">
          <span className="ui-muted text-xs">Bütçen</span>
          <span className="ui-display text-2xl" style={{ fontStyle: 'normal' }}>
            {me.budget}M €
          </span>
        </span>
      </div>
      {rivals}
    </div>
  );
}
