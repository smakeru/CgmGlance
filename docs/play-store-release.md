# Google Play Store Release, Automation & Testing Reference

Acest document păstrează toate linkurile, configurațiile, automatizările API și pașii necesari pentru ducerea aplicației **CGM Glance** până la publicarea finală în **Producție (Google Play Store)**.

---

## 1. Identificatori și Linkuri Oficiale

| Resursă | Valoare / Link |
| :--- | :--- |
| **Application ID (Package Name)** | `ro.smakeru.cgmglance` |
| **Nume Dezvoltator (Play Store)** | `Viorel D` (`draganviorel25@gmail.com`) |
| **Google Play Console (Publishing Overview)** | `https://play.google.com/console/u/0/developers/7918042599438566714/app/4972634000184074064/publishing` |
| **Repository GitHub** | `https://github.com/smakeru/CgmGlance` |
| **Privacy Policy (Public Gist URL)** | `https://gist.github.com/smakeru/9ded20f5b72e9ce082a2d601a36f2edd` |
| **Grup Google pentru Testeri (Web)** | `https://groups.google.com/g/cgm-glance-testers` |
| **Adresa Email Grup Google (pt. Play Console)** | `cgm-glance-testers@googlegroups.com` |
| **Link Testare Internă (Internal Testing)** | `https://play.google.com/apps/internaltest/4701313260176212479` |
| **Link Opt-In Web Testare Închisă (Closed Testing)** | `https://play.google.com/apps/testing/ro.smakeru.cgmglance` |
| **Link Google Play Store (după Opt-In / Producție)** | `https://play.google.com/store/apps/details?id=ro.smakeru.cgmglance` |
| **Site Oficial de Prezentare (Firebase Hosting)** | `https://cgm-glance-play.web.app` |
| **Privacy Policy pe Site** | `https://cgm-glance-play.web.app/privacy` |

---

## 2. Chei Locale: Semnare (Keystore) & Google Play API (Service Account)

> **IMPORTANT**: Niciunul dintre aceste fișiere nu trebuie șters sau comis în Git (toate sunt excluse în `.gitignore`).

### A. Cheia de Semnare Android (Release Keystore)
- **Cale Keystore**: `D:/Viorel Stuff Claude/CgmGlance/cgmglance-release.keystore`
- **Fișier configurare local**: `D:/MyProjects/AppsViorel/CgmGlance/keystore.properties` (exclus din Git)
- **Key Alias**: `cgmglance`

### B. Contul de Serviciu Google Play Developer API (Upload Automat)
- **Proiect Google Cloud**: `cgm-glance-play`
- **Service Account Email**: `play-publisher@cgm-glance-play.iam.gserviceaccount.com` (invitat cu drepturi de Admin/Release în Google Play Console -> *Users and permissions*)
- **Fișier JSON local**: `D:/MyProjects/AppsViorel/CgmGlance/play-service-account.json` (copiat din `cgm-glance-play-f048dcdcf682.json`, ambele excluse în `.gitignore`)

---

## 3. Publicare și Verificare Automată (`scripts/publish_play.py`)

Nu mai este nevoie de încărcarea manuală a fișierelor `.aab` în browser. Scriptul `scripts/publish_play.py` comunică direct cu **Google Play Android Developer API v3**.

### Comenzi uzuale:
```powershell
# 1. Verifică statusul live al tuturor pistelor (telefon + ceas) în Google Play Console:
python scripts/publish_play.py --status

# 2. Crește automat versionCode (telefon + ceas), compilează .aab-urile semnate și le publică în Testare Internă:
python scripts/publish_play.py --bump both --build --upload internal

# 3. Publică doar o versiune nouă de telefon în Testare Internă:
python scripts/publish_play.py --bump phone --target phone --build --upload internal

# 4. Promovează versiunile deja încărcate (fără rebuild) în Testare Închisă (Alpha):
python scripts/publish_play.py --bump none --target both --upload alpha
```

### Reguli de Versiune (`versionCode`) și Piste Google Play:
- **Telefon (`:phone:app` în `phone/app/build.gradle.kts`)**:
  - Pista de testare internă în API: `internal`
  - Pista de testare închisă în API: `alpha`
  - Pista de producție în API: `production`
  - Testare internă și producție: `versionCode = 25` (`versionName = "1.6.6"`), trimisă pe 2026-12-12 (auto-reparare listener, diagnostic notificări refuzate, temă verde unitară). Note: `docs/release-notes/phone-1.6.6.txt`. Fără butonul/codul temporar de test și fără donații; `alpha` a rămas pe `15`. Starea examinării se verifică în Play Console.
  - `--bump` crește de acum automat și ultima cifră din `versionName`; un salt se face cu `--version-name`.
- **Ceas Wear OS (`:wear:app` în `wear/app/build.gradle.kts`)**:
  - Are offset de `1_000_000` față de telefon pentru a nu se ciocni niciodată codurile de versiune.
  - Pista de testare internă în API: `wear:internal`
  - Pista de testare închisă `wear:alpha` nu a fost activată; scriptul o sare.
  - Pista de producție în API: `wear:production`
  - Testare internă și producție: `versionCode = 1_000_008` (`versionName = "1.3"`), trimisă pe 2026-12-11. Complicațiile expiră la 20 de minute de la citire și reevaluează vechimea periodic (300 s), chiar fără citiri noi.
  - `wear:beta` rămâne pe `versionCode = 1_000_007` (`versionName = "1.2"`).

---

## 4. Regula de Sincronizare Telefon ↔ Ceas (Data Layer Signing)

- Wear OS Data Layer (`DataClient` / `CapabilityClient`) permite sincronizarea între telefon și ceas **DOAR dacă ambele aplicații au același `applicationId` (`ro.smakeru.cgmglance`) ȘI aceeași semnătură criptografică**.
- O aplicație instalată din Google Play (semnată de Play Store) **NU** se va sincroniza cu o aplicație instalată local din Android Studio / Gradle cu cheia de `debug`.
- Când se trece la versiunea din Google Play, vechea aplicație de `debug` de pe ceas trebuie dezinstalată înainte de a instala aplicația de ceas din Google Play.

---

## 5. Configurații Aprobate în Google Play Console (Cont Personal)

Pentru ca aplicația să nu fie blocată de restricțiile Google pentru organizații medicale:
- **App category**: `Health & fitness`
- **App content -> Health apps**:
  - Bifat **DOAR** sub *Health and fitness*:
    - `Activity and fitness`
    - `Nutrition and weight management`
  - **NU** se bifează opțiuni clinice/medicale (*Diseases and conditions management*, *Medical device apps*, *Clinical decision support*), deoarece acestea cer cont de Organizație (D-U-N-S).

---

## 6. Producție

Accesul la producție a fost acordat pe **2026-11-23**, la o zi după cerere. Prima trimitere —
telefon `1.2.5 (15)`, ceas `1.2 (1000006)` — a fost făcută în aceeași zi (trimiterea #18) și
**respinsă** pentru probleme de politică Wear OS. După corecții (fundaluri negre, splash de 48 dp,
ceas `1.2 (1000007)`), trimiterea #20 din **2026-12-03** — producție și testare deschisă, pentru
telefon și Wear OS, plus fișa din magazin — a fost **publicată pe 2026-12-08**. Aceasta este prima
publicare în producție; până atunci, ultima publicare fusese testarea închisă Alpha, pe 2026-11-21.

**2026-12-09 — suport Ottai.** Telefon `1.2.5 (18)` promovat din `internal` în `production`, fără
build nou (exact binarul testat). Ceasul a rămas `1.2 (1000007)`. Ottai a fost implementat fără
senzor, din captura unui tester extern (vezi `docs/providers/ottai.md`); versiunile `16` și `17`
au fost doar build-uri de test pe `internal`.

Tot pe 2026-12-09, înainte de aprobare, `18` a fost înlocuit în producție cu `1.6.0 (19)`: același cod,
dar cu `versionName` crescut (Ottai e un senzor nou) și cu note de versiune trimise prin API
(`docs/release-notes/phone-1.6.0.txt`). În aceeași zi, prin API: descrierea completă din fișă
(`en-US`, `ro`) menționează Ottai, iar câmpul *Website* indică `https://cgm-glance-play.web.app`
în loc de GitHub.

**2026-12-11 — „Fără senzor” și expirarea complicațiilor.** Telefon `1.6.2 (21)` și ceas
`1.3 (1000008)` promovate din `internal` în producție, fără build nou, cu note de versiune prin API
(`docs/release-notes/phone-1.6.2.txt`, `docs/release-notes/wear-1.3.txt`). Site-ul descrie opțiunea
„Fără senzor” și are capturi de telefon regenerate din interfața curentă.

**2026-12-13 — fișa din magazin, completă.** Cât timp `1.6.6 (25)` era în examinare, fișa a fost
înlocuită prin API (o singură editare, validată înainte de commit): descrierea `en-US`/`ro` menționează
și modul „Fără senzor”, starea cu reconectarea automată și intervalul țintă; capturi de telefon noi
(tema verde, Ottai selectat, `1.6.6`) în ambele limbi; trei capturi de ceas în ambele limbi; grafic
recomandat nou, separat pe `en-US` și `ro`, cu LinX, Dexcom ONE+ și Ottai. Bannerul 600×293 pus
greșit printre capturile de telefon a fost scos. Capturile trebuie să fie PNG 24 de biți fără alfa
(sau JPEG); randările Robolectric ies ARGB și se convertesc înainte de upload.

```powershell
# Promovează în producție doar telefonul deja testat pe internal:
python scripts/publish_play.py --bump none --target phone --upload production
```

```powershell
# Lansează în producție versiunile deja încărcate (telefon + ceas), la 100%:
python scripts/publish_play.py --bump none --target both --upload production
```

Ce am învățat la prima lansare:

- **Țările se setează din Play Console, pe pista Producție** (*Testează și lansează → Producție →
  Țări/regiuni*). Fără ele API-ul respinge commit-ul cu `Release in track targeting no countries`.
  Testarea deschisă și cea închisă au liste proprii; `wear:production` o moștenește pe cea de
  producție.
- **Modificările intră la examinare.** Starea se vede doar în *Prezentare generală a publicării*
  și în *Activitatea de trimitere*, nu prin API: `status=completed` din `--status` arată doar ce e
  pus pe pistă, nu că a fost aprobat sau publicat. A doua examinare a durat 5 zile (3 → 8 dec).
- **Protecția automată** (*Protecție asigurată de Play*) are activă bifa pentru programul de
  instalare: un APK semnat de Play, dar instalat prin ADB sau din GitHub, poate redirecționa
  utilizatorul către Magazin Play la deschidere. Certificatul corect nu scutește de această verificare.
- **Fișa din magazin** există în `en-US` și `ro`, ambele cu imagini proprii (din 2026-12-13).
- **Rapoartele de instalări** apar în bucket-ul `pubsite_prod_7918042599438566714` cu câteva zile
  întârziere; metricile de crash/ANR din Play Developer Reporting API sunt goale la volum mic.

## 7. Istoric: de la Testare la Producție (Cei 12 Testeri × 14 Zile)

Etapă încheiată. Păstrată ca referință pentru un cont sau o aplicație nouă.

1. **Testare internă (`https://play.google.com/apps/internaltest/4701313260176212479`)**:
   - Funcționează pentru persoanele ale căror adrese Gmail sunt adăugate în lista de emailuri din *Testare internă* (atât pe pista de telefon, cât și pe pista *Wear OS -> Testeri*).
   - **Nu** pornește cronometrul de 14 zile pentru deblocarea Producției.
2. **Testare închisă - Alpha (`https://play.google.com/apps/testing/ro.smakeru.cgmglance`)**:
   - Permite conectarea directă a Grupului Google **`cgm-glance-testers@googlegroups.com`** (`https://groups.google.com/g/cgm-glance-testers`) în tab-ul *Testeri* din *Testare închisă -> Alpha*.
   - Oricine intră în grupul Google și apasă pe linkul de opt-in poate instala aplicația de pe Google Play.
   - **Pornește cronometrul oficial de 14 zile** când cel puțin 12 testeri au aplicația instalată continuu timp de 14 zile.
   - După cele 14 zile, în pagina **Producție (Production)** se deblochează butonul **Solicită acces la producție (Apply for production)**.
