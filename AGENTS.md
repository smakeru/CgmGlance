# CGM Glance — Project Memory & Agent Rules

Acest fișier (`AGENTS.md`) este încărcat automat în memoria locală a proiectului în fiecare sesiune.

## 1. Limba și Stilul de Comunicare
- Răspunde întotdeauna în **limba română**.
- Nu folosi automatizări de browser (Playwright) pe contul Google al utilizatorului pentru a evita blocările de securitate Google; pentru interacțiunea cu Google Play Console folosește scriptul API oficial `scripts/publish_play.py`.

## 2. Google Play Store & Identificatori Oficiali
- **Application ID**: `ro.smakeru.cgmglance` (identic pe `:phone:app` și `:wear:app`)
- **Dezvoltator**: `Viorel D` (`draganviorel25@gmail.com`) — Cont Personal
- **Google Play Console (Publishing Overview)**: `https://play.google.com/console/u/0/developers/7918042599438566714/app/4972634000184074064/publishing`
- **Stare**: acces la producție acordat pe 2026-11-23; prima trimitere (telefon `15`, ceas `1_000_006`) a fost respinsă. Telefon `15` + ceas `1_000_007` sunt **publicate în producție din 2026-12-08** (trimiterea #20), inclusiv testarea deschisă Wear OS. Pe 2026-12-09 telefonul `1.6.0 (19)` (suport Ottai, cu note de versiune) a fost trimis în producție, înlocuind `18` înainte de aprobare; ceasul a rămas `1_000_007`. Fișa magazinului (descriere `en-US`/`ro`, câmpul *Website* → site) a fost actualizată prin API în aceeași zi. Pe 2026-12-11 au fost trimise în producție telefonul `1.6.2 (21)` (opțiunea „Fără senzor”) și ceasul `1.3 (1_000_008)` (complicațiile expiră), ambele cu note de versiune. Pe 2026-12-12 telefonul `1.6.6 (25)` a fost trimis în producție după verificarea pe testare internă: auto-reparare listener, diagnostic notificări refuzate și temă verde unitară; fără buton/cod temporar de test și fără donații. Ceasul a rămas `1.3 (1_000_008)`. Pe 2026-12-13 fișa magazinului (descriere, capturi telefon/ceas, grafic recomandat cu Ottai, `en-US` și `ro`) a fost înlocuită prin API. Starea examinării se vede doar în Play Console (*Activitatea de trimitere*), nu în `--status`.
- **Link Google Play Store (public)**: `https://play.google.com/store/apps/details?id=ro.smakeru.cgmglance`
- **Grup Google Testeri** (folosit la testarea închisă; rămâne pentru versiuni de probă): `https://groups.google.com/g/cgm-glance-testers` (`cgm-glance-testers@googlegroups.com`)
- **Link Testare Internă**: `https://play.google.com/apps/internaltest/4701313260176212479`
- **Link Opt-In Testare Închisă (Alpha)**: `https://play.google.com/apps/testing/ro.smakeru.cgmglance`
- **Site Oficial de Prezentare (Firebase Hosting — Free)**: `https://cgm-glance-play.web.app` (sursa în `site/`, publicare cu `python scripts/deploy_site.py`)
- **Privacy Policy URL**: `https://cgm-glance-play.web.app/privacy` (și Gist: `https://gist.github.com/smakeru/9ded20f5b72e9ce082a2d601a36f2edd`, sursa în `docs/privacy-policy.md`)
- **Documentație completă lansare**: `docs/play-store-release.md`

## 3. Automatizare Build & Publicare Google Play (`scripts/publish_play.py`)
Proiectul este conectat la **Google Play Android Developer API v3** prin contul de serviciu `play-publisher@cgm-glance-play.iam.gserviceaccount.com` (cheia locală: `play-service-account.json`, ignorată în `.gitignore`) și semnat cu `D:/Viorel Stuff Claude/CgmGlance/cgmglance-release.keystore` (configurat în `keystore.properties`, ignorat în `.gitignore`).

- **Verificare status piste în Google Play (`internal`, `alpha`, `wear:internal`, etc.)**:
  ```powershell
  python scripts/publish_play.py --status
  ```
- **Build + Incrementare `versionCode` + Upload automat în Testare Internă**:
  ```powershell
  python scripts/publish_play.py --bump both --build --upload internal
  ```
- **Promovare în Testare Închisă (Alpha)**:
  ```powershell
  python scripts/publish_play.py --bump none --target both --upload alpha
  ```
  Pista `wear:alpha` nu există în Play Console; scriptul o sare, iar ceasul se testează pe `wear:internal`.
- **Lansare în Producție (100%, publică — doar la cererea explicită a utilizatorului)**:
  ```powershell
  python scripts/publish_play.py --bump none --target both --upload production
  ```
  Verifică întâi versiunea pe `internal` / `alpha`. `wear:production` moștenește țările de la `production`.
- **Note de versiune („What's new”)**: se trimit prin API cu `--release-notes docs/release-notes/<modul>-<versionName>.txt` (blocuri `<en-US>…</en-US>` și `<ro>…</ro>`, max. 500 caractere fiecare; doar limbile din fișa magazinului). Fără linkuri și fără îndemnuri: Google interzice notele promoționale sau care cer acțiuni de la utilizator. Ex.: `python scripts/publish_play.py --bump none --target phone --upload production --release-notes docs/release-notes/phone-1.6.0.txt`
- **Reguli `versionName`** (afișat pe telefon, sus în dreapta): `--bump` crește automat ultima cifră (`1.6.0` → `1.6.1` → …), deci fiecare build urcat are numele lui. Un salt (senzor nou, funcție mare) se face cu `--version-name`, de ex. `--bump phone --version-name 1.7.0`. Telefonul a sărit de la `1.2.5` la `1.6.0` (versionCode `19`) pentru suportul Ottai.
- **Reguli `versionCode`**:
  - Telefon (`phone/app/build.gradle.kts`): numere mici incrementale (ex. `5`, `6`, ...). Piste API: `internal`, `alpha`, `production`.
  - Ceas (`wear/app/build.gradle.kts`): offset de `1_000_000` (ex. `1_000_004`, `1_000_005`, ...). Piste API dedicate: `wear:internal`, `wear:production`.
- **Limbi**: toate limbile se livrează în APK-ul de bază (`bundle.language.enableSplit = false` în `phone/app/build.gradle.kts`). Nu reactiva împărțirea pe limbi: selectorul de limbă din aplicație ar cădea pe engleză la instalarea din Google Play.

## 4. Reguli Tehnice & Politici Critice
1. **Sincronizare Wear OS Data Layer**: Aplicația de telefon și cea de ceas comunică prin Data Layer **doar** dacă sunt semnate cu aceeași cheie (ambele din Google Play / release keystore sau ambele debug). Nu amesteca o instalare din Google Play cu una locală de debug.
2. **Declarația Health Apps în Play Console**: Pe cont personal, aplicația trebuie să aibă bifate doar *Activity and fitness* și *Nutrition and weight management* sub *Health and fitness*. Nu bifa categorii medicale/clinice (*Diseases and conditions management*, *Medical device apps*), deoarece declanșează blocarea pentru organizații.
3. **Protecția datelor și a cheilor**: Nu comite niciodată în Git capturi de ecran reale cu notificările personale ale utilizatorului, fișiere `.keystore`/`.jks`, `keystore.properties` sau fișiere `*service-account*.json`.
4. **Conținutul codebase-ului**: Păstrează în proiect doar codul sursă, testele, documentația tehnică și site-ul oficial de prezentare (`site/`). Nu adăuga în repository fișiere sau drafturi cu mesaje promoționale pentru social media.
