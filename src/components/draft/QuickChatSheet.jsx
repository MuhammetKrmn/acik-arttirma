import Sheet from '../ui/Sheet';
import { QUICK_REPLIES } from '../../constants/draft';

// Hazır mesajlar. onSend(quickId) ile sunucuya gider, balon herkeste chat_message gelince çıkar.
export default function QuickChatSheet({ onSend, onClose }) {
  return (
    <Sheet title="Hızlı mesaj" onClose={onClose}>
      <div className="flex flex-col gap-2">
        {QUICK_REPLIES.map((text, quickId) => (
          <button key={text} type="button" onClick={() => onSend(quickId)} className="ui-btn-alt ui-press min-h-12 px-4 text-left font-bold">
            {text}
          </button>
        ))}
      </div>
    </Sheet>
  );
}
