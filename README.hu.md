# Nyali Phone

*English: [README.md](README.md)*

Saját, magyar nyelvű Android tárcsázó (alapértelmezett telefonapp). A keresője tényleg megtalálja
az embereket, és hívás közben megmutatja, ki hív és mi tudható róla. Verzió: 0.3.0, csak kézi
telepítéssel (APK).

## Mit tud

- **Alapértelmezett telefonapp**: saját hívásképernyő felvétellel, elutasítással, bontással,
  némítással, kihangosítással és tárcsázóval hívás közben. A bejövő hívás lezárt képernyőn is
  feljön.
- **Névjegykeresés**: a vezeték- és keresztnevet bármelyik sorrendben megtalálja, szó elejére is,
  ékezet nélkül is (`csoti` megtalálja a `Csóti`-t). Keres a cégnévben, a megjegyzésben és a
  telefonszámban is; a `+36`, `0036` és `06` előtagot azonosnak veszi.
- **T9 a billentyűzeten**, a régi Nokiás módon: a magyar betűk a helyükön vannak (á a 2-esen,
  ő a 6-oson, ű a 8-ason), bármelyik névszó elejére, mindkét névsorrendre és a kezdőbetűkre is talál.
  Sorrend: a szó eleji találat, utána a kedvencek, a gyakran hívottak, végül a magyar ABC.
- **Hívó adatai a hívásképernyőn**: név, fotó, cég, a hozzá kapcsolódó utolsó (90 napra
  visszamenőleg) és következő (60 napon belüli) naptárbejegyzés, valamint az utolsó SMS vele.
- **Naptárbejegyzés a telefonszám alapján**: ha a hívó száma szerepel egy bejegyzés címében,
  leírásában vagy helyszínében, bármilyen írásmódban, a képernyő megmutatja a bejegyzést.
  Ismeretlen számnál is ("Naptárban szerepel ez a szám"). A dátumokat, időpontokat, árakat és
  rövid azonosítókat nem nézi telefonszámnak.
- **Névjegyek kezelése**: egy névjegyen hosszan nyomva Hívás, SMS, Részletek, Szerkesztés, Törlés.
  A szerkesztés és az új névjegy a telefon saját névjegyszerkesztőjével megy; ismeretlen számot
  a billentyűzetről vagy az előzményekből el lehet menteni. A törlés megerősítést kér.
- **ABC-oszlop** a Névjegyek oldal jobb szélén, mint egy telefonregiszterben: koppintásra vagy
  húzásra odaugrik, húzás közben nagy betű látszik, a listában betűnként fejlécek vannak.
- **Üveg hatású hívásképernyő**: a hívó fotója elmosva a háttérben, előtte matt, áttetsző kártyák,
  nagy kerek fotó, áttetsző felvétel- és elutasítás-gomb (felfelé húzással is felvehető).
  A fehér szöveg olvashatóságát egységteszt ellenőrzi.
- **Fotók mindenhol**: a listákban, az előzményekben, a hívásképernyőn és az értesítésben is.
  Ha nincs fotó, színes kör a kezdőbetűvel.
- **Fülek**: Kedvencek (nagy fotós rács, koppintásra hív), Előzmények, Névjegyek, Billentyűzet.
- Világos és sötét téma a rendszer szerint.

Az app nem használ internetet, semmit nem küld ki. A `CallerInsightProvider` egy előkészített,
üres bővítési pont egy későbbi, külső hívóinformáció-forráshoz.

## Engedélyek és mire kellenek

| Engedély | Mire |
|---|---|
| READ_CONTACTS | nevek, keresés, a hívó neve |
| WRITE_CONTACTS | csak törléshez; az első törlésnél kéri |
| READ_CALL_LOG | Előzmények, gyakoriság szerinti sorrend |
| CALL_PHONE | hívásindítás |
| READ_PHONE_STATE | a telefonapp-szerephez |
| ANSWER_PHONE_CALLS | felvétel az értesítésből |
| READ_CALENDAR | utolsó és következő naptárbejegyzés |
| READ_SMS | utolsó SMS a hívóval |
| POST_NOTIFICATIONS | bejövő és folyamatban lévő hívás értesítése |
| USE_FULL_SCREEN_INTENT | bejövő hívás lezárt képernyőn |

Minden engedély elhagyható: ami nincs megadva, az a funkció kikapcsol, és egy rövid magyar
tipp jelzi.

## Fordítás

Kell hozzá Android SDK (platform 36, build-tools 36) és JDK 21.

```
./gradlew :app:testDebugUnitTest :app:assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk  (csak arm64-v8a)
```

A `local.properties` fájlban az `sdk.dir` mutasson az SDK-ra.

## Telepítés

```
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Az első indításkor a beállító képernyő végigvezet: (1) alapértelmezett telefonapp, (2) engedélyek,
(3) teljes képernyős bejövő hívás (Android 14+), (4) Xiaomi-telefonon a lezárt képernyős
megjelenítés.

## Xiaomi / HyperOS

Xiaomin a lezárt képernyős híváshoz a MIUI saját engedélyei is kellenek. A beállító képernyő
gombja megnyitja ezeket. A menünevek tájékoztató jellegűek, verziónként eltérhetnek:

- Egyéb engedélyek: Megjelenítés a zárolási képernyőn
- Egyéb engedélyek: Felugró ablakok megjelenítése háttérben

## Ismert korlátok (0.3.0)

- Eddig egy Xiaomi telefonon próbáltuk: a beállítás, a telefonapp-szerep, a keresés és a T9
  működik. A híváskezelés (felvétel, lezárt képernyő, kihangosítás), a naptári számegyezés és a
  névjegyszerkesztés tesztelése folyamatban van.
- Nincs konferenciahívás, hívásváltás, Bluetooth-útválasztó, hívásletiltás, hangposta,
  hívásrögzítés és videohívás.
- Az SMS-hez READ_SMS kell; egyes gyártói rendszerek korlátozhatják.
- Csak debug-aláírású build.

## Licenc

MIT, lásd a `LICENSE` fájlt.
