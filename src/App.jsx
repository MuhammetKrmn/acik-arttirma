import { useCallback, useEffect, useState } from 'react';
import LoginScreen from './components/LoginScreen';
import ForcePasswordScreen from './components/ForcePasswordScreen';
import MainMenu from './components/MainMenu';
import Lobby from './components/Lobby';
import DraftArena from './components/DraftArena';
import ResultScreen from './components/ResultScreen';
import { api } from './api';
import { socketService } from './SocketService.js';
import { loadActiveRoomId, loadSession, saveActiveRoomId, saveSession, sessionFrom } from './session';

// Ekranlar: login -> (password) -> menu -> lobby -> arena -> result
// password: yönetici şifreyi sıfırladıysa yeni şifre belirlenmeden menüye geçilmez.
// Sayfa yenilenirse devam eden oyuna (veya lobiye) geri dönülür.
export default function App() {
  const [session, setSession] = useState(loadSession);
  const [screen, setScreen] = useState(() => (loadSession() ? 'verify' : 'login'));
  const [room, setRoom] = useState(null); // RoomView (lobi için) veya { roomId }
  const [result, setResult] = useState(null);
  const [notice, setNotice] = useState(null); // ana menüde gösterilecek bilgi (ör. oyun iptal edildi)

  const goMenu = useCallback(() => {
    socketService.disconnect();
    saveActiveRoomId(null);
    setRoom(null);
    setResult(null);
    setNotice(null);
    setScreen('menu');
  }, []);

  // Oyun sunucuda yok ya da iptal edildi: menüye dön ve sebebini göster.
  const abandonGame = useCallback(
    (text) => {
      goMenu();
      setNotice(text);
    },
    [goMenu],
  );

  // Açılışta kayıtlı oturumu sunucuda doğrula: 200 -> menü (profil güncellenir), 401 -> giriş ekranı.
  useEffect(() => {
    if (screen !== 'verify' || !session) return undefined;
    let alive = true;
    let timer;

    const verify = async () => {
      try {
        const me = await api.getMe(session.playerToken);
        if (!alive) return;
        const updated = sessionFrom(me, session);
        saveSession(updated);
        setSession(updated);
        if (updated.mustChangePassword) setScreen('password');
        else setScreen(loadActiveRoomId() ? 'resume' : 'menu');
      } catch (err) {
        if (!alive) return;
        if (err.status === 401) {
          saveSession(null);
          saveActiveRoomId(null);
          setSession(null);
          setScreen('login');
        } else {
          timer = setTimeout(verify, 3000); // sunucu uyuyor ya da ulaşılamıyor: tekrar dene
        }
      }
    };

    verify();
    return () => {
      alive = false;
      clearTimeout(timer);
    };
  }, [screen, session]);

  // Yenilemeden sonra: kayıtlı oda hâlâ sürüyor mu?
  useEffect(() => {
    if (screen !== 'resume' || !session) return undefined;
    let alive = true;
    const roomId = loadActiveRoomId();

    (async () => {
      try {
        const lobby = await api.getLobby(roomId, session.playerToken);
        const mine = lobby.players.some((p) => p.userId === session.userId);
        if (!alive) return;
        if (!mine) {
          goMenu();
        } else if (lobby.status === 'LOBBY' || lobby.status === 'SETUP') {
          setRoom({
            roomId,
            status: lobby.status,
            conceptName: lobby.conceptName,
            privateRoom: lobby.privateRoom,
            players: lobby.players,
          });
          setScreen('lobby');
        } else if (lobby.status === 'CANCELLED') {
          abandonGame('Önceki oyunun iptal edildi.');
        } else if (lobby.status === 'FINISHED') {
          const res = await api.getResult(roomId, session.playerToken);
          if (!alive) return;
          setResult(res);
          setScreen('result');
        } else {
          setRoom({ roomId });
          setScreen('arena');
        }
      } catch {
        if (alive) goMenu();
      }
    })();

    return () => {
      alive = false;
    };
  }, [screen, session, goMenu, abandonGame]);

  // Giriş, kayıt ya da misafir girişi: AuthResponse ile oturumu kur.
  const handleLoggedIn = (auth) => {
    const s = sessionFrom(auth);
    saveSession(s);
    setSession(s);
    setScreen(s.mustChangePassword ? 'password' : 'menu');
    // Giriş cevabında avatar yok: profili arkadan çekip oturumu tamamla.
    api
      .getMe(s.playerToken)
      .then((me) => {
        const full = sessionFrom(me, s);
        saveSession(full);
        setSession((cur) => (cur?.playerToken === s.playerToken ? full : cur));
      })
      .catch(() => {});
  };

  const handleLogout = useCallback(() => {
    socketService.disconnect();
    saveSession(null);
    saveActiveRoomId(null);
    setSession(null);
    setRoom(null);
    setScreen('login');
  }, []);

  // Ayarlar'dan dönen Profile (nickname, hesabı kaydet, şifre) ile oturumu güncelle.
  const handleProfile = useCallback(
    (profile) => {
      const updated = sessionFrom(profile, session);
      saveSession(updated);
      setSession(updated);
    },
    [session],
  );

  const handlePasswordSet = (profile) => {
    handleProfile(profile);
    setScreen(loadActiveRoomId() ? 'resume' : 'menu');
  };

  const handleJoined = (roomView) => {
    saveActiveRoomId(roomView.roomId);
    setRoom(roomView);
    setScreen('lobby');
  };

  // Lobideki son oyuncu listesi (avatarId'ler dahil) arenaya ve sonuç ekranına taşınır.
  const handleGameStarted = useCallback((players) => {
    if (players) setRoom((r) => (r ? { ...r, players } : r));
    setScreen('arena');
  }, []);

  const handleFinished = useCallback((res) => {
    setResult(res);
    setScreen('result');
  }, []);

  if (!session || screen === 'login') return <LoginScreen onLoggedIn={handleLoggedIn} />;

  if (screen === 'password') {
    return <ForcePasswordScreen session={session} onDone={handlePasswordSet} onLogout={handleLogout} />;
  }

  if (screen === 'resume' || screen === 'verify') {
    return (
      <div className="ui-app min-h-dvh flex items-center justify-center" role="status">
        <p className="ui-muted font-bold uppercase tracking-widest text-sm">Yükleniyor...</p>
      </div>
    );
  }

  if (screen === 'lobby' && room) {
    return <Lobby session={session} room={room} onGameStarted={handleGameStarted} onLeave={goMenu} />;
  }
  if (screen === 'arena' && room) {
    return (
      <DraftArena session={session} room={room} onFinished={handleFinished} onAbandoned={abandonGame} />
    );
  }
  if (screen === 'result' && result) {
    return <ResultScreen result={result} session={session} roomPlayers={room?.players} onBackToMenu={goMenu} />;
  }
  return (
    <MainMenu
      session={session}
      notice={notice}
      onDismissNotice={() => setNotice(null)}
      onJoined={handleJoined}
      onLogout={handleLogout}
      onProfile={handleProfile}
    />
  );
}