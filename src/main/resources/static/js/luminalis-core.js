/* ==========================================================================
   Luminalis ortak tarayıcı kodu: profil, günün kartı, numeroloji, harita çizimi
   ========================================================================== */
window.Luminalis = (function () {
  const PROFILE_KEY = "luminalis_profile_v1";
  const STREAK_KEY = "luminalis_streak_v1";
  const MOOD_KEY = "luminalis_moods_v1";

  const SIGNS = [
    { id: "aries", name: "Koç", symbol: "♈", element: "Ateş", modality: "Öncü", dates: "21 Mart – 19 Nisan", startDeg: 0 },
    { id: "taurus", name: "Boğa", symbol: "♉", element: "Toprak", modality: "Sabit", dates: "20 Nisan – 20 Mayıs", startDeg: 30 },
    { id: "gemini", name: "İkizler", symbol: "♊", element: "Hava", modality: "Değişken", dates: "21 Mayıs – 20 Haziran", startDeg: 60 },
    { id: "cancer", name: "Yengeç", symbol: "♋", element: "Su", modality: "Öncü", dates: "21 Haziran – 22 Temmuz", startDeg: 90 },
    { id: "leo", name: "Aslan", symbol: "♌", element: "Ateş", modality: "Sabit", dates: "23 Temmuz – 22 Ağustos", startDeg: 120 },
    { id: "virgo", name: "Başak", symbol: "♍", element: "Toprak", modality: "Değişken", dates: "23 Ağustos – 22 Eylül", startDeg: 150 },
    { id: "libra", name: "Terazi", symbol: "♎", element: "Hava", modality: "Öncü", dates: "23 Eylül – 22 Ekim", startDeg: 180 },
    { id: "scorpio", name: "Akrep", symbol: "♏", element: "Su", modality: "Sabit", dates: "23 Ekim – 21 Kasım", startDeg: 210 },
    { id: "sagittarius", name: "Yay", symbol: "♐", element: "Ateş", modality: "Değişken", dates: "22 Kasım – 21 Aralık", startDeg: 240 },
    { id: "capricorn", name: "Oğlak", symbol: "♑", element: "Toprak", modality: "Öncü", dates: "22 Aralık – 19 Ocak", startDeg: 270 },
    { id: "aquarius", name: "Kova", symbol: "♒", element: "Hava", modality: "Sabit", dates: "20 Ocak – 18 Şubat", startDeg: 300 },
    { id: "pisces", name: "Balık", symbol: "♓", element: "Su", modality: "Değişken", dates: "19 Şubat – 20 Mart", startDeg: 330 },
  ];

  const MONTHS_TR = ["Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran", "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık"];
  const MONTHS_SHORT = ["Oca", "Şub", "Mar", "Nis", "May", "Haz", "Tem", "Ağu", "Eyl", "Eki", "Kas", "Ara"];

  // HTML özel karakterlerini temizler (DOM XSS koruması)
  function esc(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  // Metinden sabit bir tam sayı üretir (sayfa yenilense de aynı gün/kişi aynı sonucu alır)
  function hashStr(metin) {
    let toplam = 7;
    for (let i = 0; i < metin.length; i++) {
      toplam = (toplam * 31 + metin.charCodeAt(i)) % 1000000;
    }
    return Math.abs(toplam);
  }

  function todayKey(d = new Date()) {
    return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
  }

  function signFromDate(dateStr) {
    if (!dateStr || dateStr.length < 10) return SIGNS[1];
    const m = parseInt(dateStr.slice(5, 7), 10);
    const d = parseInt(dateStr.slice(8, 10), 10);
    if ((m === 3 && d >= 21) || (m === 4 && d <= 19)) return SIGNS[0];
    if ((m === 4 && d >= 20) || (m === 5 && d <= 20)) return SIGNS[1];
    if ((m === 5 && d >= 21) || (m === 6 && d <= 20)) return SIGNS[2];
    if ((m === 6 && d >= 21) || (m === 7 && d <= 22)) return SIGNS[3];
    if ((m === 7 && d >= 23) || (m === 8 && d <= 22)) return SIGNS[4];
    if ((m === 8 && d >= 23) || (m === 9 && d <= 22)) return SIGNS[5];
    if ((m === 9 && d >= 23) || (m === 10 && d <= 22)) return SIGNS[6];
    if ((m === 10 && d >= 23) || (m === 11 && d <= 21)) return SIGNS[7];
    if ((m === 11 && d >= 22) || (m === 12 && d <= 21)) return SIGNS[8];
    if ((m === 12 && d >= 22) || (m === 1 && d <= 19)) return SIGNS[9];
    if ((m === 1 && d >= 20) || (m === 2 && d <= 18)) return SIGNS[10];
    return SIGNS[11];
  }

  function signById(idOrName) {
    const low = String(idOrName || "taurus").trim().toLocaleLowerCase("tr-TR");
    return SIGNS.find(s => s.id === low || s.name.toLocaleLowerCase("tr-TR") === low) || SIGNS[1];
  }

  // Giriş yapan hesabın e-postası; giriş yoksa boş (layout.html içindeki meta etiketinden gelir)
  const OTURUM = document.querySelector('meta[name="oturum"]')?.content || "";

  function getProfile() {
    try {
      const raw = localStorage.getItem(PROFILE_KEY);
      if (raw) {
        const p = JSON.parse(raw);
        // Tarayıcıdaki bilgi başka bir hesaba aitse veya çıkış yapıldıysa gösterme
        if (p && p.owner !== OTURUM) {
          if (!OTURUM) localStorage.removeItem(PROFILE_KEY);
        } else if (p && p.birthDate) {
          if (!p.sunSign) p.sunSign = signFromDate(p.birthDate).id;
          return p;
        }
      }
    } catch (e) {}
    return {
      name: "",
      birthDate: "1996-05-05",
      birthTime: "14:30",
      birthPlace: "İstanbul",
      sunSign: "taurus",
      isCustom: false,
    };
  }

  function saveProfile(partial) {
    const cur = getProfile();
    const next = Object.assign({}, cur, { isCustom: true }, partial, { owner: OTURUM });
    if (next.birthDate) next.sunSign = signFromDate(next.birthDate).id;
    try {
      localStorage.setItem(PROFILE_KEY, JSON.stringify(next));
    } catch (e) {}
    return next;
  }

  // Giriş yapıldıysa ve tarayıcıda bu hesabın bilgisi yoksa sunucudan alır. Yeni bilgi yazdıysa true döner.
  async function syncAccount() {
    if (!OTURUM) return false;
    try {
      const kayit = JSON.parse(localStorage.getItem(PROFILE_KEY) || "null");
      if (kayit && kayit.owner === OTURUM) return false;
      const res = await fetch("/api/auth/me");
      if (!res.ok) return false;
      const me = await res.json();
      const b = me.birthInfo || {};
      const bilgi = { name: me.name || "", isCustom: Boolean(b.date) };
      if (b.date) bilgi.birthDate = b.date;
      if (b.time) bilgi.birthTime = b.time;
      if (b.place) bilgi.birthPlace = b.place;
      saveProfile(bilgi);
      return JSON.parse(localStorage.getItem(PROFILE_KEY) || "{}").owner === OTURUM;
    } catch (e) {
      return false;
    }
  }

  // ---------- GÜNÜN KARTI VE SERİ ----------
  const DAILY_CARDS = [
    { name: "Güneş", theme: "Neşe ve başarı", affirmation: "Bugün iyi bir gün olabilir.", tip: "Ertelediğin bir fikri birine anlat." },
    { name: "Yıldız", theme: "Umut", affirmation: "Her şey yoluna girecek.", tip: "Aklına gelen fikri bir yere yaz." },
    { name: "Büyücü", theme: "Başlamak", affirmation: "Elimde gereken her şey var.", tip: "Tek bir hedef seç, ilk adımını bugün at." },
    { name: "Başrahibe", theme: "Sezgi", affirmation: "İlk hissime güveniyorum.", tip: "Acele karar verme, biraz izle." },
    { name: "İmparatoriçe", theme: "Bolluk", affirmation: "Emeğimin karşılığını alıyorum.", tip: "Bugün kendine küçük bir güzellik yap." },
    { name: "Güç", theme: "Sakin kalmak", affirmation: "Zor bir gün olsa da başa çıkarım.", tip: "Sinirlendiğinde hemen cevap verme." },
    { name: "Kader Çarkı", theme: "Şans", affirmation: "Yeniliğe açığım.", tip: "Beklemediğin bir teklif gelirse düşün." },
    { name: "Denge", theme: "Orta yol", affirmation: "Acele etmiyorum.", tip: "İki seçenek arasında kaldıysan ortasını bul." },
    { name: "Dünya", theme: "Tamamlamak", affirmation: "Başladığımı bitiriyorum.", tip: "Yarım kalan bir işi bugün bitir." },
    { name: "Savaş Arabası", theme: "Odaklanmak", affirmation: "Yolumdan şaşmıyorum.", tip: "Tek bir işe odaklan, gerisini yarına bırak." },
  ];

  function getDailyCardState(signId) {
    const today = todayKey();
    const seed = hashStr(`${today}-${signId || "taurus"}`);
    const card = DAILY_CARDS[seed % DAILY_CARDS.length];
    let streak = { count: 0, lastDate: "" };
    try {
      streak = JSON.parse(localStorage.getItem(STREAK_KEY) || '{"count":0,"lastDate":""}');
    } catch (e) {}
    return { card, drawnToday: streak.lastDate === today, streakCount: streak.count || 0 };
  }

  function markDailyCardDrawn() {
    const today = todayKey();
    const y = new Date(Date.now() - 86400000);
    const yesterday = todayKey(y);
    let streak = { count: 0, lastDate: "" };
    try {
      streak = JSON.parse(localStorage.getItem(STREAK_KEY) || '{"count":0,"lastDate":""}');
    } catch (e) {}
    if (streak.lastDate === today) return streak.count;
    const nextCount = streak.lastDate === yesterday ? (streak.count || 0) + 1 : 1;
    const next = { count: nextCount, lastDate: today };
    try { localStorage.setItem(STREAK_KEY, JSON.stringify(next)); } catch (e) {}
    return nextCount;
  }

  // ---------- GÜNLÜK ÖNERİLER ----------
  const DOS_BY_EL = {
    "Ateş": ["Ertelediğin telefonu et", "Aklına gelen fikri bir yere yaz", "Yarım saat yürü"],
    "Toprak": ["Yapılacaklar listeni kısalt", "Yarım kalan bir işi bitir", "Öğün atlama, ara ver"],
    "Hava": ["Konuşman gereken kişiyle konuş", "20 dakika kitap oku", "Bir arkadaşının fikrini sor"],
    "Su": ["Önemli kararı bir gün beklet", "Sevdiğin birine mesaj at", "Bu gece erken yat"],
  };
  const DONTS_BY_EL = {
    "Ateş": ["Sinirliyken cevap yazma", "Aynı anda beş işe başlama"],
    "Toprak": ["Haklı çıkmak için inat etme", "Mükemmel olsun diye işi erteleme"],
    "Hava": ["Aynı konuyu tekrar tekrar düşünme", "Dedikoduya karışma"],
    "Su": ["Herkesin derdini üstlenme", "Kırıldıysan içine atma"],
  };

  function getDailyFlowAndDos(signId, moonElement) {
    const sign = signById(signId);
    const el = moonElement || sign.element;
    const seed = hashStr(`${todayKey()}-${sign.id}`);
    const morning = 58 + (seed % 34);
    const afternoon = 56 + (Math.floor(seed / 7) % 36);
    const evening = 60 + (Math.floor(seed / 19) % 32);
    return {
      dos: DOS_BY_EL[el] || DOS_BY_EL["Toprak"],
      donts: DONTS_BY_EL[el] || DONTS_BY_EL["Toprak"],
      flow: [
        { slot: "Sabah", hours: "07:00 – 12:00", score: morning, note: morning >= 75 ? "Zor işini sabaha koy." : "Güne yavaş başla." },
        { slot: "Öğle", hours: "12:00 – 17:00", score: afternoon, note: afternoon >= 75 ? "Toplantı ve görüşme için iyi saatler." : "Ara vermeyi unutma." },
        { slot: "Akşam", hours: "17:00 – 23:00", score: evening, note: evening >= 75 ? "Dışarı çıkmak için güzel bir akşam." : "Evde dinlen." },
      ],
    };
  }

  // ---------- RUH HALİ KAYDI ----------
  function getMoodLogs() {
    try { return JSON.parse(localStorage.getItem(MOOD_KEY) || "[]"); } catch (e) { return []; }
  }
  function saveMoodLog(mood, moonPhaseName) {
    const today = todayKey();
    const list = getMoodLogs().filter(x => x.date !== today);
    list.unshift({ date: today, mood, moonPhase: moonPhaseName || "Ay Evresi" });
    const trimmed = list.slice(0, 30);
    try { localStorage.setItem(MOOD_KEY, JSON.stringify(trimmed)); } catch (e) {}
    return trimmed;
  }

  // ---------- AYNI BURÇTAN ÜNLÜLER ----------
  const CELEBRITIES = {
    aries: [{ name: "Lady Gaga", role: "Şarkıcı", trait: "Doğum günü: 28 Mart" }, { name: "Leonardo da Vinci", role: "Ressam", trait: "Doğum günü: 15 Nisan" }, { name: "Emma Watson", role: "Oyuncu", trait: "Doğum günü: 15 Nisan" }],
    taurus: [{ name: "Adele", role: "Şarkıcı", trait: "Doğum günü: 5 Mayıs" }, { name: "David Beckham", role: "Futbolcu", trait: "Doğum günü: 2 Mayıs" }, { name: "Audrey Hepburn", role: "Oyuncu", trait: "Doğum günü: 4 Mayıs" }],
    gemini: [{ name: "Angelina Jolie", role: "Oyuncu", trait: "Doğum günü: 4 Haziran" }, { name: "Johnny Depp", role: "Oyuncu", trait: "Doğum günü: 9 Haziran" }, { name: "Marilyn Monroe", role: "Oyuncu", trait: "Doğum günü: 1 Haziran" }],
    cancer: [{ name: "Frida Kahlo", role: "Ressam", trait: "Doğum günü: 6 Temmuz" }, { name: "Tom Hanks", role: "Oyuncu", trait: "Doğum günü: 9 Temmuz" }, { name: "Selena Gomez", role: "Şarkıcı", trait: "Doğum günü: 22 Temmuz" }],
    leo: [{ name: "Barack Obama", role: "Siyasetçi", trait: "Doğum günü: 4 Ağustos" }, { name: "Jennifer Lopez", role: "Şarkıcı", trait: "Doğum günü: 24 Temmuz" }, { name: "Coco Chanel", role: "Modacı", trait: "Doğum günü: 19 Ağustos" }],
    virgo: [{ name: "Beyoncé", role: "Şarkıcı", trait: "Doğum günü: 4 Eylül" }, { name: "Keanu Reeves", role: "Oyuncu", trait: "Doğum günü: 2 Eylül" }, { name: "Zendaya", role: "Oyuncu", trait: "Doğum günü: 1 Eylül" }],
    libra: [{ name: "Will Smith", role: "Oyuncu", trait: "Doğum günü: 25 Eylül" }, { name: "Bella Hadid", role: "Model", trait: "Doğum günü: 9 Ekim" }, { name: "John Lennon", role: "Müzisyen", trait: "Doğum günü: 9 Ekim" }],
    scorpio: [{ name: "Leonardo DiCaprio", role: "Oyuncu", trait: "Doğum günü: 11 Kasım" }, { name: "Marie Curie", role: "Bilim insanı", trait: "Doğum günü: 7 Kasım" }, { name: "Pablo Picasso", role: "Ressam", trait: "Doğum günü: 25 Ekim" }],
    sagittarius: [{ name: "Taylor Swift", role: "Şarkıcı", trait: "Doğum günü: 13 Aralık" }, { name: "Brad Pitt", role: "Oyuncu", trait: "Doğum günü: 18 Aralık" }, { name: "Walt Disney", role: "Yapımcı", trait: "Doğum günü: 5 Aralık" }],
    capricorn: [{ name: "Michelle Obama", role: "Avukat, yazar", trait: "Doğum günü: 17 Ocak" }, { name: "Denzel Washington", role: "Oyuncu", trait: "Doğum günü: 28 Aralık" }, { name: "Isaac Newton", role: "Fizikçi", trait: "Doğum günü: 4 Ocak" }],
    aquarius: [{ name: "Oprah Winfrey", role: "Sunucu", trait: "Doğum günü: 29 Ocak" }, { name: "Cristiano Ronaldo", role: "Futbolcu", trait: "Doğum günü: 5 Şubat" }, { name: "Wolfgang A. Mozart", role: "Besteci", trait: "Doğum günü: 27 Ocak" }],
    pisces: [{ name: "Albert Einstein", role: "Fizikçi", trait: "Doğum günü: 14 Mart" }, { name: "Rihanna", role: "Şarkıcı", trait: "Doğum günü: 20 Şubat" }, { name: "Steve Jobs", role: "Apple'ın kurucusu", trait: "Doğum günü: 24 Şubat" }],
  };

  // ---------- NUMEROLOJİ ----------
  function reduceNum(n) {
    let v = Math.abs(Math.floor(n));
    while (v > 9 && v !== 11 && v !== 22 && v !== 33) {
      v = String(v).split("").reduce((a, b) => a + Number(b), 0);
    }
    return v || 1;
  }

  const LETTER_MAP = {
    a:1,j:1,s:1,ş:1, b:2,k:2,t:2, c:3,ç:3,l:3,u:3,ü:3, d:4,m:4,v:4,
    e:5,n:5,w:5, f:6,o:6,ö:6,x:6, g:7,ğ:7,p:7,y:7, h:8,q:8,z:8, i:9,ı:9,r:9
  };

  const NUM_MEANINGS = {
    1: { title: "Başlatan", keywords: ["Bağımsız", "Cesur", "Üretken"], text: "Kendi işini kendin görmeyi seversin. Beklemek yerine ilk adımı sen atarsın." },
    2: { title: "Arabulucu", keywords: ["Anlayışlı", "Uyumlu", "Sabırlı"], text: "İnsanlarla kolay anlaşırsın. Kavga eden iki kişinin arasını çoğu zaman sen bulursun." },
    3: { title: "Konuşkan", keywords: ["Neşeli", "Üretken", "Sosyal"], text: "Anlatmayı, yazmayı, güldürmeyi seversin. Kalabalık seni yormaz." },
    4: { title: "Düzenli", keywords: ["Çalışkan", "Güvenilir", "Sabırlı"], text: "Planlı çalışırsın ve başladığın işi bitirirsin. İnsanlar sana güvenir." },
    5: { title: "Gezgin", keywords: ["Meraklı", "Hareketli", "Özgür"], text: "Aynı yerde uzun süre duramazsın. Yeni insanlar ve yeni yerler sana iyi gelir." },
    6: { title: "Kollayan", keywords: ["Sorumlu", "Sevecen", "Titiz"], text: "Ailen ve arkadaşların senin için önce gelir. Ara sıra kendine de vakit ayır." },
    7: { title: "Araştıran", keywords: ["Meraklı", "Sakin", "Dikkatli"], text: "Bir konunun aslını öğrenmeden rahat etmezsin. Yalnız kalmak sana iyi gelir." },
    8: { title: "Yöneten", keywords: ["Hırslı", "Pratik", "Güçlü"], text: "Para ve iş konularında iyisin. Sorumluluk almaktan çekinmezsin." },
    9: { title: "Paylaşan", keywords: ["Cömert", "Merhametli", "Geniş görüşlü"], text: "Başkalarına yardım etmek seni mutlu eder. Bitmesi gereken şeyleri bırakmakta zorlanabilirsin." },
    11: { title: "Sezgileri güçlü (11)", keywords: ["Sezgisel", "Duyarlı", "Hayalci"], text: "İnsanların ne hissettiğini çabuk anlarsın. 11, numerolojide tek haneye indirilmeyen özel sayılardan biridir." },
    22: { title: "Kuran (22)", keywords: ["Planlı", "Kararlı", "Büyük düşünen"], text: "Büyük bir fikri alıp gerçeğe çevirebilirsin. 22, numerolojide tek haneye indirilmeyen özel sayılardan biridir." },
    33: { title: "Öğreten (33)", keywords: ["Sevecen", "Sabırlı", "Yol gösteren"], text: "Bildiğini başkasına anlatmayı seversin. 33, numerolojide tek haneye indirilmeyen özel sayılardan biridir." },
  };

  function calcNumerology(birthDate, fullName) {
    const cleanDate = (birthDate || "1996-05-05").slice(0, 10);
    const digits = cleanDate.replace(/\D/g, "").split("").map(Number);
    const lifePath = reduceNum(digits.reduce((a, b) => a + b, 0));

    const month = parseInt(cleanDate.slice(5, 7), 10) || 5;
    const day = parseInt(cleanDate.slice(8, 10), 10) || 5;
    const curYear = new Date().getFullYear();
    const personalYear = reduceNum(day + month + String(curYear).split("").reduce((a, b) => a + Number(b), 0));
    const birthDayNum = reduceNum(day);

    const lowName = String(fullName || "Luminalis").toLocaleLowerCase("tr-TR");
    let exprSum = 0;
    for (const ch of lowName) {
      if (LETTER_MAP[ch]) exprSum += LETTER_MAP[ch];
    }
    const expression = reduceNum(exprSum || lifePath);

    return {
      lifePath,
      personalYear,
      birthDayNum,
      expression,
      lifePathInfo: NUM_MEANINGS[lifePath] || NUM_MEANINGS[1],
      personalYearInfo: NUM_MEANINGS[personalYear] || NUM_MEANINGS[1],
      expressionInfo: NUM_MEANINGS[expression] || NUM_MEANINGS[1],
    };
  }

  // ---------- ENERJİ TİPİ VE BİYORİTİM ----------
  const HD_PROFILES = [
    { type: "Jeneratör", strategy: "Gelen teklife cevap vermek", authority: "Bedeninin evet ya da hayır demesi", profile: "2/4", signature: "İşinden memnun olmak", notSelfTheme: "Bıkkınlık", summary: "Sevdiğin işi yaparken kolay yorulmazsın. Bir şeye içinden evet gelmiyorsa zorlama.", strengths: ["Uzun süre çalışabilmek", "Bir işte ustalaşmak", "Sabır"] },
    { type: "Manifesting Jeneratör", strategy: "Cevap ver, haber ver, başla", authority: "Karar vermeden önce bir gün beklemek", profile: "3/5", signature: "Hızlı ilerlemek", notSelfTheme: "Sabırsızlık", summary: "Çabuk öğrenirsin ve birden fazla işi birlikte yürütebilirsin. Sıkıldığında yön değiştirmen normal.", strengths: ["Çabuk öğrenmek", "Kısa yolu bulmak", "Çok yönlü olmak"] },
    { type: "Projektör", strategy: "Davet edilmeyi beklemek", authority: "İlk anda içine doğan his", profile: "4/6", signature: "Fark edilmek", notSelfTheme: "Kırgınlık", summary: "İnsanları iyi tanırsın ve doğru yönlendirirsin. Çok çalışmaktan çok doğru yerde olmak sana kazandırır.", strengths: ["İyi gözlem", "İnsan tanımak", "Yol göstermek"] },
    { type: "Manifestör", strategy: "Başlamadan önce haber vermek", authority: "Gerçekten isteyip istemediğin", profile: "5/1", signature: "Rahat bırakılmak", notSelfTheme: "Öfke", summary: "Yeni işleri başlatmayı seversin. Yakınlarına önceden haber verirsen daha az sorun yaşarsın.", strengths: ["İlk adımı atmak", "Bağımsızlık", "Zor anda karar verebilmek"] },
    { type: "Reflektör", strategy: "Büyük kararlarda bir ay beklemek", authority: "Zaman geçtikçe netleşen fikir", profile: "6/2", signature: "Şaşırmak", notSelfTheme: "Hayal kırıklığı", summary: "Bulunduğun ortamdan çok etkilenirsin. Yanında iyi hissettiğin insanları seç.", strengths: ["Anlayış", "Tarafsızlık", "İyi gözlem"] },
  ];

  function getHumanDesign(birthDate, sunSignId) {
    const seed = hashStr(`hd-${birthDate || "1996-05-05"}-${sunSignId || "taurus"}`);
    const b = seed % 100;
    if (b < 36) return HD_PROFILES[0];
    if (b < 66) return HD_PROFILES[1];
    if (b < 86) return HD_PROFILES[2];
    if (b < 96) return HD_PROFILES[3];
    return HD_PROFILES[4];
  }

  function getBiorhythm(birthDate, days = 7) {
    const birth = new Date(`${(birthDate || "1996-05-05").slice(0, 10)}T12:00:00Z`);
    const safeBirth = isNaN(birth.getTime()) ? new Date("1996-05-05T12:00:00Z") : birth;
    const today = new Date();
    const out = [];
    for (let i = 0; i < days; i++) {
      const target = new Date(today.getFullYear(), today.getMonth(), today.getDate() + i, 12, 0, 0);
      const diff = (target.getTime() - safeBirth.getTime()) / 86400000;
      const pct = (p) => Math.round(((Math.sin((2 * Math.PI * diff) / p) + 1) / 2) * 100);
      const physical = pct(23), emotional = pct(28), intellectual = pct(33);
      out.push({
        label: i === 0 ? "Bugün" : `${target.getDate()} ${MONTHS_SHORT[target.getMonth()]}`,
        physical, emotional, intellectual,
        average: Math.round((physical + emotional + intellectual) / 3),
      });
    }
    return out;
  }

  // ---------- MELEK SAYILARI ----------
  const ANGEL_NUMBERS = [
    { number: "000", title: "Yeni başlangıç", theme: "Başlangıç", meaning: "Bir dönem kapanıyor, yenisi başlıyor.", love: "Eskiyi düşünmeyi bırak, yeni birine şans ver.", career: "Yeni bir iş ya da fikir için uygun zaman.", affirmation: "Yeniden başlayabilirim." },
    { number: "111", title: "Ne istediğine dikkat et", theme: "Odak", meaning: "Son günlerde en çok neyi düşünüyorsan ona yöneliyorsun.", love: "Ne istediğini açık söyle.", career: "Beklettiğin başvuruyu yap.", affirmation: "Ne istediğimi biliyorum." },
    { number: "222", title: "Sabret", theme: "Denge", meaning: "İşler yavaş ilerliyor gibi görünse de yolunda.", love: "Karşılıklı anlayış artıyor, küslük varsa barışabilirsiniz.", career: "Tek başına uğraşma, yardım iste.", affirmation: "Acele etmiyorum." },
    { number: "333", title: "Kendini anlat", theme: "İfade", meaning: "Söylemek isteyip sustuğun şeyi söylemenin zamanı.", love: "Duygularını içinde tutma.", career: "Sunum, yazı ve görüşmeler için iyi bir dönem.", affirmation: "Düşündüğümü söylüyorum." },
    { number: "444", title: "Emeğin boşa gitmiyor", theme: "Güven", meaning: "Kurduğun düzen işe yarıyor, devam et.", love: "Güvene dayalı, uzun süreli ilişki.", career: "Planlı çalış, bütçeni kontrol et.", affirmation: "Sağlam adımlar atıyorum." },
    { number: "555", title: "Değişiklik var", theme: "Değişim", meaning: "Yakında bir şeyler değişebilir. Direnmek yerine nasıl uyum sağlayacağını düşün.", love: "İlişkide alışkanlıkların dışına çıkın.", career: "Yeni görev, yeni iş ya da taşınma gündeme gelebilir.", affirmation: "Değişimden korkmuyorum." },
    { number: "666", title: "Biraz dinlen", theme: "Dinlenme", meaning: "Para ya da işi fazla kafaya takmış olabilirsin.", love: "Önce kendine iyi bak.", career: "Çalışma saatlerini azalt, ara ver.", affirmation: "Dinlenmek hakkım." },
    { number: "777", title: "Şans", theme: "Şans", meaning: "Güzel tesadüflere açık ol.", love: "Beklemediğin biriyle tanışabilirsin.", career: "Araştırdığın konu işine yarayacak.", affirmation: "İçimden gelene güveniyorum." },
    { number: "888", title: "Para ve kazanç", theme: "Kazanç", meaning: "Verdiğin emeğin karşılığını almaya başlıyorsun.", love: "Birbirinize karşı cömert olduğunuz bir dönem.", career: "Zam, yeni iş ya da ek gelir konuşulabilir.", affirmation: "Emeğimin karşılığını alıyorum." },
    { number: "999", title: "Bir dönem bitiyor", theme: "Bitiş", meaning: "Uzayan bir konu sonunda kapanıyor.", love: "Eski kırgınlığı bırak.", career: "Elindeki projeyi bitir, sonra yenisine geç.", affirmation: "Biteni bırakıyorum." },
    { number: "1010", title: "İlerliyorsun", theme: "Gelişim", meaning: "Kendini geliştirdiğin bir dönemdesin.", love: "İlişkiden ne beklediğini artık daha iyi biliyorsun.", career: "Kurs ya da yeni bir beceri için uygun zaman.", affirmation: "Her gün biraz daha iyiyim." },
    { number: "1111", title: "Dilek tut", theme: "Dilek", meaning: "En çok bilinen melek sayısı. Gördüğün anda aklından geçen şeye dikkat et.", love: "Aklındaki kişiyle konuş.", career: "Başlamak istediğin işe başla.", affirmation: "Doğru zamandayım." },
    { number: "1212", title: "Devam et", theme: "Süreç", meaning: "Sonucu henüz görmesen de doğru yoldasın.", love: "Küçük jestler güveni artırır.", career: "Çalışman yakında fark edilecek.", affirmation: "Yoluma devam ediyorum." },
    { number: "1414", title: "Plan yap", theme: "Plan", meaning: "İstediğin şeyi takvime yaz ve her gün biraz ilerle.", love: "Söze değil davranışa bak.", career: "Düzenli çalışırsan sonuç alırsın.", affirmation: "Planıma uyuyorum." },
    { number: "1515", title: "Ertelediğini yap", theme: "Cesaret", meaning: "Uzun zamandır ertelediğin bir şey varsa şimdi dene.", love: "Sürpriz bir gelişme olabilir.", career: "Alışılmışın dışında bir fikir işe yarayabilir.", affirmation: "Denemekten korkmuyorum." },
    { number: "2222", title: "İçin rahat olsun", theme: "Huzur", meaning: "Endişelendiğin konu yoluna giriyor.", love: "Uzun süreli, sakin bir ilişki.", career: "Kalıcı bir ortaklık kurulabilir.", affirmation: "İçim rahat." },
  ];

  // ---------- DOĞUM HARİTASI ÇARKI ----------
  const PLANET_GLYPHS = {
    sun: "☉", moon: "☽", mercury: "☿", venus: "♀", mars: "♂",
    jupiter: "♃", saturn: "♄", uranus: "♅", neptune: "♆", pluto: "♇"
  };

  // Doğum Haritası Çarkı (Basit çember denklemiyle SVG çizimi)
  function renderNatalWheelSVG(chart) {
    const merkez = 210;
    const disYaricap = 188, burcYaricap = 152, gezegenYaricap = 114, icYaricap = 64;
    const yukselenDerece = chart?.ascendant?.longitude ?? 0;
    const gezegenler = chart?.planets || [];

    // Yükselen burcu çarkın sol ufkuna (180°) sabitleyip dereceyi radyana çevirir
    const radyanaCevir = (boylam) => ((180 - (boylam - yukselenDerece)) * Math.PI) / 180;
    // Çember üzerindeki (x, y) koordinatı: x = merkez + r * cos, y = merkez + r * sin
    const cemberNoktasi = (yaricap, radyan) => [merkez + yaricap * Math.cos(radyan), merkez + yaricap * Math.sin(radyan)];

    let svg = `<svg viewBox="0 0 420 420" style="width:100%;max-width:420px;margin:0 auto;display:block;" aria-label="Doğum Haritası Çarkı">`;
    svg += `<circle cx="${merkez}" cy="${merkez}" r="${disYaricap}" fill="#FFFFFF" stroke="#10213E" stroke-width="2"/>`;
    svg += `<circle cx="${merkez}" cy="${merkez}" r="${burcYaricap}" fill="#F8F6F0" stroke="#D6D0C4" stroke-width="1.2"/>`;
    svg += `<circle cx="${merkez}" cy="${merkez}" r="${icYaricap}" fill="#10213E" stroke="#EAE3D5" stroke-width="1.5"/>`;

    // 12 Burç dilimi (her burç 30 derece)
    SIGNS.forEach((burc, i) => {
      const baslangic = radyanaCevir(i * 30);
      const orta = radyanaCevir(i * 30 + 15);
      const [x1, y1] = cemberNoktasi(burcYaricap, baslangic);
      const [x2, y2] = cemberNoktasi(disYaricap, baslangic);
      svg += `<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="#D6D0C4" stroke-width="1"/>`;
      const [tx, ty] = cemberNoktasi((disYaricap + burcYaricap) / 2, orta);
      svg += `<text x="${tx.toFixed(1)}" y="${(ty + 5).toFixed(1)}" text-anchor="middle" font-size="14" font-weight="700" fill="#10213E">${burc.symbol}</text>`;
    });

    // 12 Eşit Ev çizgisi (Yükselen'den başlayarak 30° aralıkla)
    for (let ev = 0; ev < 12; ev++) {
      const cizgiAci = radyanaCevir(yukselenDerece + ev * 30);
      const numaraAci = radyanaCevir(yukselenDerece + ev * 30 + 15);
      const [x1, y1] = cemberNoktasi(icYaricap, cizgiAci);
      const [x2, y2] = cemberNoktasi(burcYaricap, cizgiAci);
      const anaEksen = ev === 0 || ev === 3 || ev === 6 || ev === 9;
      svg += `<line x1="${x1.toFixed(1)}" y1="${y1.toFixed(1)}" x2="${x2.toFixed(1)}" y2="${y2.toFixed(1)}" stroke="${anaEksen ? '#10213E' : '#E6E2D8'}" stroke-width="${anaEksen ? '1.8' : '1'}" stroke-dasharray="${anaEksen ? '' : '3 3'}"/>`;
      const [hx, hy] = cemberNoktasi(icYaricap + 14, numaraAci);
      svg += `<text x="${hx.toFixed(1)}" y="${(hy + 3.5).toFixed(1)}" text-anchor="middle" font-size="9.5" font-weight="700" fill="#64748B">${ev + 1}</text>`;
    }

    // Sol ufukta ASC (Yükselen) etiketi
    svg += `<rect x="4" y="${merkez - 10}" width="32" height="20" rx="6" fill="#10213E"/>`;
    svg += `<text x="20" y="${merkez + 4}" text-anchor="middle" font-size="9.5" font-weight="800" fill="#EAE3D5">ASC</text>`;

    // 10 Gezegeni çark üzerine yerleştir (üst üste binmesin diye çift/tek sırada yarıçapı kaydır)
    gezegenler.forEach((p, idx) => {
      const boylam = Number(p.longitude || 0);
      const r = idx % 2 === 0 ? gezegenYaricap : gezegenYaricap - 22;
      const rad = radyanaCevir(boylam);
      const [px, py] = cemberNoktasi(r, rad);
      const [dx, dy] = cemberNoktasi(burcYaricap, rad);
      svg += `<line x1="${px.toFixed(1)}" y1="${py.toFixed(1)}" x2="${dx.toFixed(1)}" y2="${dy.toFixed(1)}" stroke="#EAE3D5" stroke-width="1"/>`;
      svg += `<circle cx="${px.toFixed(1)}" cy="${py.toFixed(1)}" r="12" fill="${p.isRetrograde ? '#FEF2F2' : '#FFFFFF'}" stroke="${p.isRetrograde ? '#D93829' : '#10213E'}" stroke-width="1.4"/>`;
      svg += `<text x="${px.toFixed(1)}" y="${(py + 4.5).toFixed(1)}" text-anchor="middle" font-size="12.5" font-weight="700" fill="${p.isRetrograde ? '#D93829' : '#10213E'}"><title>${p.name}: ${p.formatted} (${p.house}. Ev)</title>${PLANET_GLYPHS[p.id] || '★'}</text>`;
    });

    const gunes = gezegenler.find(p => p.id === "sun");
    svg += `<text x="${merkez}" y="${merkez - 8}" text-anchor="middle" font-size="10" font-weight="700" fill="#EAE3D5" letter-spacing="1.2">LUMİNALİS</text>`;
    svg += `<text x="${merkez}" y="${merkez + 10}" text-anchor="middle" font-size="14" font-weight="800" fill="#F8F6F0">${gunes?.signName || "Natal"}</text>`;
    svg += `<text x="${merkez}" y="${merkez + 26}" text-anchor="middle" font-size="10" fill="#CBD5E1">ASC ${chart?.ascendant?.signName || ""}</text>`;
    svg += `</svg>`;
    return svg;
  }

  return {
    SIGNS, MONTHS_TR, MONTHS_SHORT, CELEBRITIES, ANGEL_NUMBERS, NUM_MEANINGS,
    esc, hashStr, todayKey, signFromDate, signById,
    getProfile, saveProfile, syncAccount,
    getDailyCardState, markDailyCardDrawn,
    getDailyFlowAndDos, getMoodLogs, saveMoodLog,
    calcNumerology, getHumanDesign, getBiorhythm,
    renderNatalWheelSVG,
  };
})();
