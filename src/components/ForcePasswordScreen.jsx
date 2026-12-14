import ChangePasswordForm from './account/ChangePasswordForm';

// Yönetici şifreyi sıfırladıysa (mustChangePassword) girişten sonra bu ekran açılır:
// geçici şifreyle yeni şifre belirlenmeden menüye geçilmez.
export default function ForcePasswordScreen({ session, onDone, onLogout }) {
  return (
    <div className="ui-app min-h-dvh flex items-center justify-center animate-fade-in">
      <div className="w-full max-w-md flex flex-col gap-6 px-4 py-[max(2rem,env(safe-area-inset-top))]">
        <div className="flex flex-col gap-2">
          <h1 className="ui-display text-4xl m-0">Yeni şifre belirle</h1>
          <p className="ui-muted text-sm m-0">
            Şifren sıfırlandı. Devam etmek için sana verilen geçici şifreyi ve yeni şifreni yaz.
          </p>
        </div>
        <div className="ui-panel p-5">
          <ChangePasswordForm session={session} currentLabel="Geçici şifre" submitText="Kaydet ve devam et" onDone={onDone} onAuthError={onLogout} />
        </div>
        <button type="button" onClick={onLogout} className="ui-muted text-sm font-bold underline self-center">
          Çıkış yap
        </button>
      </div>
    </div>
  );
}
