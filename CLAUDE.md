# Contesto del progetto – Mazda Launcher

Launcher Android personalizzato per l'autoradio Android della Mazda 2 (2019, 1.5 benzina) di Gabriele. Rispondi in italiano.

## Hardware di destinazione
- Autoradio TIEYEZ 12,3", modello AJ002-OB, piattaforma 8581, versione MCU ...WJ_25.03.05_399
- SoC MediaTek MT8163 (4x Cortex-A53 1,3 GHz), GPU Mali-T720: poco potente, quindi tenere l'app leggera
- Schermo **1920x720** orizzontale, **Android 9 (API 28)** anche se dichiara "Android 16", **senza root**
- **Nessuna porta USB** e niente ADB: le Opzioni sviluppatore sono bloccate da una password del produttore
- Ha il Wi-Fi e i Google Play Services

## Come si compila e si installa (non cambiare senza motivo)
- Qui non c'è l'SDK Android: la compilazione la fa **GitHub Actions** (`.github/workflows/build.yml`, Gradle 8.9, AGP 8.5.2, JDK 17, `gradle assembleDebug`)
- Ogni push crea una GitHub Release `v<run_number>` con l'asset `MazdaLauncher.apk`
- Sull'autoradio l'APK si installa dal browser via Wi-Fi, dal link fisso:
  `https://github.com/<utente>/MazdaLauncher/releases/latest/download/MazdaLauncher.apk`
  Per questo il repository deve restare **pubblico** e il nome dell'asset non deve cambiare
- La firma usa la chiave fissa `app/launcher.keystore` (password `mazda2019`), così ogni nuova versione si installa sopra la precedente. **Non rigenerarla.**
- Dopo ogni modifica: commit e push, poi controlla che il workflow Actions passi. Se fallisce, leggi il log e correggi.
- Alza `versionCode`/`versionName` in `app/build.gradle` quando rilasci modifiche visibili.

## Scelte già fatte con l'utente (versione 2, design attuale, ora v2.39)
- La v1 a schede colorate è stata **scartata**: all'utente non piaceva.
- Stile **ispirato a Mazda Connect**: fondo grafite scuro con gradiente radiale, pannelli con bordo sottile (#1FFFFFFF) e angoli da 14dp, accento **rosso Mazda #B3112E**, icone monocromatiche (#D7DBDF), testi chiari o grigi (#9AA0A6). Riferimento visivo: `anteprime/anteprima.png`.
- Solo Java e framework Android. Dipendenze: **osmdroid 6.1.20** (mappa) e **zxing core 3.5.3** (QR code del parcheggio, scheda Parcheggio → "QR telefono"). minSdk e targetSdk 28.
- Disposizione:
  - **In alto a sinistra** (peso 1.65): **mappa OpenStreetMap** scura (colori invertiti), freccia rossa della posizione GPS che segue l'auto, barra "Dove vuoi andare?", scorciatoie **Casa** e **Lavoro**, pulsanti centra/zoom
  - **In alto a destra** (peso 1): **brano in riproduzione**: nome dell'app in rosso, copertina, titolo, artista, barra di avanzamento con i tempi, ⏮ ⏯ ⏭ (play dentro un anello rosso)
  - **Dock a sinistra** (colonna da 84dp, v2.6): schede + solo il pulsante "Tutte le app" (v2.23: le scorciatoie Navigatore, Musica, Telefono, CarPlay, Radio, Impostazioni sono state tolte, si trovano nell elenco; gli slot `slot_*` restano per comandi vocali e musica); in fondo orologio e data piccoli. Barra di sistema nascosta (modalità immersiva): si rivela scorrendo dal bordo superiore
- Dock (v2.25): in alto a sinistra l'**orologio** (tocco = screensaver nero con ora grande, un tocco lo chiude); sotto le icone fissate (5 schede + Volume + Luminosità, prefs `dock_items`, **pressione lunga = togli/sposta su/giù**); in basso a sinistra "Tutte le app" (sempre fisso). Nel cassetto in cima c'è una striscia con schede e comandi (rossi = nel dock, pressione lunga = fissa/togli).
- Navigazione (v2.16): **integrata nel launcher**, senza app esterne. Ricerca testuale/vocale e Casa/Lavoro → Nominatim (fino a 5 risultati, scelta se più d'uno) → percorso OSRM (`router.project-osrm.org` https, poi http [consentito solo per quel dominio da `res/xml/network_security_config.xml`], poi `routing.openstreetmap.de`) → `Route.java` (parsing, aggancio alla strada, istruzioni in italiano). Banner manovra in alto, riepilogo (km, minuti, arrivo) in basso, mappa con direzione di marcia in alto (heading-up), voce con TextToSpeech (italiano, tasto muto), ricalcolo se si esce dal percorso, bandierina sulla destinazione, pulsante mappa a schermo intero. Il dock "Navigatore" ora apre la mappa del launcher. Serve internet (hotspot) sia per percorso sia per tile. Percorso in corso salvato in prefs `nav_*` (ripreso se < 2 h). Se tutti i server falliscono, toccando la barra d'errore si apre un altro navigatore con `geo:`. Valhalla (v2.5) rimosso.
- Casa/Lavoro: tocco = naviga (se vuoto chiede l'indirizzo), pressione lunga = modifica. Salvati in prefs `place_home` / `place_work`
- Dock configurabile: **pressione lunga = scegli l'app** (prefs `launcher`, chiave `slot_<key>`; stringa vuota = svuotata, chiave assente = pacchetti predefiniti). Le icone senza app sono attenuate.
- Musica: MediaSessionManager tramite `MediaListenerService` (serve l'accesso alle notifiche). Senza permesso i tasti usano `AudioManager.dispatchMediaKeyEvent`
- **Pannello sinistro a 5 schede (v2.9)**; dalla v2.19 le schede sono **bottoni-icona in cima al dock a sinistra** (prima erano tab in alto); ultima scheda ricordata in prefs `page`: Destinazioni (ricerca, Casa/Lavoro, recenti `recents` e preferiti `favs`, pressione lunga = preferito), Parcheggio (posizione GPS salvata in `park_*`, salvataggio automatico allo spegnimento schermo, "Portami all'auto"), Auto (OBD2 via dongle ELM327 Bluetooth, `ObdClient.java`, `GaugeView.java`, MAC in prefs `obd_mac`; consumo stimato dal MAF; dalla v2.17 anche **test del microfono** con `MicTest.java`: registra 5 s, mostra il livello, riascolta e dà un giudizio), Scadenze (date in prefs `svc_*`), Mappa (OSM + via corrente da Nominatim reverse). Le anteprime scelte dall'utente erano tutte e 5.
- Card lettore a **carosello** (v2.36): niente più linguette; **pallini in alto a destra** (uno per ogni app multimediale attiva, es. Bluetooth, SmartTube, + Radio sempre ultimo), si cambia fonte scorrendo a destra/sinistra sulla card o toccando un pallino; fonte ricordata in prefs `media_pkg`/`media_radio`. Pagina Radio con icona dell'app radio (slot `radio`, pressione lunga = scegli l'app), apri, ⏮ ⏭ come tasti media (non verificati sull'unità); pagina ricordata in prefs `media_page`
- Cassetto "Tutte le app" (v2.17): colonne adattive, icone grandi, indice A-Z; tocco = apre l'app, pressione lunga = info app
- Voce di navigazione (v2.18): motore Google, voce migliore, testo più fluido
- Freccia GPS (v2.22): **previsione** (dead reckoning) con velocità e direzione dell'ultimo fix, raccordo morbido (~0,3 s) al fix successivo: tempo reale e fluida. In navigazione la freccia sta **in basso al centro** (a 3/4 dell'altezza, il centro mappa è davanti all'auto), come Google Maps. (v2.19 senza interpolazione, v2.10 interpolazione in ritardo: scartate)
- Wi-Fi (v2.19, `WifiHelper.java`, v2.21): a launcher aperto e Wi-Fi non connesso accende il Wi-Fi, scansiona e forza la connessione alla rete già salvata (l'hotspot del telefono; prima l'ultima usata, poi la più forte). Riprova ogni 6 s. Usa le API WifiManager ancora consentite con targetSdk 28; parte dopo il permesso di posizione
- Aggiornamento (v2.30, `Updater.java`): pulsante "Aggiorna launcher" in cima al cassetto app; scarica `releases/latest/download/MazdaLauncher.apk` e lo installa con `PackageInstaller` (permesso REQUEST_INSTALL_PACKAGES; al primo uso Android chiede di consentire le installazioni da questa app). **Mai provato sull unità.**
- Volume e luminosità (v2.29): toccando l'icona nel dock le icone fissate spariscono e al loro posto compare un pannello con **slider verticale trascinabile** (`VerticalSlider.java`), +/−, muto, ✕; si richiude da solo dopo 5 s. (v2.20: pannello a tutto schermo, sostituito) Pannello nel tema del launcher (`btn_sys_volume`, slider, tocco sull'icona = muto o minimo/massimo), luminosità salvata e riapplicata all'avvio. Permessi: WRITE_SETTINGS, RECORD_AUDIO, Bluetooth
- Screensaver (v2.32, v2.33 avvio automatico dopo 3 min senza tocchi, mai con un percorso attivo): orologio+data su nero, in più brano in riproduzione (se suona), scadenza più vicina entro 30 giorni (rossa), luminosità finestra ridotta, contenuto spostato a caso ogni minuto (anti burn-in). **Mai provato sull unità.**
- Temi (v2.34, `Themes.java`): pulsante "Tema" nel cassetto app, scelta in prefs `theme` (mazda, gta6, gta4, gtasa) e `recreate()`. Colori e sfondi sono attributi di tema (`res/values/attrs.xml`: `tAccent`, `tText`..., `dPanel`, `dChip`...) risolti negli stili `LauncherTheme` (Mazda) e `ThemeGtaVI/IV/SA`; i drawable per tema (`*_vi`, `*_iv`, `*_sa`) sono generati con valori fissi. GTA VI = neon viola/rosa, GTA IV (v2.35, rifatto sulla schermata menu del gioco: nero puro, filetti grigi sottili, niente angoli arrotondati, arancio #F3A31F, testi grigi in grassetto) , GTA SA = Grove Street verde su fondo caldo, angoli quasi squadrati. Font per tema tramite attributi `tFontLight/Med/Thin` (usati dai layout al posto di `fontFamily` fisso) e `android:textViewStyle` (IV: sans-serif grassetto, SA: condensed grassetto + black per i titoli): solo font di sistema, quelli originali dei giochi non sono inclusi. **Mai provati sull unità.**
- Diagnostica (v2.39, `Diag.java`): pulsante "Diagnostica" nel cassetto app. Mostra a schermo un report (Android, schermo reale e dpi, RAM, rete, permessi, GPS, pacchetti del produttore `com.syu/microntek/...`, app avviabili, ultimo crash, registro eventi) e, a dialogo aperto, lo serve anche su `http://<IP>:8080` per leggerlo dal telefono sullo stesso hotspot. Il registro (`files/launcher.log`, max ~96 KB) raccoglie avvio, Wi-Fi e errori dei server di percorso; il gestore dei crash scrive `files/crash.log`. **Mai provata sull unità.**
- Dati reali dell'unità (menu Fabbrica: Car Settings, codice `000000`; le Opzioni sviluppatore restano bloccate, nessuna porta USB, ADB impossibile): RAM 4 GB, memoria 64 GB, "Info monitor" `2400*900` (stesso rapporto di 1920x720: probabile pannello fisico vs risoluzione di rendering, da confermare con la Diagnostica), protocollo CAN `Raise->Mazda->CX_R02` (profilo CX-5, non Mazda 2), sistema `AJ_2025.10.11.09_3_2424`, MCU `CVD1810-WJ_25.03.05_399`. Impostazioni utili: "Boot Veloce" (cold start dopo 3 giorni), "Navigatore di avvio" (lasciare OFF).
- L'orologio grande non c'è più: l'utente ha scelto solo musica e mappa. Quello piccolo nel dock si può togliere se non gli piace.
- Funzioni scartate: velocità GPS, meteo

## File principali
- `app/src/main/java/it/gabriele/mazdalauncher/MainActivity.java`: tutta la logica
- `app/src/main/res/layout/activity_main.xml`, `dock_item.xml`, `item_app.xml`, `item_app_row.xml`; stili in `values/styles.xml`
- `WifiHelper.java`, `MicTest.java`, `ObdClient.java`, `GaugeView.java`, `Route.java`, `MediaListenerService.java`: classi di supporto
- `LEGGIMI.md`: istruzioni per l'utente
- `anteprime/`: cartella con tutte le anteprime di design (`anteprima_snella_A..D` = proposte di layout più snello, **non ancora scelte**)

## Stato
- Versione attuale: **v2.39** (`versionCode 46`; v2.39: Diagnostica; v2.38: lo screensaver aggiorna il brano; v2.37: lo swipe sulla card è gestito in dispatchTouchEvent). Tutto il lavoro è su `main` (PR fino alla #19 più il merge diretto della v2.35), nessun commit in sospeso. Il primo passo di ogni sessione resta controllare che la build di GitHub Actions passi.
- **Mai provato sull'autoradio** (scritto senza poter testare): v2 (design Mazda Connect), v2.9 (5 schede: OBD2, salvataggio automatico del parcheggio, scadenze), v2.16-2.18 (navigazione: OSRM via TLS/http, voce TTS, mappa ruotata e suo peso sulla GPU), v2.19-2.21 (riconnessione Wi-Fi, schede nel dock, pannello volume/luminosità), test microfono e QR del parcheggio, v2.29-2.35 (slider verticale, aggiornamento dal cassetto, screensaver, temi GTA con font). Da verificare soprattutto: l'hotspot si riaggancia davvero? La freccia GPS è abbastanza fluida senza interpolazione?
- Pacchetti predefiniti delle schede Telefono e Radio (com.syu.*, com.microntek.*) **ipotizzati**: vanno verificati sull'unità reale.
- Da verificare sull'unità: la mappa scura con colori invertiti è leggibile? Il GPS dà la posizione dentro osmdroid? Il permesso di posizione viene chiesto al primo avvio.
- Densità dello schermo sconosciuta (probabilmente 160 o 240 dpi): controllare che gli elementi entrino senza essere tagliati.
- In sospeso: l'utente non ha ancora scelto tra le anteprime di design più snello A, B, C, D.
- L'utente prova l'autoradio con il quadro in ACC, a motore spento, per sessioni brevi.
