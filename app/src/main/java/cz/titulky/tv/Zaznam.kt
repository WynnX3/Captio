package cz.titulky.tv

import android.app.Activity
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File

/** Diagnostika – záznam (pád, titulky.log, chiaki.log) přes celou obrazovku – stačí vyfotit a poslat. */
object Zaznam {
    /** Celý text záznamu (pád, stav, titulky.log, xbox.log, chiaki.log). */
    fun obsah(a: Activity): String {
        fun konec(jmeno: String, radku: Int): String = runCatching {
            val f = File(a.filesDir, jmeno)
            if (!f.exists()) "(soubor $jmeno neexistuje)"
            else f.readLines().takeLast(radku).joinToString("\n").ifBlank { "(prázdný)" }
        }.getOrDefault("(nejde přečíst $jmeno)")
        // chiaki.log: opakované "re-sending" řádky jen spočítat, ať je vidět i to ostatní
        fun chiaki(): String = runCatching {
            val f = File(a.filesDir, "chiaki.log")
            if (!f.exists()) return@runCatching "(soubor chiaki.log neexistuje)"
            if (f.length() == 0L) return@runCatching "(0 B; nativní zápis může být bufferovaný nebo přepsaný novou Session. Nula řádků nedokazuje absenci video paketů. Diagnostika dekódovaných snímků je v části PS5 / obraz; nativní logcat má tag Chiaki.)"
            val radky = f.readLines().takeLast(3000)
            val znovu = radky.count { it.contains("re-sending") }
            "(posledních ${radky.size} řádků, z toho opakované odeslání: $znovu×)\n" +
                radky.filter { !it.contains("re-sending") }.takeLast(40).joinToString("\n")
        }.getOrDefault("(nejde přečíst chiaki.log)")
        // připojení a odpojení zvlášť – v titulky.log by je titulky rychle odsunuly z dohledu
        fun spojeni(): String = runCatching {
            val f = File(a.filesDir, "titulky.log")
            if (!f.exists()) return@runCatching "(nic)"
            val klice = listOf("připojuji", "PŘIPOJENO", "UKONČENO", "žádný obraz", "převz", "odpoj", "Hotovo – hrát",
                "Xbox:", "staré spojení", "kodek", "obraz: ", "jiné zařízení", "ukončeno v aplikaci", "[LG příjem]")
            f.readLines().filter { r -> klice.any { it in r } }.takeLast(30).joinToString("\n").ifBlank { "(nic)" }
        }.getOrDefault("(nejde přečíst)")
        fun diagnostikaPs5(): String = runCatching {
            val f = File(a.filesDir, "titulky.log")
            if (!f.exists()) "(nic)" else f.readLines()
                .filter { "[PS5 " in it || "[obraz:" in it || "[TV příjem]" in it }
                .takeLast(100).joinToString("\n").ifBlank { "(nic)" }
        }.getOrDefault("(nejde přečíst)")
        val verze = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).versionName }.getOrNull()
        val jazyk = Nastaveni(a).jazykNeboCs
        val prijem = PrijemService.prehled()
        val stavy = "\nObraz: " + Texty.spojeni(jazyk, RemotePlayService.prehledSpojeni(), podrobne = true) +
            "\nVýstup: " + (if (Propojeni.Vysilac.cilIp == null) "toto zařízení" else
                Propojeni.Vysilac.cilJmeno + " · " + Texty.prenos(jazyk, Propojeni.Vysilac.stavPrenosu, podrobne = true)) +
            (if (PrijemService.bezi || prijem.uroven == UrovenSpojeni.CHYBA) "\nTV příjem: " + Texty.spojeni(jazyk, prijem, podrobne = true) else "") +
            OverlayService.chyba?.let { "\nPřekryv: " + Texty.spojeni(jazyk, it, podrobne = true) }.orEmpty()
        val obsah = "Verze: $verze   Stav: ${RemotePlayService.stav}   Hra: ${AiPrekladac.posledniHra(a).ifBlank { "?" }}" + stavy + "\n\n=== pád ===\n" + konec("pad.txt", 25) +
            "\n\n=== spojení (připojení / odpojení) ===\n" + spojeni() +
            "\n\n=== PS5 / obraz / příjem z telefonu ===\n" + diagnostikaPs5() +
            "\n\n=== titulky.log ===\n" + konec("titulky.log", 120) +
            "\n\n=== xbox.log ===\n" + konec("xbox.log", 15) +
            "\n\n=== chiaki.log ===\n" + chiaki()
        return obsah
    }

    /** Diagnostika přes celou obrazovku: šipky ▲▼ posouvají záznam, ZPĚT zavře. */
    fun ukaz(a: Activity, sVyvojem: Boolean = false) {
        val obsah = obsah(a)
        val jazyk = Nastaveni(a).jazykNeboCs
        fun t(k: String) = Texty.t(jazyk, k)
        val d = a.resources.displayMetrics.density
        fun px(x: Int) = (x * d).toInt()
        // tablet (nejmenší strana ≥ 600 dp) má velké okno i velké písmo jako televize, ne drobné jako telefon
        val tablet = a.resources.configuration.smallestScreenWidthDp >= 600
        val telefon = Rezim.jeTelefon(a) && !tablet
        // úzká obrazovka (telefon nebo tablet na výšku): nápověda nad tlačítky
        val uzke = a.resources.configuration.screenWidthDp < 760
        val nastaveni = a.getSharedPreferences("gamelingo", Context.MODE_PRIVATE)
        var pismo = nastaveni.getFloat("zaznamPismo", if (telefon) 11f else if (tablet) 16f else 13f).coerceIn(9f, 30f)
        val dlg = Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        val zluta = Sklo.pb("#FFC24B")
        val seda = Sklo.pb("#A8A8B3")
        fun kulate(barva: Int, ramecek: Int? = null) = GradientDrawable().apply {
            setColor(barva); cornerRadius = 16f * d
            if (Sklo.zapnuto) Sklo.naSklo(this, barva, d, ramecek)
            else if (ramecek != null) setStroke(px(3), ramecek)
        }
        fun vyber(barva: Int) = StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_focused), kulate(barva, Color.WHITE))
            addState(intArrayOf(), kulate(barva))
        }

        val pocetRadku = obsah.count { it == '\n' } + 1
        val pozice = TextView(a).apply { textSize = 13f; setTextColor(seda) }
        val zaznamText = TextView(a).apply {
            this.text = obsah
            textSize = pismo
            setTextIsSelectable(true)
            typeface = Typeface.MONOSPACE
            setTextColor(Sklo.pb("#D8D8E0"))
            setLineSpacing(0f, 1.2f)
            setPadding(px(16), px(12), px(16), px(12))
        }
        val posuv = ScrollView(a).apply {
            isFocusable = true
            isFocusableInTouchMode = false
            isVerticalScrollBarEnabled = true
            isScrollbarFadingEnabled = false
            background = vyber(Sklo.pb("#111117"))
            addView(zaznamText)
        }
        fun obnovPozici() {
            val vyska = zaznamText.lineHeight.coerceAtLeast(1)
            val prvni = posuv.scrollY / vyska + 1
            val posledni = ((posuv.scrollY + posuv.height) / vyska).coerceAtMost(pocetRadku)
            pozice.text = t("diagRadky").replace("{od}", prvni.toString()).replace("{do}", posledni.toString())
                .replace("{z}", pocetRadku.toString())
        }
        posuv.viewTreeObserver.addOnScrollChangedListener { obnovPozici() }
        fun zmenPismo(rozdil: Float) {
            pismo = (pismo + rozdil).coerceIn(9f, 30f)
            zaznamText.textSize = pismo
            nastaveni.edit().putFloat("zaznamPismo", pismo).apply()
            posuv.post { obnovPozici() }
        }
        posuv.setOnKeyListener { _, kod, ev ->
            if (ev.action != KeyEvent.ACTION_DOWN) return@setOnKeyListener false
            val krok = zaznamText.lineHeight * 3
            when (kod) {
                KeyEvent.KEYCODE_DPAD_DOWN -> {
                    // na konci záznamu → šipka dolů přejde na tlačítka
                    if (!posuv.canScrollVertically(1)) false else { posuv.smoothScrollBy(0, krok); true }
                }
                KeyEvent.KEYCODE_DPAD_UP -> { posuv.smoothScrollBy(0, -krok); true }
                KeyEvent.KEYCODE_PAGE_DOWN, KeyEvent.KEYCODE_CHANNEL_DOWN -> { posuv.smoothScrollBy(0, posuv.height); true }
                KeyEvent.KEYCODE_PAGE_UP, KeyEvent.KEYCODE_CHANNEL_UP -> { posuv.smoothScrollBy(0, -posuv.height); true }
                else -> false
            }
        }

        fun tlacitko(s: String, akce: () -> Unit) = TextView(a).apply {
            this.text = s
            textSize = 15f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            isFocusable = true
            isClickable = true
            background = vyber(Sklo.pb("#2A2B36"))
            setPadding(px(20), px(10), px(20), px(10))
            setOnClickListener { akce() }
        }

        val koren = LinearLayout(a).apply {
            orientation = LinearLayout.VERTICAL
            if (Sklo.zapnuto) background = Sklo.pozadi(this) else setBackgroundColor(Color.BLACK)
            setPadding(px(if (telefon) 16 else 40), px(if (telefon) 24 else 28), px(if (telefon) 16 else 40), px(if (telefon) 16 else 24))
        }
        val hlava = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val nadpisy = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        nadpisy.addView(TextView(a).apply {
            this.text = t("diagNadpis"); textSize = if (telefon) 22f else 26f
            typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.08f; setTextColor(Color.WHITE)
        })
        nadpisy.addView(TextView(a).apply { this.text = t("diagPopis"); textSize = 13f; setTextColor(seda) })
        hlava.addView(nadpisy, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (!telefon) hlava.addView(pozice)
        koren.addView(hlava)
        koren.addView(posuv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = px(14) })

        val napovedaText = TextView(a).apply {
            this.text = if (telefon || tablet) t("diagOvladaniTel") else t("diagOvladani")
            textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(zluta)
        }
        val tlacitka = mutableListOf<View>()
        tlacitka += tlacitko("A−") { zmenPismo(-1f) }
        tlacitka += tlacitko("A+") { zmenPismo(1f) }
        tlacitka += tlacitko(t("diagZacatek")) { posuv.smoothScrollTo(0, 0); posuv.requestFocus() }
        tlacitka += tlacitko(t("diagKonec")) { posuv.post { posuv.fullScroll(View.FOCUS_DOWN) } }
        tlacitka += tlacitko("📋 Kopírovat") {
            runCatching {
                val schranka = a.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                schranka.setPrimaryClip(ClipData.newPlainText("Záznam", obsah))
                android.widget.Toast.makeText(a, "Záznam zkopírován", android.widget.Toast.LENGTH_SHORT).show()
            }
        }
        tlacitka += tlacitko("📷 Uložit snímky čtečky") {
            val zprava = LadeniSnimku.uloz(a)
            android.widget.Toast.makeText(a, zprava, android.widget.Toast.LENGTH_LONG).show()
        }
        if (sVyvojem) tlacitka += tlacitko("Vývoj") { dlg.dismiss(); a.startActivity(Intent(a, VyvojActivity::class.java)) }
        tlacitka += tlacitko(t("diagZavrit")) { dlg.dismiss() }
        val radekTlacitek = LinearLayout(a).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        tlacitka.forEachIndexed { i, b ->
            radekTlacitek.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) leftMargin = px(10)
            })
        }
        // řádek tlačítek jde posouvat do stran, ať se vejde na každou obrazovku
        val posuvTlacitek = HorizontalScrollView(a).apply {
            isHorizontalScrollBarEnabled = false
            addView(radekTlacitek)
        }
        val pata = LinearLayout(a)
        if (uzke) {
            pata.orientation = LinearLayout.VERTICAL
            pata.addView(napovedaText, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(8) })
            pata.addView(posuvTlacitek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        } else {
            pata.orientation = LinearLayout.HORIZONTAL
            pata.gravity = Gravity.CENTER_VERTICAL
            pata.addView(napovedaText, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            pata.addView(posuvTlacitek, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        koren.addView(pata, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(12) })
        koren.addView(TextView(a).apply {
            this.text = Znacka.TEXT; textSize = 11f; setTextColor(seda)
            android.text.util.Linkify.addLinks(this, android.text.util.Linkify.WEB_URLS)
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(10) })

        dlg.setContentView(koren)
        // okno přes celou obrazovku (na tabletu se jinak mohlo zobrazit jen jako malé okno)
        dlg.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        dlg.show()
        posuv.post { posuv.requestFocus(); obnovPozici() }
    }
}
