# Živák

Jednoduchý přehrávač živé televize pro Android TV, Google TV a telefony s Androidem. Bez serveru, bez účtu, bez reklam a bez sledování.

> **Důležité: Živák je prázdný přehrávač.**
> Nenabízím žádné IPTV playlisty, žádné přístupy, žádný program (EPG) ani nic jiného. Vše je jen mezi Živákem, tebou a internetem. Co si tam nahraješ, na to budeš koukat.
> Používej jen zdroje, ke kterým máš právo. Za obsah, který si do aplikace přidáš, odpovídáš ty sám. Autor Živáka žádný obsah nedodává, nezprostředkovává ani nezná a aplikace žádný obsah neobsahuje.

## Co umí

- Přehrává živé vysílání z tvého zdroje: **playlist M3U** (adresa nebo soubor), **Xtream Codes** (živá televize a u každého zdroje volitelně i filmy a seriály ze serveru) a **program XMLTV**.
- Filmy a seriály z Xtream: procházení podle kategorií, detail s plakátem a popisem (jen to, co pošle tvůj server), vyhledávání, pokračování od místa přerušení a vlastní seznamy (oblíbené, ke shlédnutí, shlédnuto). Funkce je ve výchozím stavu vypnutá a zapíná se u každého zdroje zvlášť. Nic se nenačítá z žádných jiných databází, jen ze serveru, který si sám zadáš.
- Všechno se stahuje a zpracovává přímo v aplikaci, žádný server. Program se ukládá do telefonu nebo televize, i velké soubory.
- Víc zdrojů najednou. Z každého si vybereš skupiny a kanály, které chceš vidět, a skupiny si seřadíš po svém.
- **Archiv (zpětné přehrávání):** u kanálů, kde ho nabízí tvůj zdroj (Xtream timeshift, M3U s údajem catchup), pustíš odvysílaný pořad od začátku. U Xtream zdrojů s archivem si Živák po stažení programu dotáhne od serveru i program za minulé dny (až podle délky archivu, obvykle 7 dní), aby šly pořady z celého týdne rovnou pouštět. Když server na jednu adresu archivu neodpoví, Živák zkusí další běžné tvary adresy. Když se pořad z archivu pouští o hodinu dřív nebo později než v programu (u některých serverů), nastav v Nastavení „Archiv: posun času“. Živák se navíc snaží zjistit skutečné hodiny serveru a podle nich archiv nastavit sám. Živák žádný archiv nemá, jen využije ten, který má tvůj zdroj.
- Program se při obnovení nezkracuje: dny, které už jsou uložené, zůstanou, takže se historie postupně hromadí (7 nebo 10 dní zpět podle nastavení).
- Přehled programu (mřížka) s dny zpět i dopředu (až 14 dní, podle toho, co nabízí tvůj zdroj programu; dny se přepínají klepnutím, barevnými tlačítky nebo šipkou na kraji dne), informační lišta, oblíbené kanály, poslední kanály, vyhledávání, přejmenování kanálů, ruční posun programu.
- Přepínání zvukových stop a titulků, vlastní vzhled titulků (barvy, pozadí, velikost), posun času titulků, automatický výběr zvuku a titulků u filmů, info o souboru (rozlišení, kodek, HDR, stopy), časovač usnutí, automatická snímková frekvence.
- Obraz vždy ve správném poměru stran. Režimy: celý obraz, napůl (vyplní displej telefonu), bez černých pruhů, přiblížit a vlastní přiblížení dvěma prsty.
- Ovládání dálkovým ovladačem (šipky, OK, číselné klávesy, barevná tlačítka) i dotykem na telefonu.
- Žádný Google Play, žádné služby Googlu, žádná analytika.

## První spuštění

1. Nainstaluj APK z [vydání](https://github.com/zivaktv/zivak/releases).
2. Při prvním spuštění vyber **Přidat playlist M3U** nebo **Přihlásit se přes Xtream Codes**.
3. Zadej adresu (nebo vyber soubor) od svého poskytovatele. Program XMLTV můžeš přidat jako další zdroj nebo ho zadat u playlistu.
4. V **Nastavení, Moje zdroje** si u každého zdroje nastavíš **Co z něj zobrazit**: skupiny, kanály a pořadí skupin.

## Ovládání

**Dálkový ovladač při sledování:** nahoru a dolů přepíná kanály, číslice a OK přepnou na zadané číslo, OK otevře seznam kanálů, podržení OK rychlou nabídku, doprava ukáže program kanálu, červená mřížku programu, žlutá zvuk a modrá titulky.

**Telefon:** klepnutí ukáže informační lištu, druhé klepnutí seznam kanálů, dlouhé podržení rychlou nabídku, dvojité klepnutí přepne celý obraz a tvoje nastavení obrazu, dva prsty obraz přiblíží.

Kompletní popis všech funkcí je v [podrobném návodu](NAVOD.md).

## Instalace mimo Google Play

Živák se distribuuje jen jako APK na GitHubu.

- **Televize:** v nastavení povol instalaci z neznámých zdrojů pro aplikaci, kterou APK otevíráš (správce souborů nebo prohlížeč).
- **Telefon:** při instalaci povol neznámé zdroje pro danou aplikaci. Google chystá ověřování vývojářů i u aplikací mimo Play, takže může být na některých telefonech potřeba pokročilejší postup instalace. Aktuální stav hledej v dokumentaci svého zařízení a Googlu.
- **Ověření souboru:** u každého vydání je soubor `SHA256SUMS.txt`. Kontrolní součet APK zjistíš na Windows příkazem `certutil -hashfile zivak-0.5.2.apk SHA256` a porovnáš ho. APK je podepsané klíčem s otiskem SHA-256 certifikátu:
  `10:EB:31:E7:85:ED:99:D9:9F:98:DB:17:A3:4B:F2:21:BE:91:51:A9:18:3A:04:D0:C9:C4:01:3E:C0:7C:C1:53`

## Co Živák nedělá

- Nenabízí, nehledá ani nedoporučuje žádný obsah ani poskytovatele.
- Nenačítá plakáty, popisy ani hodnocení z žádných externích databází. Filmy a seriály ukazuje jen tak, jak je pošle tvůj Xtream server.
- Neobchází žádnou ochranu obsahu. Streamy chráněné DRM se nepřehrají.

## Sestavení ze zdrojových kódů

Potřebuješ Android Studio, nebo JDK 17, Gradle 8.14 a Android SDK 35.

```
gradle assembleRelease
```

Bez souboru `keystore.properties` vznikne nepodepsané APK. Vlastní podpisový klíč a `keystore.properties` do repozitáře nepatří (jsou v `.gitignore`).

## Licence

Živák je svobodný software pod licencí **GNU GPL v3**. Můžeš ho používat, studovat, upravovat a šířit, ale upravenou verzi musíš šířit pod stejnou licencí a se zdrojovými kódy. Plné znění je v souboru [LICENSE](LICENSE). Použité knihovny (Media3, Jetpack Compose, OkHttp, Coil) jsou pod licencí Apache 2.0. Pro zvuk AC3, E-AC3 a DTS na zařízeních bez vlastního dekodéru je přibalený softwarový dekodér FFmpeg pro Media3 (balíček `org.jellyfin.media3:media3-ffmpeg-decoder`, FFmpeg je pod licencí LGPL).

## English summary

Živák is an empty live-TV player for Android TV, Google TV and Android phones. It ships with no channels, playlists or program guides: you add your own M3U, Xtream (live TV, optional movies and series from your own server) or XMLTV source, and everything is processed on your device with no server. Use only sources you have the right to use. GPL v3, distributed as an APK on GitHub only.
