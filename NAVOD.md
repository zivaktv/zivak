# Živák: podrobný návod

Platí pro verzi 0.5.2. Živák je **prázdný přehrávač živé televize**. Neobsahuje ani nenabízí žádné kanály, playlisty, přístupy ani program. Vše je jen mezi Živákem, tebou a internetem. Co si tam nahraješ, na to budeš koukat. Používej jen zdroje, ke kterým máš právo.

## Obsah

1. [Instalace](#1-instalace)
2. [První spuštění a přidání zdroje](#2-první-spuštění-a-přidání-zdroje)
3. [Televizní program (XMLTV)](#3-televizní-program-xmltv)
4. [Ovládání ovladačem](#4-ovládání-dálkovým-ovladačem)
5. [Ovládání dotykem na telefonu](#5-ovládání-dotykem-na-telefonu)
6. [Skupiny a kanály: co zobrazit a jak seřadit](#6-skupiny-a-kanály-co-zobrazit-a-jak-seřadit)
7. [Úpravy jednoho kanálu](#7-úpravy-jednoho-kanálu)
8. [Obraz na obrazovce](#8-obraz-na-obrazovce)
9. [Zvuk a titulky](#9-zvuk-a-titulky)
10. [Usínání](#10-usínání)
11. [Přehled nastavení](#11-přehled-nastavení)
12. [Časté dotazy a řešení potíží](#12-časté-dotazy-a-řešení-potíží)
13. [Hlášení chyby](#13-hlášení-chyby)
14. [Soukromí](#14-soukromí)

---

## 1. Instalace

Živák se šíří **jen jako APK na GitHubu**, ne přes Google Play.

1. Na stránce vydání stáhni `zivak-X.Y.Z.apk` a soubor `SHA256SUMS.txt`.
2. Volitelně ověř, že se APK nezměnilo. Na Windows: `certutil -hashfile zivak-X.Y.Z.apk SHA256`. Výsledek musí být stejný jako v `SHA256SUMS.txt`.
3. **Telefon:** otevři stažený soubor. Android se zeptá, jestli povolit instalaci z neznámých zdrojů pro aplikaci, ze které soubor otevíráš (prohlížeč, správce souborů). Povol to a dokonči instalaci.
4. **Televize (Android TV, Google TV):** nejpohodlnější je soubor dostat na flashku nebo přes aplikaci pro přenos souborů a otevřít ho ve správci souborů na televizi. V nastavení televize je třeba povolit instalaci z neznámých zdrojů pro tuhle aplikaci.
5. Aktualizace se instaluje přímo přes starou verzi. Zdroje a nastavení zůstanou.

Požadavky: Android 6.0 a novější. Aplikaci pozná televize i telefon.

## 2. První spuštění a přidání zdroje

Při prvním spuštění je Živák prázdný a nabídne přidání zdroje. Později ho najdeš v **Nastavení, Moje zdroje**, nebo v rychlé nabídce (podrž OK, Zdroje).

Zdroj je buď **playlist s kanály** (M3U nebo Xtream), nebo **televizní program** (XMLTV). Můžeš jich mít víc.

### Playlist M3U
1. **Přidat playlist M3U.**
2. **Adresa:** zadej adresu playlistu (začíná `http://` nebo `https://`). Nebo vyber **Vybrat soubor místo adresy** a otevři soubor `.m3u` či `.m3u8` ze zařízení. Soubor musí zůstat na zařízení.
3. **Uložit.** Živák stáhne a zpracuje kanály. Počkej, až se dole přestane ukazovat stahování.
4. Nepovinně vyplň **Název** zdroje, ať se v nabídkách snadno poznáš.

Živák umí běžné značky playlistu včetně identifikace přehrávače (`User-Agent`), referreru a časového posunu u jednotlivých kanálů. Filmy a seriály z playlistu M3U se vynechají, zůstává jen živé vysílání. Filmy a seriály umí Živák jen u zdroje Xtream.

### Xtream Codes
1. **Přihlásit se přes Xtream Codes.**
2. Vyplň **Server**, **Uživatel** a **Heslo**. Heslo zůstává jen v tomto zařízení.
3. **Formát vysílání:** HLS (m3u8) je výchozí. Pokud některé kanály nejdou, zkus přepnout na TS.
4. **Uložit.** Načtou se živé kanály a skupiny.
5. Chceš-li i filmy a seriály, otevři zdroj v **Moje zdroje** a zapni **Filmy a seriály ze serveru**. Je to nastavení každého zdroje zvlášť a ve výchozím stavu je vypnuté.

### Filmy a seriály (jen Xtream)
- Otevři je z rychlé nabídky (**Filmy a seriály**), z **Nastavení** nebo tlačítkem **Filmy** v seznamu kanálů. Máš-li víc Xtream zdrojů se zapnutou funkcí, přepínáš mezi nimi v horní liště.
- OK na filmu otevře **detail**: plakát, název a údaje (rok, žánr, délka, hodnocení, režie, herci, děj), a to jen tak, jak je pošle tvůj server. Co server neposlal, se nezobrazí. Odtud film spustíš tlačítkem **Přehrát** (nebo **Pokračovat**). U seriálu je popis nad seznamem dílů.
- Vlevo jsou kategorie tak, jak je pošle server. Je tam i **Naposledy** a **Hledat**. Seriály mají seznam dílů po sezónách.
- Při přehrávání: šipky doleva a doprava ±10 s (podržení ±30 s), nahoru a dolů ±1 minuta, OK pauza, **podržení OK otevře nabídku** (zvuk, titulky, obraz, informace o souboru; funguje i na ovladačích bez barevných tlačítek), červená mění režim obrazu, zelená ukáže info o souboru, žlutá zvuk a modrá titulky. Na telefonu je ovládání dotykem s posuvníkem a tlačítky. Režim obrazu a přiblížení prsty fungují stejně jako u živé televize.
- Živák si pamatuje místo, kde jsi skončil, a při dalším spuštění nabídne **Pokračovat od**. Další díl seriálu se spustí sám.
- **Oblíbené, Ke shlédnutí, Shlédnuto:** u filmu nebo seriálu podrž OK (na telefonu dlouhé klepnutí) a vyber seznam. U dílu seriálu jde označit shlédnuto dlouhým klepnutím. Dokoukaný film nebo díl se označí sám.
- Plakáty a údaje bere Živák jen ze serveru, který jsi zadal. Z žádných jiných databází se nic nenačítá.
- Když film nemá zvuk: zkontroluj řádek **Zvuk** nahoře v přehrávači (typ stopy) a v dialogu **Zvuk** zkus vypnout **Průchod zvuku**. Zvuk AC3, E-AC3 a DTS umí Živák dekódovat sám, jen to může zatížit slabší zařízení.

### Soubor nejde vybrat
Pokud televize nemá správce souborů, tlačítko to řekne. Použij v tom případě adresu.

### Úprava a smazání zdroje
Klepni na zdroj v **Moje zdroje**. Můžeš změnit adresu, název, přihlášení, program a posun času. **Smazat zdroj** smaže i jeho kanály, program a tvoje úpravy kanálů. Přepínačem **Zdroj je zapnutý / vypnutý** ho můžeš dočasně vypnout, aniž bys ho mazal.

### Obnova
Seznam kanálů a program se obnovují sami v intervalu z nastavení (6, 12 nebo 24 hodin). Hned jde obnovit v **Nastavení, Obnovit kanály a program teď**. Volitelně se obnoví i při každém spuštění.

## 3. Televizní program (XMLTV)

Program (EPG) není nutný, kanály fungují i bez něj.

Zdroj programu může být:
- uvedený přímo v playlistu (Živák ho najde sám),
- **Xtream** poskytuje program ze serveru,
- samostatný zdroj **Televizní program (adresa XMLTV)**. Adresa může končit `.xml` i `.xml.gz`.

U zdroje můžeš v řádku **Program XMLTV** zadat vlastní adresu a v řádku **Program použít pro** určit, pro které zdroje playlistu se má použít. Ruční volba u kanálu má vždy přednost.

**Jak Živák přiřazuje program ke kanálu:** nejdřív podle ruční volby u kanálu, potom podle značky `tvg-id`, nakonec podle podobnosti názvu. Když program nesedí, viz [řešení potíží](#12-časté-dotazy-a-řešení-potíží).

Velké soubory programu se zpracovávají průběžně a ukládají se do zařízení, takže nezahltí paměť. Ukládají se jen pořady kanálů, které máš ve zdrojích.

## 4. Ovládání dálkovým ovladačem

### Při sledování
| Tlačítko | Co udělá |
|---|---|
| Nahoru / Dolů | další / předchozí kanál |
| Číslice, potom OK | přepne na kanál s tím číslem |
| OK (krátce) | otevře seznam kanálů |
| OK (podržet) | rychlá nabídka (program, zvuk, titulky, obraz, usínání, zdroje, nastavení) |
| Doleva | seznam kanálů |
| Doprava | program tohoto kanálu |
| Info | podrobnosti o pořadu a streamu |
| Červená nebo Guide | mřížka programu |
| Zelená | seznam kanálů |
| Žlutá | výběr zvukové stopy |
| Modrá | titulky |
| Menu nebo Settings | rychlá nabídka |
| Poslední kanál | vrátí na předchozí kanál |
| Play/Pauza | pozastaví nebo spustí |
| Přetáčení zpět | o 10 sekund zpět (jen když to vysílání dovolí) |
| Přetáčení vpřed | zpět na živé vysílání |
| Zpět | zavře dialog, nebo se zeptá, jestli aplikaci ukončit |

Tlačítka se liší podle ovladače. Co přesně ovladač posílá, uvidíš v **Nastavení, Diagnostika kláves**.

### V seznamu kanálů
- Nahoře je název skupiny. Šipkami doleva a doprava na tomto řádku, nebo **žlutým tlačítkem**, měníš skupinu: Všechny, Oblíbené, Naposledy a skupiny z tvých zdrojů.
- **Zelená** nebo **Info** nastaví vyhledávání. Piš část názvu.
- **Červená** otevře mřížku programu, **modrá** nastavení.
- OK na kanálu ho přehraje.
- Podržení OK nebo tlačítko Menu otevře **možnosti kanálu** (viz další kapitola).
- Na řádku kanálu: doprava program kanálu, doleva zpět k videu.

### V mřížce programu
- Šipky se pohybují po kanálech a pořadech.
- **Žlutá** nebo kanál mínus: den zpět. **Modrá** nebo kanál plus: den dopředu. **Červená**: teď. Den jde přepnout i klepnutím na něj v horním řádku, nebo šipkou doprava na posledním pořadu dne (doleva na prvním). Řádek dnů se posouvá za vybraným dnem.
- OK přehraje vybraný kanál. U odvysílaného pořadu s archivem (viz kapitola Archiv) pustí pořad od začátku.
- Dny zpět se nabízejí podle toho, kolik programu je uloženo (Nastavení, Televizní program, Uchovat zpětně).
- V rohu se může ukazovat náhled kanálu (jde vypnout v nastavení).

## 5. Ovládání dotykem na telefonu

| Gesto | Co udělá |
|---|---|
| Klepnutí | ukáže informační lištu s pořadem |
| Druhé klepnutí, dokud je lišta vidět | otevře seznam kanálů |
| Podržení prstu | rychlá nabídka |
| Dvojité klepnutí | přepne mezi celým obrazem a tvým posledním nastavením obrazu |
| Dva prsty od sebe nebo k sobě | přiblíží nebo oddálí obraz, poměr stran se nemění |

V seznamu a v mřížce programu se posouvá prstem. Šipky `‹` a tlačítka jsou klepací.

## 6. Skupiny a kanály: co zobrazit a jak seřadit

Máš-li víc zdrojů nebo velký playlist, nastav si, co chceš vidět.

Cesta: **Nastavení, Co zobrazit**, nebo u zdroje **Co z něj zobrazit**.

1. Vyber zdroj. Vidíš jeho skupiny, u každé „kolik z kolika kanálů je zapnuto“.
2. **OK** na skupině ji zapne nebo vypne (zaškrtávací políčko).
3. **Doprava** (nebo `›`) otevře kanály ve skupině. Tam je zapínáš a vypínáš po jednom.
4. **Zobrazit vše**, **Skrýt vše** a **Hledat** pracují s celým seznamem, nebo jen s nalezenými položkami.
5. **Nové skupiny rovnou zobrazit** určuje, co se stane se skupinou, kterou zdroj přidá později. Dnešní skupiny to nemění.

Skupiny stejného jména z více zdrojů jsou při sledování sloučené do jedné.

### Pořadí skupin
V seznamu skupin stiskni **Řadit**.
- **Ovladač:** OK na skupině ji uchopí, šipky nahoru a dolů ji posouvají, OK ji pustí. Zpět nejdřív skupinu pustí, potom ukončí řazení.
- **Telefon:** šipky ▲ ▼ u každé skupiny.
- **Seřadit A až Z** seřadí všechny skupiny abecedně. **Pořadí ze zdroje** vrátí původní.

Pořadí skupin je společné pro všechny zdroje a projeví se i v seznamu kanálů při sledování.

### Pořadí kanálů
- **Nastavení, Řazení kanálů:** podle zdroje, nebo podle abecedy.
- Ruční pořadí: v seznamu kanálů podrž OK na kanálu a vyber **Posunout o místo výš** nebo **níž**. Posouvá se v rámci právě zobrazené skupiny.
- **Zrušit ruční pořadí kanálů** vrátí všechno do výchozího stavu.

### Oblíbené a skryté
- Oblíbený kanál se označí v možnostech kanálu a je vidět ve skupině **Oblíbené**.
- Skrytý kanál zmizí ze seznamů. Vrátíš ho v **Nastavení, Skryté kanály**.
- **Naposledy** je skupina naposledy sledovaných kanálů. Řadí se sama.

## 7. Úpravy jednoho kanálu

V seznamu kanálů podrž OK (nebo Menu) na kanálu. Možnosti:

- **Program kanálu:** pořady na další dny. U kanálu s archivem i odvysílané pořady (označené ARCHIV).
- **Přejmenovat:** přepíše název jen v Živákovi.
- **Posunout o místo výš / níž:** ruční pořadí.
- **Program (EPG):** automaticky, bez programu, nebo ručně vybraný z nabídky programu. Použij, když automatika nepřiřadí správný program.
- **Posun času programu:** po krocích ±30 minut. Použij, když program sedí, ale je o hodinu jinde (časové pásmo poskytovatele).
- **Dekodér:** přepínač hardwarový a softwarový. Pomůže u kanálu, kde není obraz nebo zvuk, ale jinde vše funguje.
- **Přidat do oblíbených** a **Skrýt kanál** (skrytý kanál vrátíš v Nastavení, Skryté kanály).

Posun času jde nastavit i celému zdroji (v úpravě zdroje, **Posun programu**).

## 8. Obraz na obrazovce

Přepíná se v **Nastavení, Obraz na obrazovce**, v rychlé nabídce, nebo dvojitým klepnutím na telefonu.

| Režim | Popis |
|---|---|
| celý obraz | nic se neořízne ani nezdeformuje, na telefonu jsou černé pruhy po stranách |
| napůl (vyplní displej) | výchozí. Na širším displeji lehce ořízne nahoře a dole a lehce roztáhne, aby byl displej plný. Na televizi 16:9 beze změny |
| bez černých pruhů | Živák změří černé pruhy přímo ve vysílání a obraz o ně zvětší, ale jen tolik, aby se nic z obrazu neořízlo. Zvětšení přijde za pár sekund po ověření |
| přiblížit | obraz vyplní celou plochu a ořízne kraje, bez deformace |
| vlastní (prsty) | přiblížení dvěma prsty. Zapamatuje se |

Na televizi 16:9 se většina režimů neprojeví, protože obraz už plní celou obrazovku.

Další věci v **Nastavení, Přehrávání**:
- **Automatická snímková frekvence (AFR):** televize se pokusí přepnout na frekvenci obrazu vysílání.
- **Vyrovnávací paměť:** větší paměť pomůže u slabého internetu a nestabilních streamů, ale přepnutí kanálu trvá déle.
- **Průchod zvuku (soundbar Dolby/DTS):** pošle zvuk soundbaru beze změny. Vypni, pokud zvuk nejde, nebo chceš běžný stereo zvuk.
- **Při otevření seznamu zastavit video:** šetří data a výkon při procházení.

## 9. Zvuk a titulky

- **Zvuk (stopa):** žlutá, nebo v rychlé nabídce. Vyber jazyk a formát, pokud jich vysílání nabízí víc.
- **Titulky:** modrá, nebo v rychlé nabídce. Zapneš či vypneš a vybereš jazyk.
- **Vzhled a časování titulků:** při přehrávání v nabídce **Titulky** vyber **Vzhled a časování titulků…**, nebo v Nastavení **Titulky: ukázka a doladění**. Okno má živou ukázku a umí:
  - **barvu:** bílá, žlutá, zelená, azurová, purpurová, šedá nebo vlastní (zadáš šest znaků kódu barvy, třeba `FFD700`),
  - **pozadí:** bez pozadí (jen obrys), poloprůhledné, černé, tmavě šedé nebo vlastní (šest znaků, nebo osm znaků s průhledností),
  - **velikost** od 70 do 220 % a **výšku** titulků,
  - **posun času:** tlačítka −1 s, −0,1, +0,1 a +1 s a nulu. Plus znamená, že se titulky objeví později, mínus dříve. U každého dalšího videa se posun vrátí na výchozí hodnotu, kterou nastavíš tlačítkem **Uložit tento posun jako výchozí**, nebo v Nastavení,
  - **zapnutí a vypnutí titulků**.
  Obrázkové titulky (PGS, DVB) se posouvají v čase, ale barvu a velikost nemění.
- **Automatický výběr zvuku a titulků (filmy a seriály):** má-li film české audio, vybere se. K českému audio se zapnou české vynucené titulky, pokud jsou. Není-li české audio, ale je anglické, vybere se anglické a zapnou se české titulky, pokud jsou. Jinak se nic nemění a tvoje ruční volba má vždy přednost. Jde vypnout v Nastavení (**Filmy: automaticky vybrat zvuk a titulky**).
- **Info o souboru:** při přehrávání zelená, podržení OK (nabídka), tlačítko Info u ovladače (po zobrazení lišty), tlačítko **Info** na telefonu, nebo **Info o souboru** v nabídce Zvuk. Ukáže kontejner, velikost, délku, datový tok, video (kodek, rozlišení, snímková frekvence, HDR, barevná hloubka) a všechny stopy zvuku a titulků. Údaje zjišťuje přehrávač z toho, co pošle tvůj server.

## 10. Usínání

V rychlé nabídce nebo v **Nastavení, Spustit usínání**: za 15, 30, 45, 60 nebo 90 minut, případně **do konce pořadu**. Na konci se obraz a zvuk postupně ztlumí, délku nastavíš v **Délce stmívání**. Libovolné tlačítko během stmívání usínání prodlouží o 15 minut. Po vypnutí obrazovky ji libovolné tlačítko probudí.

## 11. Přehled nastavení

**Zdroje:** moje zdroje, obnovit teď, interval obnovy, obnova při spuštění, identifikace přehrávače (User-Agent: Živák, jako VLC, vlastní).

**Přehrávání:** obraz na obrazovce, vyrovnávací paměť, AFR, průchod zvuku, zastavení videa v seznamu.

**Televizní program:** kolik dnů dopředu stahovat (1 až 14) a jak dlouho uchovat zpětně (až 14 dní). Po změně se program sám stáhne znovu. Víc dnů, než má tvůj zdroj programu, nezískáš. Server může při příliš častém stahování dočasně odmítnout požadavky (chyba 429), pak chvíli počkej, náhled kanálu v mřížce.

**Vzhled:** velikost písma, titulky (výška, barva, pozadí, velikost, výchozí posun, ukázka a doladění), průhlednost panelu, hodiny v rohu.

**Kanály:** co zobrazit, skryté kanály, řazení kanálů, zrušení ručního pořadí.

**Usínání:** spuštění a délka stmívání.

**O aplikaci:** diagnostika kláves, záznam událostí (log), informace o verzi, **Smazat všechna data** (zdroje, hesla, oblíbené, program i nastavení, nejde vrátit).

## 12. Časté dotazy a řešení potíží

**Kde seženu playlist nebo přístup?**
Živák žádný nenabízí a nedoporučuje. Zdroje si každý obstarává sám a používá jen ty, ke kterým má právo. Odkazy na playlisty a přístupy se ve veřejných kanálech Živáka nesdílejí.

**Po přidání zdroje nejsou žádné kanály.**
Počkej, až dokončí stahování. Zkontroluj adresu a připojení. Pokud je seznam velký, může zpracování trvat déle. Pokud se zobrazí „Všechny kanály jsou skryté“, otevři **Co zobrazit** a skupiny zapni.

**Kanál nehraje, zobrazí chybu nebo se jen točí kolečko.**
- Zkus jiný kanál stejného zdroje. Pokud nejde nic, problém je v zdroji nebo připojení.
- U kanálu zkus **Dekodér: softwarový**.
- U zdroje Xtream zkus přepnout **Formát vysílání** na TS.
- Zvětši **Vyrovnávací paměť**.
- Některé zdroje vyžadují jinou identifikaci přehrávače: **Nastavení, Identifikace přehrávače**, zkus „Jako VLC“.
- Streamy chráněné DRM Živák nepřehraje.

**Obraz je, ale není slyšet zvuk (nebo naopak).**
Vyber jinou zvukovou stopu (žlutá). Zkus vypnout **Průchod zvuku**. U kanálu zkus softwarový dekodér.

**Program (EPG) chybí nebo patří jinému kanálu.**
V možnostech kanálu otevři **Program (EPG)** a vyber správný ručně, nebo **Bez programu**. Zkontroluj, že máš program přidaný jako zdroj a v řádku **Program použít pro** je správný zdroj.

**Program je o hodinu posunutý.**
V možnostech kanálu nebo u zdroje nastav **Posun času programu** (±30 minut).

**Po obnově jsem přišel o oblíbené nebo pořadí.**
Oblíbené, přejmenování a pořadí se ukládají u kanálu. Pokud poskytovatel kanál změní, může ho Živák brát jako nový.

**Obraz je zdeformovaný nebo oříznutý.**
Změň **Obraz na obrazovce**. „Celý obraz“ nic neořízne ani nedeformuje.

**Zvuk jiných aplikací mlčí po odchodu z Živáka.**
Od verze 0.1.4 se při odchodu z aplikace přehrávání uvolní. Pokud to u tebe nastane, nainstaluj poslední vydání.

**Ovladač nedělá, co čekám.**
V **Nastavení, Diagnostika kláves** uvidíš, co ovladač posílá. Pošli to do hlášení chyby.

**Chci všechno smazat a začít znovu.**
**Nastavení, Smazat všechna data.** Smažou se zdroje včetně hesel, oblíbené, program a nastavení. Nejde to vrátit.

**Je Živák na Google Play?**
Není a nebude. Šíří se jen na GitHubu.

## 13. Hlášení chyby

Pomoz tím, že napíšeš:
1. verzi Živáka (Nastavení, O aplikaci Živák),
2. zařízení (televize nebo telefon, model, verze Androidu),
3. co jsi dělal a co se stalo,
4. případně **záznam událostí**: Nastavení, Záznam událostí, **Sdílet** nebo **Uložit do Stažených**. Živák z záznamu odstraňuje adresy a přihlašovací údaje, přesto si ho před odesláním prohlédni.

**Nikdy nepiš do veřejného hlášení odkazy na svoje zdroje ani přihlašovací údaje.** Hlášení, která je obsahují, se mažou.

## 14. Soukromí

- Živák nemá žádný vlastní server a neposílá nikam žádné údaje.
- Připojuje se jen k adresám, které zadáš ty, nebo které obsahuje tvůj playlist.
- Zdroje, hesla, oblíbené a program zůstávají v tomto zařízení. **Smazat všechna data** je odstraní.
- Aplikace neobsahuje reklamy ani analytiku.

---

Živák je svobodný software pod licencí GNU GPL v3. Zdrojové kódy a vydání jsou na GitHubu.


## Archiv (zpětné přehrávání)

Archiv je jen tam, kde ho nabízí tvůj zdroj. Živák žádný nemá a nic nepřidává. U Xtream zdroje se použije archiv serveru (timeshift), u playlistu M3U údaje catchup u kanálů.

- **Kde ho najdeš:** v programu kanálu a v mřížce programu je u odvysílaných pořadů, které jsou v archivu, štítek ARCHIV. OK na takovém pořadu ho pustí od začátku.
- **Právě běžící pořad od začátku:** podrž OK při sledování a vyber **Pořad od začátku (archiv)**.
- **Ovládání:** šipky vlevo a vpravo přetáčí o 10 sekund, nahoru a dolů o minutu, OK dělá pauzu, žlutá a modrá otevírá zvuk a titulky. Zpět archiv zavře a vrátí tě na živý kanál.
- **Jak dlouho zpět:** podle serveru (u Xtream údaj archivu serveru, u M3U catchup-days). Když není uvedeno, počítá se 7 dní.
- **Posun času archivu:** když se pořad z archivu pustí o hodinu dřív nebo později, než začíná v programu (každý server čte čas jinak), nastav v Nastavení, Televizní program, **Archiv: posun času** (od −2 do +2 hodin po půlhodinách). Zkus nejdřív +1 h, když se pořad pouští dřív, a −1 h, když se pouští později. Výchozí je bez posunu. Živák při načtení zdroje zjišťuje hodiny serveru a počítá čas archivu podle nich, takže u mnoha serverů posun nastavovat nemusíš. Po aktualizaci nastav posun na 0 a zkus pořad z archivu, ruční posun použij jen když pořad pořád nezačíná na začátku.
- **Program za minulé dny:** u Xtream zdrojů s archivem si Živák po stažení programu v pozadí dotáhne ze serveru i program za minulé dny (obvykle 7), ale jen pro kanály s archivem a nejvýš jednou za 12 hodin. Při prvním stažení to může chvíli trvat. Pak se v mřížce dá jít až týden zpět a pořady pouštět z archivu.
- **Když se pořad nepustí:** server ho možná nemá, i když ho ukazuje v programu. Ukáže se hláška a Zpět tě vrátí na živý kanál.
- **Čas pořadu:** u Xtream se posílá v časovém pásmu serveru. Když pořad hraje o hodinu jinak, napiš mi, u kterého zdroje.
- V Záznamu událostí je řádek ARCHIV (kanál a pořad). Adresa ani heslo v něm nejsou.
