# Olay Sözleşmesi (Backend ↔ Frontend)

Bu doküman frontend'in backend ile konuşurken ihtiyaç duyduğu her şeyi içerir.
Backend adresi: `http://localhost:8080`, WebSocket: `ws://localhost:8080/ws`.
Tüm uçların şeması ayrıca Swagger'da: `http://localhost:8080/swagger-ui.html`.

## 1. Genel kurallar

- Oyun 3 kişiliktir. Her oyuncunun başlangıç bütçesi **1000** (milyon €).
- **Konsept**: hızlı oyunda rastgele belirlenir. "Oda Kur" ile kurulan özel odada konsepti kuran kişi seçer (bölüm 10). Zorluk seçimi yoktur. Konsept adı odanın cevabında `conceptName` olarak gelir.
- Kimlik: misafir girişinden dönen `playerToken`. REST isteklerinde `X-Player-Token` başlığı, WebSocket'te STOMP CONNECT başlığı olarak gönderilir.
- Kartların reyting ve fiziksel değerleri (`overall_rating`, `pac`, `sho`...) oyun bitene kadar hiçbir REST/WebSocket cevabında yoktur. Sadece oyun sonu sonucunda (`game_finished` olayı ve `GET /api/rooms/{id}/result`) puanlar görünür.
- Fiyatlar tamsayıdır (milyon €).

## 2. Oyun akışı

1. Misafir girişi → `playerToken` alınır.
2. Hızlı eşleşme (`POST /api/rooms/quick-join`, bölüm 9): açık odaya girilir, yoksa oda kurulur. Ya da özel oda: "Oda Kur" / "Odaya Katıl" (bölüm 10). Oda `LOBBY` durumundadır.
3. 3. oyuncu katılınca oda `SETUP` olur.
4. Oyunu sunucu başlatır: üç oyuncu da hazır olunca hemen, değilse oda dolduktan 30 sn sonra (bölüm 9). Oda `/topic/rooms/{id}` üzerinden `game_started` yayınlar. (`POST /api/rooms/{id}/start` sadece test sayfası için durur.)
5. Yaklaşık 5 sn sonra ilk ihale açılır (`auction_started`). 22 ihale sırayla yapılır (T1 ve T2 kartları).
6. Her ihalede: açan oyuncu açılış fiyatını otomatik verir ve lider olur. Diğerleri +1/+5/+10 ile yükseltir veya çekilir. Son kabul edilen tekliften **10 sn** sonra ihale kapanır, lider kartı alır (`auction_closed`). Sonraki ihale yaklaşık 3 sn sonra açılır.
7. 22 ihale bitince `auctions_finished`, kısa bir beklemeden sonra boş kalan slotlar için Tier 3 / U19 ataması (`tier3_assigned`) ve oyun sonu (`game_finished`).

Oda durumları: `LOBBY` → `SETUP` → `AUCTION_ACTIVE` → ... → `FINISHED`.

Slotlar (11 adet): `GK, LB, CB_1, CB_2, RB, CDM, CM, CAM, LW, ST, RW`.
Mevkiler: `GK, LB, CB, RB, CDM, CM, CAM, LW, ST, RW` (CB_1 ve CB_2 ikisi de CB mevkisinden kart alır).

## 3. REST uçları

| Uç | İstek | Başarılı cevap |
| --- | --- | --- |
| `POST /api/guests` | gövde: `{ "username": "Kursat" }` (2-20 karakter, boşluklar kırpılır). Ad tekil değil | 201 `{ "userId", "username", "playerToken" }` |
| `GET /api/guests/me` | başlık: `X-Player-Token` | 200 `{ "userId", "username", "guest" }` (playerToken dönmez). Anahtar geçersizse 401 `TOKEN_INVALID` |
| `PATCH /api/guests/me` | başlık: `X-Player-Token`, gövde: `{ "username": "muho" }` (2-20 karakter) | 200 `{ "userId", "username", "guest" }`. Hesap (userId, playerToken) aynı kalır |
| `GET /api/concepts` | - | 200 oynanabilir konseptlerin `ConceptView` listesi (bölüm 10) |
| `POST /api/rooms` | başlık: `X-Player-Token`. Gövde isteğe bağlı: `{ "conceptId": 5 }` (yoksa konsept rastgele). `seed` sadece hata ayıklama içindir | 201 `RoomView` (durum `LOBBY`, `privateRoom: true`). Bölüm 10 |
| `GET /api/rooms` | - | 200 katılıma açık (`LOBBY`), herkese açık odaların `RoomView` listesi. Özel odalar listelenmez |
| `POST /api/rooms/{roomId}/join` | başlık: `X-Player-Token`. `roomId` = oda kodu | 200 `RoomView`. 3. oyuncu girince durum `SETUP` olur. Bölüm 10 |
| `GET /api/rooms/{roomId}` | - | 200 `RoomView` |
| `POST /api/rooms/{roomId}/start` | başlık: `X-Player-Token`. Odanın herhangi bir oyuncusu, oda `SETUP` olmalı | 202 (gövdesiz) |
| `GET /api/rooms/{roomId}/live` | - | 200 `LiveStateView` (bağlanan veya kopup dönen istemci kendini buradan senkronlar) |
| `GET /api/rooms/{roomId}/result` | - | 200 `GameResultView` (oyun bitince). Bitmediyse 409 `GAME_NOT_FINISHED` |

Lobi uçları (`quick-join`, `lobby`, `ready`, `leave`) için bölüm 9'a, Oda Kur / Odaya Katıl için bölüm 10'a bak.

### Misafir hesabı (F11a)

- Misafir hesabı kalıcıdır: kimlik `userId` + `playerToken`, kullanıcı adı sadece görünen addır ve **tekil değildir** (aynı odada aynı ad olabilir).
- İstemci `playerToken`'ı saklar (`session.js`). Açılışta `GET /api/guests/me` ile doğrular: 200 gelirse menüye geçer (gelen `username` ile oturumu günceller), 401 gelirse oturumu silip giriş ekranını gösterir.
- "İsmini değiştir": `PATCH /api/guests/me`. Oturumdaki `username` cevaptaki değerle güncellenir.
- v2'de aynı hesap kayıtlı hesaba dönüşecek (`guest: false`); kayıtlı kullanıcı adları tekil olacak.

### RoomView

```json
{
  "roomId": 5,
  "status": "LOBBY",
  "conceptName": "Şampiyonlar Ligi",
  "startingBudget": 1000,
  "privateRoom": false,
  "players": [
    { "roomPlayerId": 11, "userId": 3, "seatNumber": 1, "username": "Kursat", "budget": 1000 }
  ]
}
```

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
      "budget": 940, "connected": true, "filledSlots": ["GK", "ST"] }
  ]
}
```

`current` ihale yokken (iki ihale arası) `null` olabilir.

### Hata biçimi

İş kuralı hataları: `{ "code": "...", "message": "..." }`.

| HTTP | code | Ne zaman |
| --- | --- | --- |
| 400 | `VALIDATION_ERROR` | Gövde var ama alan geçersiz (ör. kullanıcı adı 2-20 karakter değil) |
| 400 | `INVALID_USERNAME` | Kullanıcı adı boşluklar kırpıldıktan sonra 2-20 karakter değil |
| 401 | `TOKEN_REQUIRED` / `TOKEN_INVALID` | `X-Player-Token` yok veya geçersiz |
| 403 | `NOT_IN_ROOM` | Odanın oyuncusu değilsin |
| 404 | `ROOM_NOT_FOUND` / `GAME_NOT_STARTED` / `CONCEPT_NOT_FOUND` | Oda yok (yanlış oda kodu dahil) / oyun başlamadı / seçilen konsept yok |
| 409 | `ROOM_NOT_IN_LOBBY`, `ROOM_FULL`, `GAME_ALREADY_STARTED`, `GAME_NOT_FINISHED`, `CONCEPT_NOT_PLAYABLE` | Duruma uygun olmayan istek (`CONCEPT_NOT_PLAYABLE`: seçilen konseptin kart havuzu eksik) |
| 503 | `NO_PLAYABLE_CONCEPT` | Oynanabilir konsept yok |

Not: İstek gövdesi hiç yoksa veya bozuk JSON ise Spring'in standart 400 cevabı gelir (`timestamp`, `status`, `error`, `path`), `code` alanı olmaz.

## 4. WebSocket (STOMP)

- Bağlantı: `ws://localhost:8080/ws` (düz WebSocket, **SockJS yok**).
- CONNECT başlığı: `X-Player-Token: <playerToken>`. Geçersizse bağlantı reddedilir.
- Abonelikler:
  - `/topic/rooms/{roomId}`: oda olayları (herkese)
  - `/user/queue/bids`: sadece sana giden olaylar (`bid_rejected`, `withdraw_rejected`)
  - `/user/queue/errors`: iş kuralı hataları `{ "code", "message" }` (ör. odada değilsin)
- Göndereceğin mesajlar:
  - `/app/rooms/{roomId}/bid` gövde `{ "expectedPrice": 25, "increment": 5 }`. `expectedPrice` ekranda gördüğün güncel fiyat, `increment` 1, 5 veya 10.
  - `/app/rooms/{roomId}/withdraw` gövdesiz. Bu ihaleden çekilir, bir daha giremezsin. Lider çekilemez.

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
      "squad": [
        { "slot": "GK", "playerName": "...", "nationality": "...", "photoUrl": "...",
          "club": "...", "position": "GK", "overallRating": 84, "paidPrice": 35,
          "acquisitionType": "AUCTION" }
      ]
    }
  ]
}
```

`acquisitionType`: `AUCTION`, `TIER3_AUTO`, `U19_PENALTY`. Beraberlikte `draw: true` ve `winnerRoomPlayerIds` boş olabilir. Kazanan sırası: toplam reyting, eşitse kalan bütçe, eşitse beraberlik.

## 6. Kopma ve yeniden bağlanma

- Bağlantı kopunca (oyuncunun son WebSocket oturumu kapanınca) `player_disconnected` yayınlanır. Aktif ihalede lider değilse o ihale için çekilmiş sayılır. Lider ise teklifi geçerli kalır.
- Aynı token ile yeniden bağlanınca `player_reconnected` yayınlanır. Mevcut ihaleye giremez, sonrakilere girer.
- Dönen istemci `GET /api/rooms/{id}/live` ile kendini senkronlar.
- Kopuk oyuncular da oyun sonunda Tier 3 / U19 kartlarını alır.

## 7. Süre ayarları (sunucu tarafı)

| Ayar | Varsayılan |
| --- | --- |
| `lobby.countdown-ms` | 30000 (oda dolduktan sonra oyunun kendiliğinden başlaması) |
| `lobby.disconnect-grace-ms` | 30000 (lobide bağlantısı kopan oyuncu bu sürede dönmezse lobiden çıkarılır) |
| `auction.first-delay-ms` | 5000 (oyun başlayınca ilk ihaleye kadar) |
| `auction.next-delay-ms` | 3000 (ihaleler arası) |
| `auction.bid-timeout-ms` | 10000 (son tekliften sonra kapanış) |

## 8. Tier 3 ve U19 kuralı

22 ihaleden sonra her slot için (`GK` → `RW` sırasıyla): sabit fiyatla otomatik atama. Hücum slotları (`LW`, `ST`, `RW`) 30, diğerleri 20. Bütçesi yetiyorsa oyuncu o slotun Tier 3 kartını alır (`TIER3_AUTO`). Yetmiyorsa fiyatı 0 olan, konseptin U19 havuzundan rastgele bir ceza kartı verilir (`U19_PENALTY`). Aynı futbolcu bir kadroda iki kez bulunmaz.

## 9. Lobi (F8)

Hızlı oyun için `POST /api/rooms/quick-join`, özel oda için bölüm 10'daki uçlar kullanılır. Lobi ikisinde de aynı çalışır. Oyunu frontend başlatmaz, sunucu başlatır.

| Uç | İstek | Cevap |
| --- | --- | --- |
| `POST /api/rooms/quick-join` | başlık `X-Player-Token`, gövde yok | 200 `RoomView`. En eski açık odaya sokar (süre sınırı yok), yoksa oda kurar. Zaten bekleyen bir odadaysan o oda döner |
| `GET /api/rooms/{roomId}/lobby` | - | 200 `LobbyView` |
| `POST /api/rooms/{roomId}/ready` | başlık `X-Player-Token`. Gövde yok veya `{ "ready": true }` = hazırım, `{ "ready": false }` = iptal | 200 `LobbyView`. Odada değilsen 403 `NOT_IN_ROOM`, oyun başladıysa 409 `GAME_ALREADY_STARTED` |
| `POST /api/rooms/{roomId}/leave` | başlık `X-Player-Token`, gövde yok | 204 (gövdesiz). Oyun başlamadan her an çıkılabilir (hazır olsan da, sayaç sürse de). Odada değilsen 403 `NOT_IN_ROOM`, oyun başladıysa 409 `GAME_ALREADY_STARTED`, oda yoksa 404 `ROOM_NOT_FOUND` |

Kurallar:
- 3. oyuncu katılınca oda `SETUP` olur ve **30 sn** lobi sayacı başlar. Yeni gelen ilk boş koltuğa oturur.
- Üç oyuncu da hazır (ve bağlı) olunca oyun hemen başlar. Kimse hazır olmasa da sayaç bitince kendiliğinden başlar.
- Başlayınca herkese `game_started` gider. Frontend bu olayla arenaya geçer.
- **Lobiden çık** (`POST /leave`): oda `SETUP` ise `LOBBY`'ye döner, sayaç iptal olur, herkesin "hazır" işareti silinir. Oda boşalırsa silinir. Frontend önce `leave`'i çağırır, sonra ana menüye döner (kayıtlı oda silinir).
- **Bağlantı koparsa** (oyuncunun son WebSocket bağlantısı kapanırsa): o oyuncu `connected: false` ve `disconnectDeadlineMs` ile gelir. Oda doluysa sayaç durur (`countdownPaused: true`, `countdownDeadlineMs: null`). 30 sn içinde dönerse sayaç kaldığı yerden (en az 3 sn) devam eder. Dönmezse lobiden çıkarılır (`lobby_updated`). Kopan biri varken herkes hazır olsa da oyun başlamaz.
- **Sunucu yeniden başlayınca** (Render uyuyup uyanınca, deploy) bekleyen bütün odalar silinir. Kayıtlı oda için `GET /lobby` 404 dönerse ana menüye dönülür.

Olay: `lobby_updated` (`/topic/rooms/{roomId}`), lobi her değiştiğinde (biri katıldı, çıktı, hazır oldu, iptal etti, bağlantısı koptu veya döndü). `data` bir `LobbyView`:
```json
{
  "roomId": 5,
  "status": "SETUP",
  "conceptName": "Şampiyonlar Ligi",
  "startingBudget": 1000,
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

"Oda Kur" ile kurulan oda **özeldir**: hızlı oyun oraya kimseyi sokmaz, `GET /api/rooms` listesinde görünmez. Sadece oda kodunu (`roomId`) bilen girer. Lobi kuralları (hazır, sayaç, çıkış, kopma) bölüm 9'daki gibidir.

| Uç | İstek | Cevap |
| --- | --- | --- |
| `GET /api/concepts` | - | 200 `ConceptView` listesi: aktif ve kart havuzu eksiksiz konseptler, `conceptId` sırasıyla |
| `POST /api/rooms` | başlık `X-Player-Token`, gövde `{ "conceptId": 5 }` (yoksa konsept rastgele) | 201 `RoomView`, `privateRoom: true`. Kuran 1. koltuğa oturur. Konsept yoksa 404 `CONCEPT_NOT_FOUND`, kart havuzu eksikse 409 `CONCEPT_NOT_PLAYABLE` |
| `POST /api/rooms/{kod}/join` | başlık `X-Player-Token`, gövde yok | 200 `RoomView`. Kod yanlışsa 404 `ROOM_NOT_FOUND`, oda doluysa 409 `ROOM_FULL`, oyun başladıysa 409 `ROOM_NOT_IN_LOBBY` |

ConceptView:
```json
{ "conceptId": 5, "conceptName": "Şampiyonlar Ligi", "description": "...", "photoUrl": "..." }
```
`description` ve `photoUrl` boş (`null`) olabilir.

Kurallar:
- **Zaten o odadaysan** `join` hata vermez, odayı döner (sayfa yenilenip tekrar basılırsa sorun olmaz).
- **Başka bir lobide bekliyorsan** (hızlı oyun veya başka özel oda): Oda Kur'da veya kodla katılınca eski lobiden otomatik çıkarılırsın. Eski odadakilere normal `lobby_updated` gider. Aynı anda iki lobide olunmaz.
- `join` herkese açık odalarda da çalışır (kodu bilen her odaya girebilir).
- Frontend `privateRoom: true` ise lobide oda kodunu (`roomId`) gösterir, oyuncu kodu arkadaşlarına iletir.

Önerilen sıra: Oda Kur ekranı açılınca `GET /api/concepts` → seçilen konseptle `POST /api/rooms` → lobiye geç (bölüm 9'daki sıra). Odaya Katıl: kod girilince `POST /api/rooms/{kod}/join` → lobiye geç.