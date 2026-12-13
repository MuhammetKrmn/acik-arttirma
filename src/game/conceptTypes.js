// Oda Kur kataloğu (son karar). Ekranda bu türler ve altlarındaki konseptler, bu sırayla görünür.
// Her konsept, veritabanındaki konsepte adıyla eşlenir (match: adın hepsini içermesi gereken parçalar).
// Veritabanında karşılığı olmayan konsept "Yakında" olarak görünür, seçilemez.
// Listede olmayan veritabanı konseptleri Oda Kur'da gösterilmez.
// İleride backend `conceptType` ve sabit bir kod gönderirse eşleme ona çevrilmeli.

const MAN_UTD = /manchester united|man united|man utd/;

export const CONCEPT_CATALOG = [
  {
    id: 'NATIONAL_TEAM',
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
 * Dönen her konsepte `conceptId` (yoksa null), `description` ve `available` eklenir.
 */
export function buildCatalog(dbConcepts) {
  // Türkçe küçültme kullanılmaz: "Inter" "ınter" olurdu. Normal küçültmede İ'den kalan noktayı (U+0307) at.
  const pool = (dbConcepts ?? []).map((c) => ({ ...c, key: (c.conceptName ?? '').toLowerCase().replace(/\u0307/g, '') }));
  return CONCEPT_CATALOG.map((type) => ({
    ...type,
    concepts: type.concepts.map((c) => {
      const hit = pool.find((p) => c.match.every((re) => re.test(p.key)));
      return {
        name: c.name,
        conceptId: hit?.conceptId ?? null,
        description: hit?.description ?? null,
        available: Boolean(hit),
      };
    }),
  }));
}
