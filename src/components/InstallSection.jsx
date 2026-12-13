import { useState } from 'react';
import { isInstalled, isIos, useInstallPrompt } from '../pwa/install';

// Ayarlar'daki "Telefona yükle". Uygulama zaten ana ekrandan açıldıysa hiç görünmez.
// Android Chrome hazırsa tek tıkla yükler; değilse (iPhone, başka tarayıcı) adımları anlatır.
export default function InstallSection() {
  const { canPrompt, prompt } = useInstallPrompt();
  const [showHelp, setShowHelp] = useState(false);

  if (isInstalled()) return null;

  const onClick = () => {
    if (canPrompt) prompt();
    else setShowHelp((v) => !v);
  };

  return (
    <section className="flex flex-col gap-2" aria-labelledby="install-title">
      <button
        type="button"
        onClick={onClick}
        aria-expanded={canPrompt ? undefined : showHelp}
        className="ui-btn-secondary ui-press min-h-14 px-4 py-2 flex items-center justify-between gap-3 text-left"
      >
        <span className="flex flex-col">
          <span id="install-title" className="font-bold">
            Telefona yükle
          </span>
          <span className="ui-sub text-xs">Ana ekrandan uygulama gibi aç</span>
        </span>
        <img src="/icon-192.png" alt="" className="w-9 h-9 rounded-lg shrink-0" />
      </button>

      {showHelp && (
        <div className="ui-panel p-4 flex flex-col gap-2 text-sm leading-relaxed">
          {isIos() ? (
            <ol className="m-0 pl-5 flex flex-col gap-1">
              <li>Bu sayfayı <b>Safari</b>'de aç.</li>
              <li>Alttaki <b>Paylaş</b> butonuna dokun (yukarı ok olan kare).</li>
              <li><b>Ana Ekrana Ekle</b>'yi seç, sonra <b>Ekle</b>.</li>
            </ol>
          ) : (
            <ol className="m-0 pl-5 flex flex-col gap-1">
              <li>Bu sayfayı <b>Chrome</b>'da aç.</li>
              <li>Sağ üstteki <b>⋮</b> menüsüne dokun.</li>
              <li><b>Uygulamayı yükle</b> ya da <b>Ana ekrana ekle</b>'yi seç.</li>
            </ol>
          )}
          <p className="ui-muted text-xs m-0">
            WhatsApp gibi uygulamaların içinden açılan sayfada bu seçenek çıkmaz. Linki önce {isIos() ? 'Safari' : 'Chrome'}'da aç.
          </p>
        </div>
      )}
    </section>
  );
}
