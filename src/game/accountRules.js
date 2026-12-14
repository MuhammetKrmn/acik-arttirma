// Hesap kuralları: backend'deki AccountRules ile aynı (docs/olay-sozlesmesi.md bölüm 12).
// Sunucu yine kontrol eder; bunlar sadece butonu erken kapatmak ve ipucu göstermek için.
export const NAME_MIN = 3;
export const NAME_MAX = 20;
export const NICK_MIN = 2;
export const NICK_MAX = 20;
export const PASSWORD_MIN = 8;
export const PASSWORD_MAX = 72;

const NAME_RE = /^[A-Za-z0-9_]{3,20}$/;
const GUEST_NAME_RE = /^[mM]\d{8}$/; // misafirlere ayrılmış
const EMAIL_RE = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

export const isValidName = (name) => NAME_RE.test(name) && !GUEST_NAME_RE.test(name);
export const isValidNickname = (nick) => nick.trim().length >= NICK_MIN && nick.trim().length <= NICK_MAX;
export const isValidEmail = (email) => EMAIL_RE.test(email.trim());
export const isValidPassword = (pw) => pw.length >= PASSWORD_MIN && pw.length <= PASSWORD_MAX;

/** İsim kutusunun altındaki ipucu: yazarken neyin yanlış olduğunu söyler. */
export function nameHint(name) {
  if (!name) return null;
  if (GUEST_NAME_RE.test(name)) return 'Bu biçim misafir hesaplarına ayrılmış.';
  if (/[^A-Za-z0-9_]/.test(name)) return 'Sadece İngilizce harf, rakam ve _ kullanılabilir (ç, ş, boşluk olmaz).';
  if (name.length < NAME_MIN) return `En az ${NAME_MIN} karakter.`;
  return null;
}

// Hesap hataları (giriş, kayıt, profil). Bilinmeyen kodda sunucunun Türkçe mesajı gösterilir.
const ACCOUNT_ERRORS = {
  INVALID_CREDENTIALS: 'E-posta ya da şifre yanlış.',
  NAME_TAKEN: 'Bu isim alınmış, başka bir isim dene.',
  EMAIL_TAKEN: 'Bu e-postayla kayıtlı bir hesap var. Giriş yapmayı dene.',
  INVALID_NAME: 'İsim 3-20 karakter olmalı, sadece harf, rakam ve _ içerebilir.',
  INVALID_USERNAME: 'Nickname 2-20 karakter olmalı.',
  INVALID_EMAIL: 'Geçerli bir e-posta adresi gir.',
  INVALID_PASSWORD: 'Şifre en az 8 karakter olmalı.',
  WRONG_PASSWORD: 'Mevcut şifren yanlış.',
  ALREADY_REGISTERED: 'Bu hesap zaten kayıtlı.',
  NOT_REGISTERED: 'Misafir hesabında şifre yok. Önce hesabını kaydet.',
  RATE_LIMITED: 'Çok sık denedin. Bir dakika bekleyip tekrar dene.',
};
export const accountErrorText = (err) => ACCOUNT_ERRORS[err.code] ?? err.message;
