// Müzayede. Süreyi sunucu yönetir (son tekliften 10 sn sonra kapanır).
// +1M kaldırıldı (son kararlar, madde 8): sadece +5M ve +10M.
export const BID_STEPS = [5, 10];
export const BID_WINDOW_S = 10; // süre halkası için (sunucudaki ihale süresiyle aynı)

// Sohbet
export const QUICK_REPLIES = [
  'Bu oyuncu benim! 😎',
  'Bu fiyata mı? 😅',
  'Bütçem sağlam 💪',
  'Güzel hamle 👏',
  'Süre daralıyor ⏳',
];
export const BUBBLE_MS = 3500; // konuşma balonunun ekranda kalma süresi

// Rakiplerin rastgele mesaj atması (sadece tasarım denemesi içindi). Gerçek oyunda kapalı.
export const DEMO_BOTS = false;

// Saha dizilişi (yüzde olarak konum, üstte hücum). id'ler backend'in slot adlarıyla aynı.
// Kanatlar forvetin biraz arkasında ve geniş, CM ile CDM aynı hizada, bekler stoperlerin önünde.
export const FORMATION_POSITIONS = [
  { id: 'ST', top: '9%', left: '50%' },
  { id: 'LW', top: '19%', left: '15%' },
  { id: 'RW', top: '19%', left: '85%' },
  { id: 'CAM', top: '34%', left: '50%' },
  { id: 'CM', top: '51%', left: '30%' },
  { id: 'CDM', top: '51%', left: '70%' },
  { id: 'LB', top: '69%', left: '13%' },
  { id: 'RB', top: '69%', left: '87%' },
  { id: 'CB_1', top: '77%', left: '36%' },
  { id: 'CB_2', top: '77%', left: '64%' },
  { id: 'GK', top: '91%', left: '50%' },
];

// Başlangıç bütçesine göre zorluk adı (son kararlar, madde 6)
export function levelName(startingBudget) {
  if (startingBudget >= 1200) return 'Kolay';
  if (startingBudget <= 800) return 'Zor';
  return 'Orta';
}
