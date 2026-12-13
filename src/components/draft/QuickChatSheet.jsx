import Sheet from '../ui/Sheet';
import { QUICK_REPLIES } from '../../constants/draft';

// Hazır mesajlar. Şimdilik sadece senin ekranında balon olarak görünür (backend iletmeye başlayınca herkese gidecek).
export default function QuickChatSheet({ onSend, onClose }) {
  return (
    <Sheet title="Hızlı mesaj" onClose={onClose}>
      <div className="flex flex-col gap-2">
        {QUICK_REPLIES.map((text) => (
          <button key={text} type="button" onClick={() => onSend(text)} className="ui-btn-alt ui-press min-h-12 px-4 text-left font-bold">
            {text}
          </button>
        ))}
      </div>
    </Sheet>
  );
}
