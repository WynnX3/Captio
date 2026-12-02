# Captio - fork s funkcemi z TitulkyCZ_Fuki a opraveným přijímačem pro LG webOS 3.x

> **Neoficiální fork, větev `fuki-funkce`.** Základ je [PlayCaption](https://github.com/AdamRuzick4/PlayCaption-app) od Adama Růžičky. Přidané funkce pocházejí z projektu [TitulkyCZ_Fuki](https://github.com/jfnukal/TitulkyCZ_Fuki) (jfnukal / Fuki, AGPLv3). Vyvíjeno s pomocí AI, bez oficiální podpory autorů.
> 

**Jedná se o fanouškovský projekt vyvýjený pomocí Claude AI. Veškeré zásluhy patří autorovi projektu Adamovi Růžičkovi (https://github.com/AdamRuzick4) a jeho kolegům. Aplikace vznikla pro soukromé užití na android tabletu, jelikož autoři spolu bohužel vzájemně nespolupracují**


## Co fork přidává:

- **AI překlad s kontextem hry (Google Gemini):** pozná hru, sestaví profil (postavy, jména, termíny) a překládá s ohledem na předchozí věty. V telefonu Úpravy → 🤖 AI překlad → vlož vlastní klíč z [aistudio.google.com](https://aistudio.google.com). Text titulků se pak posílá Googlu.
- **Tabulky hotových překladů:** Úpravy → 📚 Nahrát tabulku (`.tsv` / `.tsv.gz`, řádek = anglicky TAB česky). Hotový lidský překlad se použije hned a bez internetu.
- **Režim Menu**, posuvník pozadí titulků, paměť překladů na disku, souběžný překlad (funkce z TitulkyCZ_Fuki, viz [ZMENY.md](ZMENY.md)).
- **Přijímač pro LG webOS 3.x** (testováno na LG 55SJ800V, webOS 3.9.3): kompatibilita se starým Node.js a prohlížečem, hláška o překryvu po chvíli zmizí, v menu přijímače jde změnit pozadí titulků.
- **Jiné ID aplikace** - takže jde nainstalovat vedle originálu
- **Rozložení upravené pro zobrazení na tabletu**
- **Jiná barevná paleta, ikona aplikace, banner a skleněný vzhled (Liquid Glass) + tlačítko Záznam za chodu**
- **Upraven čas čtení replik** - rychlé repliky se ztrácely: čas upraven z 3s na 0,4s

- **Denní aktualizace drobných chyb a vylepšení**
  
  


## Licence původního projektu

PlayCaption, Captio a TitulkyCZ_Fuki jsou šířeny pod licencí GNU AGPLv3 (viz soubor LICENSE), stejně jako Chiaki. Kdo kód použije a šíří, musí zveřejnit i svůj zdrojový kód pod stejnou licencí.
PlayCaption, Captio a TitulkyCZ_Fuki jsou neoficiální projekty a nemají nic společného se společností Sony Interactive Entertainment. PlayStation a PS5 jsou ochranné známky jejich vlastníků.
