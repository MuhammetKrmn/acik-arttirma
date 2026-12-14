// Oda Kur kataloğu (son karar). Ekranda bu türler ve altlarındaki konseptler, bu sırayla görünür.
// Tür id'leri backend'in concepts.category değerleriyle aynı (NATIONAL, CONTINENT, DERBY, LEAGUE, OTHER, WORLD_CUP).
// Her konsept, veritabanındaki konsepte adıyla eşlenir (match: adın hepsini içermesi gereken parçalar).
// Veritabanında karşılığı olmayan konsept "Yakında" olarak görünür, seçilemez.
// Katalogda olmayan veritabanı konseptleri kendi türlerinin (category) sonunda görünür (OTHER hariç).

const MAN_UTD = /manchester united|man united|man utd/;

export const CONCEPT_CATALOG = [
  {
    id: 'NATIONAL',
    name: 'Milli Takım',
    concepts: [
      { name: 'Türkiye', match: [/türkiye/] },
      { name: 'Fransa', match: [/fransa/] },
    ],
  },
  {
    id: 'CONTINENT',
    name: 'Kıta',
    concepts: [
      { name: 'Avrupa', match: [/avrupa/] },
      { name: 'Amerika', match: [/amerika/] },
    ],
  },
  {
    id: 'DERBY',
    name: 'Derbi',
    concepts: [
      { name: 'GS – FB', match: [/\bgs\b|galatasaray/, /\bfb\b|fenerbahçe/] },
      { name: 'Barcelona – Real Madrid', match: [/barcelona/, /real madrid/] },
      { name: 'Inter – Milan', match: [/\binter\b/, /\bmilan\b/] },
      { name: 'Man United – Man City', match: [MAN_UTD, /manchester city|man city/] },
      { name: 'Man United – Liverpool', match: [MAN_UTD, /liverpool/] },
      { name: 'Arsenal – Chelsea', match: [/arsenal/, /chelsea/] },
      { name: 'Bayern Münih – Dortmund', match: [/bayern/, /dortmund/] },
      { name: 'Juventus – Roma', match: [/juventus/, /\broma\b/] },
    ],
  },
  {
    id: 'LEAGUE',
    name: 'Lig',
    concepts: [
      { name: 'Süper Lig', match: [/süper lig/] },
      { name: 'La Liga', match: [/la liga/] },
      { name: 'Premier Lig', match: [/premier lig/] },
      { name: 'Serie A', match: [/serie a\b/] },
      { name: 'Bundesliga', match: [/bundesliga/] },
    ],
  },
  {
    id: 'OTHER',
    name: 'Diğer',
    concepts: [
      { name: 'Tüm Zamanlar', match: [/tüm zamanlar/] },
      { name: '30 Yaş', match: [/30 yaş/] },
      { name: 'Wonderkid', match: [/wonderkid/] },
    ],
  },
  {
    id: 'WORLD_CUP',
    name: 'Dünya Kupası',
    concepts: ['2010', '2014', '2018', '2022', '2026'].map((y) => ({
      name: `${y} Dünya Kupası`,
      match: [new RegExp(y), /dünya kupası/],
    })),
  },
];

/**
 * Katalogu veritabanındaki konseptlerle eşler.
 * Dönen her konsepte `conceptId` (yoksa null), `description`, `category` (veritabanındaki tür) ve `available` eklenir.
 * Eşleme önce aynı türdeki konseptlerde, bulamazsa (türü girilmemiş eski konsept) bütün konseptlerde adla yapılır.
 */
export function buildCatalog(dbConcepts) {
  // Türkçe küçültme kullanılmaz: "Inter" "ınter" olurdu. Normal küçültmede İ'den kalan noktayı (U+0307) at.
  const pool = (dbConcepts ?? []).map((c) => ({
    ...c,
    category: c.category ?? 'OTHER',
    key: (c.conceptName ?? '').toLowerCase().replace(/\u0307/g, ''),
  }));
  const used = new Set();
  const take = (test) => {
    const hit = pool.find((p) => !used.has(p.conceptId) && test(p));
    if (hit) used.add(hit.conceptId);
    return hit;
  };
  const toItem = (name, hit) => ({
    name,
    conceptId: hit?.conceptId ?? null,
    description: hit?.description ?? null,
    category: hit?.category ?? null,
    available: Boolean(hit),
  });

  const types = CONCEPT_CATALOG.map((type) => ({ ...type, concepts: [] }));
  // İki tur: önce türü doğru girilmiş konseptler eşlenir, sonra türü eksik olanlar adla yakalanır.
  const hits = CONCEPT_CATALOG.map((type) => type.concepts.map((c) => take((p) => p.category === type.id && c.match.every((re) => re.test(p.key)))));
  CONCEPT_CATALOG.forEach((type, ti) => {
    types[ti].concepts = type.concepts.map((c, ci) => toItem(c.name, hits[ti][ci] ?? take((p) => c.match.every((re) => re.test(p.key)))));
  });

  // Katalogda olmayan konseptler (ör. Ömer'in yeni eklediği) kendi türlerinin sonuna eklenir.
  // OTHER hariç: tür girilmemiş konseptler de OTHER görünüyor (varsayılan), onlar ve dev'in test konsepti
  // Diğer'e düşmesin diye Diğer'de sadece katalogdakiler gösterilir.
  for (const p of pool) {
    if (used.has(p.conceptId) || p.category === 'OTHER') continue;
    const type = types.find((t) => t.id === p.category);
    if (type) type.concepts.push(toItem(p.conceptName, p));
  }
  return types;
}
