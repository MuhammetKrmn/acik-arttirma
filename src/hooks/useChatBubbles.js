import { useCallback, useEffect, useRef, useState } from 'react';
import { BUBBLE_MS } from '../constants/draft';

// Oyuncuların yanında çıkan konuşma balonlarını yönetir.
// messages: { [roomPlayerId]: { id, text } }
// Balonlar sunucudan gelen chat_message olayıyla gösterilir (kendi mesajın da dahil).
export default function useChatBubbles() {
  const [messages, setMessages] = useState({});
  const timersRef = useRef({});

  // Bir oyuncunun yanında balon göster, BUBBLE_MS sonra sil
  const showMessage = useCallback((playerId, text) => {
    clearTimeout(timersRef.current[playerId]);
    setMessages((prev) => ({
      ...prev,
      [playerId]: { id: `${Date.now()}-${Math.random()}`, text },
    }));
    timersRef.current[playerId] = setTimeout(() => {
      setMessages((prev) => {
        const next = { ...prev };
        delete next[playerId];
        return next;
      });
    }, BUBBLE_MS);
  }, []);

  // Sayfadan çıkınca bekleyen zamanlayıcıları temizle
  useEffect(() => {
    const timers = timersRef.current;
    return () => Object.values(timers).forEach(clearTimeout);
  }, []);

  return { messages, showMessage };
}
