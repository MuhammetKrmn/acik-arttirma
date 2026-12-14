# Olay Sözleşmesi (Backend ↔ Frontend)

Bu doküman frontend'in backend ile konuşurken ihtiyaç duyduğu her şeyi içerir.
Backend adresi: `http://localhost:8080`, WebSocket: `ws://localhost:8080/ws`.
Tüm uçların şeması ayrıca Swagger'da: `http://localhost:8080/swagger-ui.html` 
(**sadece dev profilinde**, canlıda kapalı).

## 1. Genel kurallar

- Oyun 3 kişiliktir. Her oyuncunun başlangıç bütçesi **1000** (milyon €).
- **Konsept**: Rekabetçi Mod'da (hızlı oyun) rastgele belirlenir. "Oda Kur" ile kurulan özel odada konsepti (ya da sadece türünü) kuran kişi seçer (bölüm 10). Konsept adı odanın cevabında `conceptName` olarak gelir.
- **Zorluk** = başlangıç bütçesi: `EASY` 1200, `MEDIUM` 1000, `HARD` 800. Rekabetçi Mod'da rastgele, Oda Kur'da seçilir (seçilmezse `MEDIUM`). Odanın cevabında `difficulty` ve `startingBudget` olarak gelir.
- **Rekabetçi Mod mu, özel oda mı?** `privateRoom: false` ise Rekabetçi Mod odasıdır (liderlik tablosuna sadece bunlar sayılacak).
- Kimlik: misafir girişinden dönen `playerToken`. REST isteklerinde `X-Player-Token` başlığı, WebSocket'te STOMP CONNECT başlığı olarak gönderilir.
- Kartların reyting ve fiziksel değerleri (`overall_rating`, `pac`, `sho`...) oyun bitene kadar hiçbir REST/WebSocket cevabında yoktur. Sadece oyun sonu sonucunda (`game_finished` olayı ve `GET /api/rooms/{id}/result`) puanlar görünür.
- Fiyatlar tamsayıdır (milyon €).

## 2. Oyun akışı

1. Misafir girişi → `playerToken` alınır.
2. Hızlı eşleşme (`POST /api/rooms/quick-join`, bölüm 9): açık odaya girilir, yoksa oda kurulur. Ya da özel oda: "Oda Kur" / "Odaya Katıl" (bölüm 10). Oda `LOBBY` durumundadır.
3. 3. oyuncu katılınca oda `SETUP` olur.
4. Oyunu sunucu başlatır: üç oyuncu da hazır olunca hemen, değilse oda dolduktan 30 sn sonra (bölüm 9). Oda `/topic/rooms/{id}` üzerinden `game_started` yayınlar. (`POST /api/rooms/{id}/start` sadece dev profilinde, test sayfası için vardır. Canlıda yoktur.)
5. Yaklaşık 5 sn sonra ilk ihale açılır (`auction_started`). 22 ihale sırayla yapılır (T1 ve T2 kartları).
6. Her ihalede: açan oyuncu açılış fiyatını otomatik verir ve lider olur. Diğerleri +5/+10 ile yükseltir veya çekilir (+1 kaldırıldı). Son kabul edilen tekliften **10 sn** sonra ihale kapanır, lider kartı alır (`auction_closed`). Sonraki ihale yaklaşık 3 sn sonra açılır.
7. 22 ihale bitince `auctions_finished`, kısa bir beklemeden sonra boş kalan slotlar için Tier 3 / U19 ataması (`tier3_assigned`) ve oyun sonu (`game_finished`).

Oda durumları: `LOBBY` → `SETUP` → `AUCTION_ACTIVE` → ... → `FINISHED`. Yarıda kalan oyun: `CANCELLED` (bölüm 6).

Slotlar (11 adet): `GK, LB, CB_1, CB_2, RB, CDM, CM, CAM, LW, ST, RW`.
Mevkiler: `GK, LB, CB, RB, CDM, CM, CAM, LW, ST, RW` (CB_1 ve CB_2 ikisi de CB mevkisinden kart alır).

## 3. REST uçları

| Uç | İstek | Başarılı cevap |
| --- | --- | --- |
| `POST /api/guests` | gövde: `{ "username": "Kursat" }` (nickname, 2-20 karakter, boşluklar kırpılır). Tekil değil. IP başına dakikada 10 | 201 `AuthResponse` (bölüm 12). Misafire otomatik isim verilir (ör. `m12384278`) |
| `GET /api/guests/me` | başlık: `X-Player-Token` | 200 `Profile` (bölüm 12). Anahtar geçersizse 401 `TOKEN_INVALID`. Aynısı: `GET /api/me` |
| `PATCH /api/guests/me` | başlık: `X-Player-Token`, gövde: `{ "username": "muho" }` (nickname, 2-20 karakter) | 200 `Profile`. Hesap aynı kalır. Aynısı: `PATCH /api/me/nickname` |
| `POST /api/auth/register`, `POST /api/auth/login`, `/api/me/...`, `/api/admin/...` | Hesap sistemi | Bölüm 12 |
| `GET /api/concepts` | - | 200 oynanabilir konseptlerin `ConceptView` listesi (bölüm 10) |
| `POST /api/rooms` | başlık: `X-Player-Token`. Gövde isteğe bağlı: `{ "conceptId": 5, "category": "DERBY", "difficulty": "HARD" }` (bölüm 10). Kullanıcı başına dakikada 5 | 201 `RoomView` (durum `LOBBY`, `privateRoom: true`, `roomCode` dolu). Bölüm 10 |
| `GET /api/rooms` | - | 200 katılıma açık (`LOBBY`), herkese açık odaların `RoomView` listesi. Özel odalar listelenmez, `roomCode` her zaman `null` |
| `POST /api/rooms/join-by-code` | başlık: `X-Player-Token`, gövde: `{ "code": "K7M2QX" }`. Kullanıcı başına dakikada 10 | 200 `RoomView`. Bölüm 10 |
| `POST /api/rooms/{roomId}/join` | başlık: `X-Player-Token`. Sadece herkese açık odalar | 200 `RoomView`. Özel odada 404 `ROOM_NOT_FOUND` |
| `GET /api/rooms/{roomId}` | başlık: `X-Player-Token`. Sadece odanın oyuncuları | 200 `RoomView` |
| `GET /api/rooms/{roomId}/live` | başlık: `X-Player-Token`. Sadece odanın oyuncuları | 200 `LiveStateView` (bağlanan veya kopup dönen istemci kendini buradan senkronlar) |
| `GET /api/rooms/{roomId}/result` | başlık: `X-Player-Token`. Sadece odanın oyuncuları | 200 `GameResultView` (oyun bitince). Bitmediyse 409 `GAME_NOT_FINISHED` |

### Misafir hesabı (F11a)

- Misafir hesabı kalıcıdır: kimlik `userId` + `playerToken`, kullanıcı adı sadece görünen addır ve **tekil değildir** (aynı odada aynı ad olabilir).
- İstemci `playerToken`'ı saklar (`session.js`). Açılışta `GET /api/guests/me` ile doğrular: 200 gelirse menüye geçer (gelen `username` ile oturumu günceller), 401 gelirse oturumu silip giriş ekranını gösterir.
- "İsmini değiştir": `PATCH /api/guests/me`. Oturumdaki `username` cevaptaki değerle güncellenir.
- Misafir hesabı "Hesabını kaydet" ile kayıtlı hesaba dönüşür (`guest: false`), hesap aynı kalır. Benzersiz olan `username` değil `name`'dir (bölüm 12).

### RoomView

```json
{
  "roomId": 5,
  "roomCode": "K7M2QX",
  "status": "LOBBY",
  "conceptName": "Şampiyonlar Ligi",
  "startingBudget": 1000,
  "difficulty": "MEDIUM",
  "privateRoom": false,
  "players": [
    { "roomPlayerId": 11, "userId": 3, "seatNumber": 1, "username": "Kursat", "budget": 1000 }
  ]
}
```
`roomCode`: 6 karakterlik oda kodu (harf + rakam, `0 O 1 I` yok). Sadece odanın oyuncularına giden cevaplarda doludur, `GET /api/rooms` listesinde `null`.

### LiveStateView

```json
{
  "finished": false,
  "processedAuctions": 4,
  "totalAuctions": 22,
  "current": {
    "sequenceNo": 5, "slot": "CB_1", "tier": "T1",
    "card": { "cardId": 91, "playerName": "...", "nationality": "...", "photoUrl": "...",
              "club": "...", "position": "CB", "startingPrice": 20 },
    "price": 25, "leaderRoomPlayerId": 12,
    "deadlineMs": 1790000000000, "serverNowMs": 1789999995000
  },
  "players": [
    { "roomPlayerId": 11, "userId": 3, "seatNumber": 1, "username": "Kursat",
      "budget": 940, "connected": true, "filledSlots": ["GK", "ST"], "avatarId": 7,
      "squad": [
        { "slot": "GK", "card": { "cardId": 40, "playerName": "...", "nationality": "...", "photoUrl": "...",
                                  "club": "...", "position": "GK", "startingPrice": 30 },
          "paidPrice": 35, "acquisitionType": "AUCTION" }
      ] }
  ],
  "result": null,
  "budgetRound": null
}
```
`current` ihale yokken (iki ihale arası, bütçe kartı turunda) `null` olabilir. `budgetRound`: açık bütçe kartı turu `{ "round", "beforeSequenceNo", "deadlineMs", "serverNowMs", "picks": [budget_card_picked verisi...] }`, yoksa `null` (bölüm 14). `squad`: oyuncunun şimdiye kadar aldığı kartlar (sayfayı yenileyen istemci "Kadrolar" panelini buradan doldurur). Reyting yoktur. `acquisitionType`: `AUCTION`, `TIER3_AUTO`, `U19_PENALTY`. Bellekten silinmiş bitmiş oyunda `card.cardId` `null`, `card.startingPrice` 0 olur. `filledSlots` geriye uyumluluk için duruyor. `result` oyun sürerken `null`, oyun bitince `GameResultView`. Biten oyun bellekten silinse de (10 dk sonra) `/live` çalışır: `finished: true`, `current: null` ve `result` dolu döner.

### Hata biçimi

İş kuralı hataları: `{ "code": "...", "message": "..." }`.

| HTTP | code | Ne zaman |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Gövde var ama alan geçersiz (ör. kullanıcı adı 2-20 karakter değil) |
| 400 | `INVALID_USERNAME` | Kullanıcı adı boşluklar kırpıldıktan sonra 2-20 karakter değil |
| 401 | `TOKEN_REQUIRED` / `TOKEN_INVALID` | `X-Player-Token` yok veya geçersiz |
| 403 | `NOT_IN_ROOM` | Odanın oyuncusu değilsin (oda, lobi, canlı durum ve sonuç uçları sadece oyunculara açık) |
| 404 | `ROOM_NOT_FOUND` / `GAME_NOT_STARTED` / `CONCEPT_NOT_FOUND` | Oda yok (yanlış oda kodu dahil) / oyun başlamadı / seçilen konsept yok |
| 409 | `ROOM_NOT_IN_LOBBY`, `ROOM_FULL`, `GAME_ALREADY_STARTED`, `GAME_NOT_FINISHED`, `CONCEPT_NOT_PLAYABLE`, `CATEGORY_NOT_PLAYABLE`, `GAME_CANCELLED` | Duruma uygun olmayan istek (`CONCEPT_NOT_PLAYABLE`: seçilen konseptin kart havuzu eksik, `CATEGORY_NOT_PLAYABLE`: seçilen türde oynanabilir konsept yok, `GAME_CANCELLED`: oyun iptal edildi, bölüm 6) |
| 503 | `NO_PLAYABLE_CONCEPT` | Oynanabilir konsept yok |
| 429 | `RATE_LIMITED` | Çok sık istek: misafir açma (IP başına 10/dk), oda kurma (5/dk), kodla katılma (10/dk), giriş (IP ve e-posta başına 10/dk), kayıt (IP başına 5/dk), admin (IP başına 5/dk). Biraz bekleyip tekrar denenir |
| 400 / 401 / 403 / 404 / 409 | Hesap kodları | `INVALID_NAME`, `INVALID_EMAIL`, `INVALID_PASSWORD`, `INVALID_AVATAR`, `WRONG_PASSWORD`, `INVALID_CREDENTIALS`, `NAME_TAKEN`, `EMAIL_TAKEN`, `ALREADY_REGISTERED`, `NOT_REGISTERED`, `USER_NOT_FOUND`, `ADMIN_KEY_INVALID`, `ADMIN_DISABLED` (bölüm 12) |

Not: İstek gövdesi hiç yoksa veya bozuk JSON ise Spring'in standart 400 cevabı gelir (`timestamp`, `status`, `error`, `path`), `code` alanı olmaz.

## 4. WebSocket (STOMP)

- Bağlantı: `ws://localhost:8080/ws` (düz WebSocket, **SockJS yok**).
- CONNECT başlığı: `X-Player-Token: <playerToken>`. Geçersizse bağlantı reddedilir.
- **Abonelik kuralı:** sadece aşağıdaki 3 adrese abone olunabilir, `/topic/rooms/{roomId}` için de odanın oyuncusu olmak gerekir. Önce odaya katıl, sonra abone ol. Kurala uymayan abonelikte sunucu STOMP `ERROR` gönderir ve bağlantıyı kapatır. Mesajda `NOT_IN_ROOM` (odada değilsin) veya `FORBIDDEN_DESTINATION` (izinsiz adres) geçer.
- **Gönderme kuralı:** sadece `/app/...` adreslerine mesaj gönderilebilir. `/topic` veya `/queue`'ya doğrudan gönderim reddedilir.
- Abonelikler:
  - `/topic/rooms/{roomId}`: oda olayları (herkese)
  - `/user/queue/bids`: sadece sana giden olaylar (`bid_rejected`, `withdraw_rejected`)
  - `/user/queue/errors`: iş kuralı hataları `{ "code", "message" }` (ör. odada değilsin)
- Göndereceğin mesajlar:
  - `/app/rooms/{roomId}/bid` gövde `{ "expectedPrice": 25, "increment": 5 }`. `expectedPrice` ekranda gördüğün güncel fiyat, `increment` 5 veya 10 (başka değer `INVALID_INCREMENT` ile reddedilir).
  - `/app/rooms/{roomId}/withdraw` gövdesiz. Bu ihaleden çekilir, bir daha giremezsin. Lider çekilemez.
  - `/app/rooms/{roomId}/budget-card` gövde `{ "cardIndex": 0 }` (0-2). Açık bütçe kartı turunda kart seçer (bölüm 14).
  - `/app/rooms/{roomId}/chat` sohbet mesajı (bölüm 13): lobide `{ "kind": "TEXT", "text": "selam" }`, oyunda `{ "kind": "QUICK", "quickId": 0 }`.

## 5. Olaylar

Her olay şu zarfla gelir: `{ "type": "...", "data": { ... } }`.

`CardInfo` (ihaleye çıkan kartın herkese açık bilgisi): `{ "cardId", "playerName", "nationality", "photoUrl", "club", "position", "startingPrice" }`.

### Oda olayları (`/topic/rooms/{roomId}`)

| type | data |
| --- | --- |
| `lobby_updated` | `LobbyView` (bölüm 9). Lobide biri katıldı, çıktı, hazır oldu, iptal etti, bağlantısı koptu veya döndü |
| `game_started` | `{ "totalAuctions": 22 }` |
| `auction_started` | `{ "sequenceNo", "totalAuctions", "slot", "tier", "card": CardInfo, "price", "openerRoomPlayerId", "deadlineMs", "serverNowMs" }`. `price` açılış fiyatı, `openerRoomPlayerId` açan ve ilk lider olan oyuncudur |
| `bid_accepted` | `{ "sequenceNo", "price", "leaderRoomPlayerId", "increment", "deadlineMs", "serverNowMs" }` (sayaç sıfırlanır) |
| `player_withdrew` | `{ "roomPlayerId" }` |
| `auction_closed` | `{ "sequenceNo", "slot", "winnerRoomPlayerId", "price", "budgets": { "roomPlayerId": kalanBütçe } }` |
| `auction_skipped` | `{ "sequenceNo", "slot", "reason": "NO_OPENER" }`. Kimse ihaleyi açamadı, kart satılmadı, slot sonra Tier 3 / U19 ile dolar |
| `auctions_finished` | `{ "budgets": { ... } }` (22 ihale bitti) |
| `player_disconnected` | `{ "roomPlayerId" }` |
| `player_reconnected` | `{ "roomPlayerId" }` |
| `tier3_assigned` | `{ "entries": [ { "roomPlayerId", "slot", "type", "price", "card": CardInfo } ], "budgets": { ... } }`. `type`: `TIER3_AUTO` veya `U19_PENALTY` |
| `game_finished` | `GameResultView` (aşağıda) |
| `budget_round_started` | `{ "round", "beforeSequenceNo", "cardCount", "minValue", "maxValue", "deadlineMs", "serverNowMs" }`. Bütçe kartı turu açıldı (bölüm 14) |
| `budget_card_picked` | `{ "round", "roomPlayerId", "cardIndex", "value", "applied", "budget", "auto", "cards" }`. Bir oyuncu kartını açtı (herkes görür) |
| `budget_round_finished` | `{ "round", "budgets": { "roomPlayerId": bütçe } }`. Tur bitti, ihaleler devam eder |
| `chat_message` | `{ "roomPlayerId", "userId", "username", "kind", "text", "quickId", "sentAtMs" }`. Sohbet mesajı (bölüm 13). Gönderen de alır |
| `game_cancelled` | `{ "reason" }`. Oyun iptal edildi, puan verilmez. `reason`: `SERVER_ERROR` (oyun akışında sunucu hatası) veya `ABANDONED` (üç oyuncu da 2 dk bağlantısız kaldı). Frontend "oyun iptal edildi" deyip menüye döner |

### Sana özel olaylar (`/user/queue/bids`)

| type | data |
| --- | --- |
| `bid_rejected` | `{ "reason", "price", "leaderRoomPlayerId" }`. Güncel fiyat ve lider de gelir, ekranını senkronla |
| `withdraw_rejected` | `{ "reason" }` |

`bid_rejected.reason` değerleri: `AUCTION_CLOSED`, `UNKNOWN_PLAYER`, `PLAYER_WITHDRAWN`, `PLAYER_DISCONNECTED`, `SLOT_FULL`, `INVALID_INCREMENT`, `STALE_PRICE` (fiyat sen basmadan değişti), `ALREADY_LEADER`, `INSUFFICIENT_BUDGET`.

`withdraw_rejected.reason` değerleri: `AUCTION_CLOSED`, `UNKNOWN_PLAYER`, `LEADER_CANNOT_WITHDRAW`, `ALREADY_WITHDRAWN`.

### Sayaç

`deadlineMs` ihalenin kapanacağı an (sunucu saatiyle, epoch ms). İstemci saati kaymış olabilir. Kalan süreyi `deadlineMs - serverNowMs` ile hesapla, sonra kendi saatinle geri say. Her `bid_accepted` yeni bir `deadlineMs` getirir.

### GameResultView (`game_finished` olayı ve `GET /result`)

```json
{
  "roomId": 5,
  "draw": false,
  "winnerRoomPlayerIds": [11],
  "players": [
    {
      "roomPlayerId": 11, "userId": 3, "seatNumber": 1, "username": "Kursat",
      "totalRating": 812, "remainingBudget": 140, "totalSpent": 860, "winner": true,
      "place": 1, "points": 30, "avatarId": 7,
      "squad": [
        { "slot": "GK", "playerName": "...", "nationality": "...", "photoUrl": "...",
          "club": "...", "position": "GK", "overallRating": 84, "paidPrice": 35,
          "acquisitionType": "AUCTION" }
      ]
    }
  ]
}
```

Kökte ayrıca `"privateRoom": false` var (Özel Oda'da `true`, puan verilmez). Her oyuncuda `place` (1-3, beraberlikte paylaşılır: 1, 1, 3), `points` (Rekabetçi'de 30 / 10 / 0, Özel Oda'da `null`) ve `avatarId`. Sırayı frontend hesaplamaz, `place` kullanılır.

`acquisitionType`: `AUCTION`, `TIER3_AUTO`, `U19_PENALTY`. Beraberlikte `draw: true` ve `winnerRoomPlayerIds` boş olabilir. Kazanan sırası: toplam reyting, eşitse kalan bütçe, eşitse beraberlik.

## 6. Kopma ve yeniden bağlanma

- Bağlantı kopunca (oyuncunun son WebSocket oturumu kapanınca) `player_disconnected` yayınlanır. Aktif ihalede lider değilse o ihale için çekilmiş sayılır. Lider ise teklifi geçerli kalır.
- Aynı token ile yeniden bağlanınca `player_reconnected` yayınlanır. Mevcut ihaleye giremez, sonrakilere girer.
- Dönen istemci `GET /api/rooms/{id}/live` ile kendini senkronlar.
- Kopuk oyuncular da oyun sonunda Tier 3 / U19 kartlarını alır.
- **Üç oyuncu da kopuksa** yeni ihale açılmaz, oyun bekler. O an yürüyen ihale normal kapanır. İlk dönen oyuncuyla oyun kaldığı yerden devam eder. 2 dakika (`auction.abandon-ms`) içinde kimse dönmezse oyun iptal edilir: `game_cancelled` (`ABANDONED`), oda `CANCELLED`.
- **Sunucu oyun ortasında yeniden başlarsa** (deploy, çökme) canlı oyun kaybolur. Açılışta oyun ortasında kalan odalar `CANCELLED` yapılır. İstemci `/live`'dan 409 `GAME_CANCELLED` alır.
- **Oyun akışında sunucu hatası olursa** (ihale açılamadı, kapatılamadı, oyun sonu işlenemedi) oyun iptal edilir: `game_cancelled` (`SERVER_ERROR`).
- İptal edilen oyunlar puan vermez. Tek bir oyuncunun çıkıp gitmesi oyunu iptal etmez: oyun devam eder, o oyuncu sıralamasına göre puan alır.

## 7. Süre ayarları (sunucu tarafı)

| Ayar | Varsayılan |
| --- | --- |
| `lobby.countdown-ms` | 30000 (oda dolduktan sonra oyunun kendiliğinden başlaması) |
| `lobby.disconnect-grace-ms` | 30000 (lobide bağlantısı kopan oyuncu bu sürede dönmezse lobiden çıkarılır) |
| `lobby.connect-grace-ms` | 30000 (odaya katılıp WebSocket'e hiç bağlanmayan oyuncu bu sürede bağlanmazsa lobiden çıkarılır. 0 = kapalı) |
| `auction.first-delay-ms` | 5000 (oyun başlayınca ilk ihaleye kadar) |
| `auction.next-delay-ms` | 3000 (ihaleler arası) |
| `auction.bid-timeout-ms` | 10000 (son tekliften sonra kapanış) |
| `auction.abandon-ms` | 120000 (üç oyuncu da bağlantısız kalırsa oyunun iptal edilmesine kadar. Bu sürede yeni ihale açılmaz) |
| `auction.budget-card-ms` | 10000 (bütçe kartı seçim süresi, dolunca seçmeyenlere rastgele kart açılır) |
| `app.cleanup.idle-guest-days` | 7 (sunucu açılışında bu kadar günden eski, hiç oynamamış misafir hesapları silinir) |

## 8. Tier 3 ve U19 kuralı

22 ihaleden sonra her slot için (`GK` → `RW` sırasıyla): sabit fiyatla otomatik atama. Hücum slotları (`LW`, `ST`, `RW`) 30, diğerleri 20. Bütçesi yetiyorsa oyuncu o slotun Tier 3 kartını alır (`TIER3_AUTO`). Yetmiyorsa fiyatı 0 olan, konseptin U19 havuzundan rastgele bir ceza kartı verilir (`U19_PENALTY`). Aynı futbolcu bir kadroda iki kez bulunmaz.

## 9. Lobi (F8)   

Hızlı oyun için `POST /api/rooms/quick-join`, özel oda için bölüm 10'daki uçlar kullanılır. Lobi ikisinde de aynı çalışır. Oyunu frontend başlatmaz, sunucu başlatır.

| Uç | İstek | Cevap |
| --- | --- | --- |
| `POST /api/rooms/quick-join` | başlık `X-Player-Token`, gövde yok | 200 `RoomView`. Rekabetçi Mod: en eski açık odaya sokar (süre sınırı yok), yoksa rastgele konsept ve **rastgele zorlukla** oda kurar. Zaten bekleyen bir odadaysan o oda döner |
| `GET /api/rooms/{roomId}/lobby` | başlık `X-Player-Token`. Sadece odanın oyuncuları | 200 `LobbyView`. Token yoksa 401, odada değilsen 403 `NOT_IN_ROOM` |
| `POST /api/rooms/{roomId}/ready` | başlık `X-Player-Token`. Gövde yok veya `{ "ready": true }` = hazırım, `{ "ready": false }` = iptal | 200 `LobbyView`. Odada değilsen 403 `NOT_IN_ROOM`, oyun başladıysa 409 `GAME_ALREADY_STARTED` |
| `POST /api/rooms/{roomId}/leave` | başlık `X-Player-Token`, gövde yok | 204 (gövdesiz). Oyun başlamadan her an çıkılabilir (hazır olsan da, sayaç sürse de). Odada değilsen 403 `NOT_IN_ROOM`, oyun başladıysa 409 `GAME_ALREADY_STARTED`, oda yoksa 404 `ROOM_NOT_FOUND` |

Kurallar:
- 3. oyuncu katılınca oda `SETUP` olur ve **30 sn** lobi sayacı başlar. Yeni gelen ilk boş koltuğa oturur.
- Üç oyuncu da hazır (ve bağlı) olunca oyun hemen başlar. Kimse hazır olmasa da sayaç bitince kendiliğinden başlar.
- Başlayınca herkese `game_started` gider. Frontend bu olayla arenaya geçer.
- **Lobiden çık** (`POST /leave`): oda `SETUP` ise `LOBBY`'ye döner, sayaç iptal olur, herkesin "hazır" işareti silinir. Oda boşalırsa silinir. Frontend önce `leave`'i çağırır, sonra ana menüye döner (kayıtlı oda silinir).
- **Bağlantı koparsa** (oyuncunun son WebSocket bağlantısı kapanırsa): o oyuncu `connected: false` ve `disconnectDeadlineMs` ile gelir. Oda doluysa sayaç durur (`countdownPaused: true`, `countdownDeadlineMs: null`). 30 sn içinde dönerse sayaç kaldığı yerden (en az 3 sn) devam eder. Dönmezse lobiden çıkarılır (`lobby_updated`). Kopan biri varken herkes hazır olsa da oyun başlamaz.
- **Odaya katılıp WebSocket'e bağlanmayan oyuncu** (katıldı ama sayfayı kapattı): katılır katılmaz `connected: false` ve `disconnectDeadlineMs` ile görünür, sayaç durur. 30 sn (`lobby.connect-grace-ms`) içinde bağlanırsa normale döner, bağlanmazsa lobiden çıkarılır. Normal akışta frontend katıldıktan hemen sonra bağlandığı için bu bir an görünüp kaybolabilir.
- **Oyun başlatılamazsa** (ör. "hazır" ile tam aynı anda biri çıktı, sunucu hatası): lobi takılı kalmaz. Herkesin "hazır" işareti silinir, oda hâlâ doluysa sayaç baştan başlar, `lobby_updated` gider.
- **Sunucu yeniden başlayınca** (Render uyuyup uyanınca, deploy) bekleyen bütün odalar silinir. Kayıtlı oda için `GET /lobby` 404 dönerse ana menüye dönülür. Hiç oyun oynamamış, 7 günden eski misafir hesapları da silinir (bu misafir tekrar girdiğinde `GET /api/guests/me` 401 döner, yeni misafir açılır).

Olay: `lobby_updated` (`/topic/rooms/{roomId}`), lobi her değiştiğinde (biri katıldı, çıktı, hazır oldu, iptal etti, bağlantısı koptu veya döndü). `data` bir `LobbyView`:
```json
{
  "roomId": 5,
  "roomCode": "K7M2QX",
  "status": "LOBBY",
  "conceptName": "Şampiyonlar Ligi",
  "startingBudget": 1000,
  "difficulty": "MEDIUM",
  "privateRoom": false,
  "players": [
    { "roomPlayerId": 11, "userId": 3, "seatNumber": 1, "username": "Kursat", "ready": true,
      "connected": true, "disconnectDeadlineMs": null },
    { "roomPlayerId": 12, "userId": 4, "seatNumber": 2, "username": "maho", "ready": false,
      "connected": false, "disconnectDeadlineMs": 1790000025000 }
  ],
  "countdownDeadlineMs": null,
  "countdownPaused": true,
  "serverNowMs": 1790000000000
}
```

`countdownDeadlineMs` oda dolana kadar ve sayaç durduğunda (`countdownPaused: true`) `null`. Kalan süre = `countdownDeadlineMs - serverNowMs`. Kopan oyuncunun çıkarılmasına kalan süre = `disconnectDeadlineMs - serverNowMs`.

Önerilen sıra: giriş → `quick-join` → WebSocket'e bağlan ve `/topic/rooms/{roomId}`'e abone ol → `GET /lobby` ile ilk durumu al → `lobby_updated` ile güncelle → `game_started` gelince arenaya geç (aynı WebSocket bağlantısıyla).

## 10. Oda Kur / Odaya Katıl (F11c)

"Oda Kur" ile kurulan oda **özeldir**: hızlı oyun oraya kimseyi sokmaz, `GET /api/rooms` listesinde görünmez. Sadece **oda kodunu** (`roomCode`) bilen girer. Lobi kuralları (hazır, sayaç, çıkış, kopma) bölüm 9'daki gibidir.

| Uç | İstek | Cevap |
| --- | --- | --- |
| `GET /api/concepts` | - | 200 `ConceptView` listesi: aktif ve kart havuzu eksiksiz konseptler, `conceptId` sırasıyla |
| `POST /api/rooms` | başlık `X-Player-Token`, gövde (hepsi isteğe bağlı) `{ "conceptId": 5, "category": "DERBY", "difficulty": "HARD" }` | 201 `RoomView`, `privateRoom: true`, `roomCode` dolu. Kuran 1. koltuğa oturur. Konsept yoksa 404 `CONCEPT_NOT_FOUND`, kart havuzu eksikse 409 `CONCEPT_NOT_PLAYABLE`, seçilen türde oynanabilir konsept yoksa 409 `CATEGORY_NOT_PLAYABLE` |
| `POST /api/rooms/join-by-code` | başlık `X-Player-Token`, gövde `{ "code": "K7M2QX" }` | 200 `RoomView`. Kod yanlışsa 404 `ROOM_NOT_FOUND`, oda doluysa 409 `ROOM_FULL`, oyun başladıysa 409 `ROOM_NOT_IN_LOBBY` |

ConceptView:
```json
{ "conceptId": 5, "conceptName": "Şampiyonlar Ligi", "description": "...", "photoUrl": "...", "category": "LEAGUE" }
```
`description` ve `photoUrl` boş (`null`) olabilir.

Oda Kur gövdesi:
- `conceptId` verilirse o konsept kullanılır (`category` yok sayılır).
- `conceptId` yok, `category` varsa: **o türden rastgele** bir konsept ("bu türden rastgele" seçeneği).
- İkisi de yoksa: bütün oynanabilir konseptlerden rastgele.
- `difficulty`: `EASY` (1200), `MEDIUM` (1000), `HARD` (800). Yoksa `MEDIUM`. Geçersiz değer (ör. `"ZOR"`) 400 döner.

Konsept türleri (`category`):

| Değer | Tür | Örnek |
| --- | --- | --- |
| `NATIONAL` | Milli Takımlar | Türkiye, Fransa |
| `CONTINENT` | Kıtalar | Avrupa, Amerika |
| `DERBY` | Derbiler | FB-GS, Barça-Real |
| `LEAGUE` | Ligler | Süper Lig, Premier Lig |
| `WORLD_CUP` | Dünya Kupası | 2010, 2014, 2018, 2022, 2026 |
| `OTHER` | Diğer | Tüm Zamanlar, 30 Yaş, Wonderkid |

Tür veritabanında `concepts.category` sütunundadır (V14), varsayılan `OTHER`. Konsept eklenirken tür de girilmelidir.

Oda kodu:
- 6 karakter, büyük harf ve rakam. Karışmasın diye `0, O, 1, I` kullanılmaz (ör. `K7M2QX`).
- Kod girerken büyük/küçük harf ve boşluk farketmez: `k7m 2qx` de çalışır.
- Kod her odada vardır, ama sadece odanın oyuncularına giden cevaplarda görünür.

Kurallar:
- **Zaten o odadaysan** katılma hata vermez, odayı döner (sayfa yenilenip tekrar basılırsa sorun olmaz).
- **Başka bir lobide bekliyorsan** (hızlı oyun veya başka özel oda): Oda Kur'da veya kodla katılınca eski lobiden otomatik çıkarılırsın. Eski odadakilere normal `lobby_updated` gider. Aynı anda iki lobide olunmaz.
- `POST /api/rooms/{roomId}/join` (roomId ile) **sadece herkese açık odalarda** çalışır. Özel odada 404 `ROOM_NOT_FOUND` döner (oda var mı yok mu sızmasın diye 403 değil).
- Frontend lobide oda kodu olarak `roomCode`'u gösterir (`roomId` değil), oyuncu kodu arkadaşlarına iletir.

Önerilen sıra: Oda Kur ekranı açılınca `GET /api/concepts` → seçilen konseptle `POST /api/rooms` → lobiye geç (bölüm 9'daki sıra). Odaya Katıl: kod girilince `POST /api/rooms/join-by-code` → lobiye geç.

## 11. Güvenlik ve sınırlar (D1)

- **Oda bilgisi sadece oyunculara:** `GET /api/rooms/{id}`, `/lobby`, `/live`, `/result` token ister. Token yoksa 401, oda yoksa 404, odada değilsen 403 `NOT_IN_ROOM`.
- **WebSocket:** sadece kendi odana ve kişisel kuyruklarına abone olabilirsin, sadece `/app/...`'e gönderebilirsin (bölüm 4).
- **İstek sınırı:** misafir açma IP başına 10/dk, oda kurma kullanıcı başına 5/dk, kodla katılma kullanıcı başına 10/dk. Aşılırsa 429 `RATE_LIMITED`. Sınırlar bellekte tutulur, sunucu yeniden başlayınca sıfırlanır. Aynı Wi-Fi'deki herkes aynı IP'yi paylaşır, o yüzden frontend kayıtlı tokenı tekrar kullanmalı, her girişte yeni misafir açmamalı.
- **Sadece dev profilinde:** Swagger, `ws-test.html`, `POST /api/rooms/{id}/start` ve istemcinin gönderdiği `seed`. Canlıda (Render) dev profili açılmaz.

## 12. Hesaplar (F9)

Her hesapta iki ad var:
- **`name` (isim):** benzersiz (büyük/küçük harf farketmez), **değişmez**. Liderlik tablosunda görünür. Misafire otomatik verilir: `m` + 8 rakam (ör. `m12384278`). E-postayla kaydolurken bir kez seçilir.
- **`username` (nickname):** oyunda, lobide, kadrolarda görünen ad. İstendiği kadar değişir, benzersiz değil.

Kimlik her iki hesap türünde de `playerToken`'dır (`X-Player-Token`). E-postayla giriş de aynı hesabın `playerToken`'ını döner, yani istemcinin geri kalanı misafirdeki gibi çalışır. Çıkış = istemci kayıtlı oturumu (token) siler. Misafir çıkış yaparsa hesabına bir daha giremez, o yüzden önce "Hesabını kaydet" uyarısı gösterilir.

`AuthResponse` (misafir girişi, kayıt, giriş):
```json
{ "userId": 3, "name": "muho_10", "username": "Muho", "guest": false, "playerToken": "…", "mustChangePassword": false }
```

`Profile` (`GET /api/me` ve ayar uçlarının cevabı):
```json
{ "userId": 3, "name": "muho_10", "username": "Muho", "guest": false, "email": "muho@mail.com", "avatarId": 7, "mustChangePassword": false }
```
Misafirde `email` `null`. `avatarId` 1-30 (varsayılan 1). Oda ve lobi cevaplarındaki oyuncularda da `avatarId` var.

| Uç | İstek | Cevap |
| --- | --- | --- |
| `POST /api/auth/register` | `{ "email", "password", "name", "nickname" }` (nickname yoksa isim kullanılır). IP başına 5/dk | 201 `AuthResponse`. 409 `NAME_TAKEN` / `EMAIL_TAKEN` |
| `POST /api/auth/login` | `{ "email", "password" }`. IP ve e-posta başına 10/dk | 200 `AuthResponse`. Yanlışsa 401 `INVALID_CREDENTIALS` (e-posta mı şifre mi yanlış söylenmez) |
| `GET /api/me` | başlık `X-Player-Token` | 200 `Profile` |
| `PATCH /api/me/nickname` | `{ "nickname": "muho" }` | 200 `Profile` |
| `PATCH /api/me/avatar` | `{ "avatarId": 7 }` | 200 `Profile`. 1-30 dışı 400 `INVALID_AVATAR` |
| `POST /api/me/password` | `{ "currentPassword", "newPassword" }` | 200 `Profile`. Mevcut şifre yanlışsa 400 `WRONG_PASSWORD`, misafirse 409 `NOT_REGISTERED` |
| `POST /api/me/register` | Misafir hesabını kaydet: `{ "email", "password", "name" }`. IP başına 5/dk | 200 `Profile` (`guest: false`). userId, playerToken, nickname, puanlar ve geçmiş aynı kalır. Zaten kayıtlıysa 409 `ALREADY_REGISTERED` |

Kurallar (hepsi 400):
- İsim: 3-20 karakter, sadece harf, rakam ve `_`. `m` + 8 rakam biçimi misafirlere ayrılmış, seçilemez. → `INVALID_NAME`
- Nickname: 2-20 karakter. → `INVALID_USERNAME`
- E-posta: basit biçim kontrolü, küçük harfe çevrilir. Doğrulama maili yok. → `INVALID_EMAIL`
- Şifre: en az 8 karakter (en fazla 72). Tek yönlü (BCrypt) saklanır, kimse (admin dahil) göremez. → `INVALID_PASSWORD`

### Şifremi unuttum (admin)

Mail gönderilemediği için şifresini unutan kişi Muhammet'e yazar. Muhammet:
```
POST /api/admin/users/{isim}/reset-password
X-Admin-Key: <Render'daki ADMIN_KEY>
```
Cevap: `{ "name", "tempPassword" }`. Geçici şifre kullanıcıya iletilir. Kullanıcı bununla girince `mustChangePassword: true` gelir, frontend yeni şifre ekranını açar (`POST /api/me/password`, `currentPassword` = geçici şifre). Anahtar yanlışsa 403 `ADMIN_KEY_INVALID`, `ADMIN_KEY` tanımlı değilse 404 `ADMIN_DISABLED`, misafir hesapsa 409 `NOT_REGISTERED`, isim yoksa 404 `USER_NOT_FOUND`.

## 13. Sohbet (F11)

Lobide ve oyunda aynı kanal: istemci `SEND /app/rooms/{roomId}/chat`, sunucu odaya (`/topic/rooms/{roomId}`) `chat_message` yayınlar. Gönderen de kendi mesajını bu olayla alır (balonu olay gelince göstermek yeterli). Mesajlar kaydedilmez: sayfayı yenileyen eski mesajları görmez.

| Durum | İzin verilen |
| --- | --- |
| Lobi (`LOBBY`, `SETUP`) | Serbest yazı `{ "kind": "TEXT", "text": "..." }` (1-200 karakter, baştaki/sondaki boşluk kırpılır) ve hazır mesaj |
| Oyun | Sadece hazır mesaj `{ "kind": "QUICK", "quickId": 0 }`. Serbest yazı 409 `CHAT_TEXT_NOT_ALLOWED` |
| Oyun bitti / iptal | Hiçbiri: 409 `CHAT_CLOSED` |

Hazır mesajlar (`quickId` sırası, metni sunucu belirler):

| quickId | Metin |
| --- | --- |
| 0 | Bu oyuncu benim! 😎 |
| 1 | Bu fiyata mı? 😅 |
| 2 | Bütçem sağlam 💪 |
| 3 | Güzel hamle 👏 |
| 4 | Süre daralıyor ⏳ |

Frontend'deki `QUICK_REPLIES` (`src/constants/draft.js`) bu sırayla aynı olmalı. Liste değişecekse iki tarafta birlikte değiştirilir.

Hatalar sadece gönderene `/user/queue/errors` ile döner (`{ "code", "message" }`):
- 403 `NOT_IN_ROOM`: odanın oyuncusu değilsin.
- 400 `INVALID_CHAT_MESSAGE`: boş, 200 karakterden uzun, bilinmeyen `quickId` veya `kind`.
- 409 `CHAT_TEXT_NOT_ALLOWED`, `CHAT_CLOSED`: yukarıdaki tablo.
- 429 `CHAT_RATE_LIMITED`: oyuncu başına saniyede 1, 10 saniyede en fazla 5 mesaj.

## 14. Bütçe kartları (F12)

Oyunda 2 tur. Tur açıkken ihale açılmaz.

| Tur | Ne zaman (herkes için aynı, oyun başında rastgele) | Kart değerleri |
| --- | --- | --- |
| 1 | 3., 4. veya 5. ihaleden önce | -50 ile +100 arası |
| 2 | 9., 10. veya 11. ihaleden önce | -50 ile +50 arası |

Akış:
1. Sunucu `budget_round_started` yayınlar. Her oyuncunun önünde **kendine özel 3 kapalı kart** var: biri kesin zarar, biri kesin kâr, biri rastgele (0 da olabilir). Değerler 10'un katı ve sadece sunucuda. Kartların sırası her oyuncu için karışık.
2. Oyuncu `SEND /app/rooms/{roomId}/budget-card` `{ "cardIndex": 0 }` (0, 1 veya 2) ile birini seçer.
3. Sunucu herkese `budget_card_picked` yayınlar: kim (`roomPlayerId`), hangi kart (`cardIndex`), değeri (`value`), bütçeye yansıyan (`applied`), yeni bütçe (`budget`) ve oyuncunun 3 kartının hepsi (`cards`, seçilmeyenler de açılabilir).
4. **Bütçe 0'ın altına düşmez.** Ör. 30M bütçeyle -50 çekilirse bütçe 0 olur, `value: -50`, `applied: -30`.
5. Herkes seçince ya da **10 sn** (`deadlineMs`) dolunca tur biter. Süre dolunca seçmeyenlere (kopuklar dahil) rastgele kart açılır (`auto: true`). Sonra `budget_round_finished` gider ve sıradaki ihale açılır.

Sayfayı yenileyen oyuncu `/live`'daki `budgetRound` ile turu ve kendi seçimini görür (`picks` içinde kendi `roomPlayerId`'si varsa seçmiştir).

Hatalar sadece seçene `/user/queue/errors` ile döner: 409 `NO_ACTIVE_BUDGET_ROUND` (tur yok), 400 `INVALID_BUDGET_CARD` (`cardIndex` 0-2 değil), 409 `BUDGET_CARD_ALREADY_PICKED`, 403 `NOT_IN_ROOM`.

Seçimler `budget_card_picks` tablosunda tutulur (V16), Başarılarım istatistikleri için.

## 15. Liderlik tablosu, sezonlar, Başarılarım (F13)

**Sıra ve puan:** oyun bitince her oyuncunun sırası ve puanı yazılır. Sıra: toplam reyting, eşitse kalan bütçe. İkisi de eşitse sıra paylaşılır (1, 1, 3 gibi). Puan: **1. = 30, 2. = 10, 3. = 0**. Birinciliği paylaşanların hepsi 30, ikinciliği paylaşanlar 10 alır. İptal edilen oyunlar puan vermez.

**Sezon:** 45 gün. Sezon 1, Render'daki `SEASON_START` gününün (ör. `2027-01-05`) 00:00'ında (Türkiye saati) başlar, sonrakiler 45'er gün arayla. `SEASON_START` boşsa sezon başlamamıştır.

### Liderlik tablosu

Sadece **Rekabetçi Mod** (`privateRoom: false`) ve biten oyunlar sayılır. Özel odalar sayılmaz. Misafirler de görünür (otomatik isimleriyle).

| Uç | İstek | Cevap |
| --- | --- | --- |
| `GET /api/leaderboard` | `?season=3` isteğe bağlı (yoksa şu anki). Başlık `X-Player-Token` isteğe bağlı: verilirse `me` dolu gelir | 200 `LeaderboardView`. Olmayan veya gelecek sezon 404 `SEASON_NOT_FOUND` |
| `GET /api/leaderboard/seasons` | - | 200 başlamış sezonlar, en yenisi başta: `[{ "season", "startsAt", "endsAt", "current" }]`. Sezon başlamadıysa `[]` |

```json
{
  "started": true, "season": 1, "startsAt": "2027-01-04T21:00:00Z", "endsAt": "2027-02-18T21:00:00Z",
  "entries": [ { "rank": 1, "userId": 3, "name": "muho_10", "avatarId": 7, "points": 120, "games": 6, "wins": 3 } ],
  "me": { "rank": 32, "userId": 9, "name": "m12384278", "avatarId": 1, "points": 40, "games": 5, "wins": 1 }
}
```
- `entries`: **ilk 10**. `me`: senin satırın (ilk 10'da olsan da gelir), tablonun altında "32. sen" diye gösterilir. Bu sezon hiç Rekabetçi oynamadıysan veya token yoksa `null`.
- Sıralama: puan, eşitse birincilik sayısı, eşitse daha az oyun. `rank` puana göre paylaşılır (aynı puan aynı sıra).
- Tabloda `name` (benzersiz isim) görünür, nickname değil.
- Sezon başlamadıysa: `{ "started": false, "season": null, "startsAt": null, "endsAt": null, "entries": [], "me": null }`. Frontend "Sezon yakında başlıyor" gösterir.

### Başarılarım

`GET /api/me/stats` (başlık `X-Player-Token`). Tüm zamanlar, sezondan bağımsız, Rekabetçi + Özel Oda (iptaller hariç):

```json
{
  "games": 12, "firsts": 5, "seconds": 4, "thirds": 3, "winRatePercent": 42,
  "averageRating": 812, "bestRating": 861, "averageSpent": 905,
  "mostExpensiveTransfer": { "playerName": "...", "price": 185, "conceptName": "...", "playedAt": "..." },
  "favoriteConcept": { "conceptName": "Süper Lig", "games": 5 },
  "recentGames": [
    { "roomId": 5, "finishedAt": "...", "conceptName": "...", "mode": "RANKED", "difficulty": "HARD",
      "place": 1, "points": 30, "totalRating": 840, "totalSpent": 760 }
  ]
}
```
- `recentGames`: son 10 oyun, en yenisi başta. `mode`: `RANKED` (Rekabetçi) veya `PRIVATE` (Özel Oda). `points` sadece `RANKED`'de dolu.
- Hiç oynamadıysa sayılar 0, `averageRating`/`bestRating`/`averageSpent`/`mostExpensiveTransfer`/`favoriteConcept` `null`, `recentGames` boş.
- `mostExpensiveTransfer`: ihalede en pahalıya alınan oyuncu.
