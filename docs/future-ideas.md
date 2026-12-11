# Idei de Viitor & Concepte de Extindere (Future Ideas)

Acest document păstrează ideile și oportunitățile de dezvoltare identificate pentru **CGM Glance**, inspirate din feedback-ul comunității și din analiza proiectelor conexe (precum ecosistemul open-source *Sugar Sense*).

---

## 1. Indicatorul de Variație / Delta (`Δ +X` / `-X`) — *✅ Implementat (v1.2.3)*
* **Concept:** Afișarea diferenței numerice exacte de glicemie față de citirea precedentă (~5 minute în urmă), pe lângă săgeata direcțională de trend (ex. `112 ↗ (+4)`).
* **Utilitate:** Săgeata `↗` indică doar direcția calitativă; delta indică viteza cantitativă (+2 vs. +9 mg/dL).
* **Suprafețe vizate:**
  * Widget-uri telefon (Android Home Screen).
  * Card dedicat pe ceas (Wear OS Tile).
  * Complicații late pe ceas (`LONG_TEXT`).
  * Ecranul complet al aplicației pe ceas (`WatchMainActivity`).

---

## 2. Modul „Bedside / Nightstand” (Ceas de Noptieră / AOD)
* **Concept:** Transformarea ecranului telefonului sau ceasului într-un ceas de noapte discret atunci când dispozitivul se află la încărcat pe noptieră.
* **Caracteristici cheie:**
  * Fundal negru AMOLED 100% pentru zero strălucire deranjantă în cameră.
  * Ceas digital mare cu luminozitate minimă.
  * Valoarea glicemiei și săgeata afișate discret sub oră.
  * Gest tactil: o singură atingere oriunde pe ecran ridică luminozitatea temporar timp de 60 de secunde dacă utilizatorul se trezește noaptea și vrea să vadă clar starea.

---

## 3. Modul „Full-Color Alert Scene” (Vizibilitate de la Distanță)
* **Concept:** Opțiune vizuală (în widget-uri mari sau ecran complet) în care întregul fundal adoptă culoarea intervalului de glicemie:
  * Verde (în țintă: 70–180 mg/dL).
  * Galben / Chihlimbar (peste țintă: >180 mg/dL).
  * Roșu aprins (hipoglicemie: <70 mg/dL sau <55 mg/dL).
* **Utilitate:** Permite citirea stării dintr-o privire de la câțiva metri distanță (de pe birou sau de pe noptieră), fără a fi nevoie să descifrezi cifrele mici.

---

## 4. Rafinarea Politicii de Prospețime (Staleness / Expiry Tiers)
* **Concept:** Structurarea stării datelor în praguri clare:
  * `< 15 min`: Date proaspete și sigure.
  * `15 min – 2 ore`: Marcaj `Stale` (numărul păstrat dar marcat cu `?` sau text estompat; ascunderea săgeții de trend și a deltei pentru a preveni decizii bazate pe date vechi).
  * `> 2 ore`: `No Data` complet, cu golirea ecranelor pentru a nu induce niciodată în eroare utilizatorul.

---

## 5. Suport Hardware Dedicat: Display ESP32 de Birou / Noptieră (Opțional / DIY)
* **Concept:** Pentru utilizatorii care își doresc un ecran fizic independent pe birou sau noptieră, dar fără a trimite datele în cloud-uri externe.
* **Arhitectură posibilă:**
  * Utilizarea plăcuțelor ieftine ESP32-S3 cu ecran tactil (ex. Guition JC3248W535 de ~25$).
  * Telefonul (care recepționează deja notificările LinX / Dexcom) poate trimite un broadcast local prin Wi-Fi LAN (sau Bluetooth BLE) către display-ul de pe noptieră, păstrând principiul de bază al CGM Glance: **100% local, fără servere cloud, fără conturi externe**.

---

## 6. Mod Multi-Persoană / Părinte („Care View”)
* **Concept:** Afișarea în paralel a citirilor dacă un utilizator monitorizează doi senzori simultan (ex. testare LinX + Dexcom în paralel) sau pentru un părinte care dorește să vadă glicemia copilului pe ecranul propriu.

---

## 7. Susținere Proiect / Opțiuni de Donație („Buy Me a Coffee”) — *Post-Lansare Publică*
* **Status:** Amânat intenționat pentru etapa de după aprobarea oficială pe pista de producție Google Play (aplicația rămâne 100% gratuită pe toată durata testării închise de 14 zile).
* **Strategie de implementare sigură (conform politicilor Google Play):**
  * **Pe site-ul web (`cgm-glance-play.web.app`) & GitHub:** Integrarea unor butoane directe de susținere (*Buy Me a Coffee*, *Revolut*, *PayPal* / *Ko-fi*). Nu implică comisioane Google și nu are restricții de magazin.
  * **În aplicația mobilă (Phone):** Fără butoane directe de plată externă (pentru a respecta politica Google Payments). Doar link discret în Setări / Despre către site-ul oficial („Site & ghid: cgm-glance-play.web.app”).
  * **Varianta secundară (opțional):** Dacă se dorește buton dedicat în aplicație, acesta trebuie implementat exclusiv prin *Google Play In-App Billing* („Tip / Bacșiș dezvoltator” — comision 15% Google, necesită profil de comerciant Play Console).

---

## 8. Suport Multi-Limbă Extins & Selector Manual de Limbă în Setări — *Parțial implementat*
> Implementat: selector în Setări (implicit sistem + EN / RO / DE / FR), aplicat pe telefon, widgeturi și notificări; traduceri DE și FR și pe ceas. Rămas: alte limbi și sincronizarea alegerii către ceas (ceasul folosește limba lui).

* **Concept:** Extinderea traducerilor aplicației (peste Română și Engleză) cu cele mai folosite limbi europene/internaționale (ex. Germană `de`, Franceză `fr`, Spaniolă `es`, Italiană `it`, Poloneză `pl`, Maghiară `hu`, etc.) și adăugarea unui **selector de limbă direct în ecranul de Setări** al aplicației.
* **Comportament vizat:**
  * Opțiune *„Implicit sistem (System default)”* + alegere manuală a limbii dorite direct din Setările CGM Glance, independent de limba generală a telefonului.
  * Aplicarea limbii selectate atât în interfața aplicației de telefon și în widget-uri, cât și sincronizarea preferinței către aplicația de ceas (Wear OS).

---

## 9. Tile pe Ceas cu Mini-Grafic
* **Concept:** Adăugarea unui al doilea Tile (sau extinderea celui existent) care afișează, sub valoarea mare, săgeata și Delta, un mini-grafic al glicemiei pe ultimele 2–4 ore.
* **Detalii tehnice:**
  * Desenarea graficului într-un `Bitmap` mic (`~400×160 px`, format `RGB_565`) folosind `Canvas` nativ Android, pentru a rămâne sub limita IPC a Wear OS Tiles (`TransactionTooLargeException`).
  * Liniile de prag colorate din `prefs.thresholds` și puncte colorate după interval (`GlucoseRangePalette`).
  * Necesită un mic buffer de istoric pe ceas (în `WatchGlucoseStore` sau un fișier dedicat) + opțional trimiterea ultimelor N citiri din `ReadingHistoryStore` la reconectarea ceasului.
  * `resourcesVersion` legat de `reading.timestamp` ca sistemul Wear OS să nu păstreze graficul vechi în cache.
  * **Refresh la swipe:** implementarea `onRecentInteractionEventsAsync` pe `TileInteractionEvent.ENTER` pentru reîmprospătarea imediată a vechimii citirii când utilizatorul intră pe Tile.

---

## 10. Îmbunătățiri la Citirea Senzorilor Existenți (LinX, Dexcom ONE+, Ottai)
* **Filtrarea notificărilor repostate cu aceeași valoare (în special Dexcom ONE+):**
  * Aplicațiile oficiale actualizează uneori notificarea ongoing doar pentru a schimba textul de stare sau vechimea fără a exista o citire nouă de la senzor, ceea ce poate face o valoare veche să pară proaspătă prin `postTime`.
  * Se poate ține cont de intervalul senzorului (`5 min` la Dexcom) pentru a ignora actualizările intermediare cu aceeași valoare.
* **Validarea ratei fiziologice de schimbare (plasă de siguranță):**
  * Verificarea diferenței față de citirea anterioară raportată la timpul scurs (`|mgdl - prevMgdl| / elapsedMinutes`), respingând salturile fiziologic imposibile (ex. `> 10 mg/dL/min` în mod normal) dacă un parser ar prinde vreodată un număr parazit.
* **Broadcast Dexcom (opțional, pentru utilizatori BYODA):**
  * Ascultarea broadcast-urilor locale Dexcom (`glucoseValues` cu `timestamp`, `glucoseValue`, `trendArrow`), utile pentru versiunile Dexcom modificate (BYODA), nu pentru aplicația oficială din Play Store.

---

## 11. Senzori Noi de Evaluat
Senzori ale căror aplicații oficiale postează notificări cu glicemia (necesită captură completă `SensorCapture` pentru a valida ID-urile de unitate și cazurile de eroare, conform regulilor stricte din CGM Glance):
* **SinoCare iCan** (`com.sinocare.ican.health.*`, interval 3 min, `app:id/new_blood_tv`).
* **AideX** (`com.microtechmd.cgms.*`, familie Microtech ca LinX, `app:id/tv_glucose`).
* **DiaExpert** (`com.microtech.aidexx.diaexport.*`, familie AiDEX X, ~1 min).
* **CareSense Air** (`com.isens.csair`, interval 5 min, `ongoing`).
* **Medtronic MiniMed Mobile** (`com.medtronic.diabetes.minimedmobile.*`, interval 5 min).
* **Signos** (`com.signos.core`, text simplu în `android.text`, de ignorat notificarea secundară `Reconnecting ...`).
* **Dexcom G7** (`com.dexcom.g7.*` — folosește aceleași ID-uri `glucose_value_text` ca Dexcom ONE+).


