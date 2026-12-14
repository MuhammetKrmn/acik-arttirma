import { Client } from '@stomp/stompjs';
import { WS_URL } from './api';

// Tek bir STOMP bağlantısı. Lobi ve arena AYNI bağlantıyı kullanır:
// ekran değişince bağlantı kopmaz, sadece olayları dinleyen fonksiyonlar (handlers) değişir.
// Bağlantı koparsa kütüphane 3 sn'de bir yeniden bağlanır ve onConnected tekrar çağrılır
// (ekran bu anda kendini REST ile senkronlar).
// STOMP ERROR mesajının başındaki koda göre oyuncuya gösterilecek metin.
function stompErrorText(code, serverText) {
  switch (code) {
    case 'NOT_IN_ROOM':
      return 'Bu odanın oyuncusu değilsin.';
    case 'FORBIDDEN_DESTINATION':
      return 'Sunucu bağlantıyı reddetti.';
    default:
      // Token hatası gibi kodsuz mesajlarda sunucunun Türkçe metni gösterilir.
      return serverText || 'Sunucu bağlantıyı kapattı.';
  }
}

class SocketService {
  constructor() {
    this.client = null;
    this.key = null;
    this.handlers = {};
  }

  /**
   * handlers: { onRoomEvent, onPersonalEvent, onError, onConnected }
   * Aynı token ve oda için zaten bağlıysa yeniden bağlanmaz, sadece handlers'ı günceller.
   */
  connect(playerToken, roomId, handlers = {}) {
    this.handlers = handlers;
    const key = `${playerToken}|${roomId}`;
    if (this.client && this.key === key) {
      if (this.client.connected) this.handlers.onConnected?.();
      return;
    }
    this.disconnect();
    this.key = key;

    const client = new Client({
      brokerURL: WS_URL,
      connectHeaders: { 'X-Player-Token': playerToken },
      reconnectDelay: 3000,
      onConnect: () => {
        client.subscribe(`/topic/rooms/${roomId}`, (m) => this.handlers.onRoomEvent?.(JSON.parse(m.body)));
        client.subscribe('/user/queue/bids', (m) => this.handlers.onPersonalEvent?.(JSON.parse(m.body)));
        client.subscribe('/user/queue/errors', (m) => this.handlers.onError?.(JSON.parse(m.body)));
        this.handlers.onConnected?.();
      },
      // Sunucu çerçeveyi reddetti (geçersiz token, odada değilsin, izinsiz adres) ve bağlantıyı kapatıyor.
      // Tekrar bağlanmak aynı hatayı verir: döngüye girmemek için dur ve ekrana haber ver.
      onStompError: (frame) => {
        const text = frame.headers['message'] ?? '';
        console.error('STOMP hatası:', text);
        // Oda kuralları "NOT_IN_ROOM: ..." biçiminde gelir, token hatasında kod yoktur (sadece metin).
        const code = text.match(/\b([A-Z][A-Z_]{2,}):/)?.[1] ?? 'STOMP_ERROR';
        this.disconnect();
        this.handlers.onError?.({ code, message: stompErrorText(code, text), fatal: true });
      },
    });
    this.client = client;
    client.activate();
  }

  /** Ekran değişince olayları yeni ekrana yönlendirmek için. */
  setHandlers(handlers = {}) {
    this.handlers = handlers;
  }

  sendBid(roomId, expectedPrice, increment) {
    if (!this.client?.connected) return false;
    this.client.publish({
      destination: `/app/rooms/${roomId}/bid`,
      body: JSON.stringify({ expectedPrice, increment }),
    });
    return true;
  }

  sendWithdraw(roomId) {
    if (!this.client?.connected) return false;
    this.client.publish({ destination: `/app/rooms/${roomId}/withdraw` });
    return true;
  }

  /** Bütçe kartı seç (0, 1 ya da 2). Sonuç budget_card_picked olayıyla gelir. */
  sendBudgetCard(roomId, cardIndex) {
    if (!this.client?.connected) return false;
    this.client.publish({ destination: `/app/rooms/${roomId}/budget-card`, body: JSON.stringify({ cardIndex }) });
    return true;
  }

  /**
   * Sohbet: lobide { kind: 'TEXT', text }, oyunda { kind: 'QUICK', quickId } (QUICK_REPLIES sırası).
   * Mesaj ekrana burada eklenmez: sunucu chat_message olayını gönderene de yollar, ekran onu gösterir.
   */
  sendChat(roomId, message) {
    if (!this.client?.connected) return false;
    this.client.publish({ destination: `/app/rooms/${roomId}/chat`, body: JSON.stringify(message) });
    return true;
  }

  /** Sadece oyundan tamamen çıkarken (ana menüye dönüş, çıkış) çağrılır. */
  disconnect() {
    if (this.client) {
      this.client.deactivate();
      this.client = null;
      this.key = null;
    }
  }
}

export const socketService = new SocketService();