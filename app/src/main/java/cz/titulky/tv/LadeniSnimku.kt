package cz.titulky.tv

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale

/**
 * Ladění čtení titulků: pamatuje si posledních pár výřezů, které dostala čtečka textu
 * (i s tím, kolik řádků z nich přečetla), a na požádání je uloží jako jeden obrázek do Galerie.
 * Když se nějaká věta nepřečte, je na obrázku vidět, co čtečka vlastně dostala.
 */
object LadeniSnimku {
    private class Zaznam(val cas: Long, val radku: Int, val druh: String, val bmp: Bitmap)

    private const val MAX = 24
    private const val MAX_SIRKA = 800
    private val fronta = ArrayDeque<Zaznam>()

    @Synchronized
    fun pridej(radku: Int, druh: String, zdroj: Bitmap) {
        runCatching {
            if (zdroj.isRecycled || zdroj.width < 4 || zdroj.height < 4) return
            val meritko = if (zdroj.width > MAX_SIRKA) MAX_SIRKA.toFloat() / zdroj.width else 1f
            val kopie = Bitmap.createScaledBitmap(
                zdroj, (zdroj.width * meritko).toInt().coerceAtLeast(4), (zdroj.height * meritko).toInt().coerceAtLeast(4), true
            )
            fronta.addLast(Zaznam(System.currentTimeMillis(), radku, druh, kopie))
            while (fronta.size > MAX) fronta.removeFirst().bmp.recycle()
        }
    }

    /** Složí uložené výřezy pod sebe (nejnovější dole) a uloží do Galerie. Vrátí text pro hlášku. */
    @Synchronized
    fun uloz(ctx: Context): String {
        if (fronta.isEmpty()) return "Zatím nic k uložení – nejdřív ať aplikace něco přečte."
        return runCatching {
            val vse = fronta.toList()
            val popis = 30
            val sirka = vse.maxOf { it.bmp.width }.coerceAtLeast(400)
            val vyska = vse.sumOf { it.bmp.height + popis }
            val obraz = Bitmap.createBitmap(sirka, vyska, Bitmap.Config.ARGB_8888)
            val c = Canvas(obraz)
            c.drawColor(Color.rgb(40, 40, 40))
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.YELLOW; textSize = 22f }
            val hodiny = SimpleDateFormat("HH:mm:ss", Locale.US)
            var y = 0
            for (z in vse) {
                c.drawText("${hodiny.format(Date(z.cas))}  řádků ${z.radku}  ${z.druh}  ${z.bmp.width}×${z.bmp.height}", 6f, y + 22f, p)
                c.drawBitmap(z.bmp, 0f, (y + popis).toFloat(), null)
                y += z.bmp.height + popis
            }
            val jmeno = "playcaptionai_ctecka_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".png"
            val kam: String
            if (Build.VERSION.SDK_INT >= 29) {
                val hodnoty = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, jmeno)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/PlayCaptionAI")
                }
                val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, hodnoty)!!
                ctx.contentResolver.openOutputStream(uri)!!.use { obraz.compress(Bitmap.CompressFormat.PNG, 100, it) }
                kam = "Galerie → PlayCaptionAI"
            } else {
                val slozka = ctx.getExternalFilesDir("ladeni") ?: File(ctx.filesDir, "ladeni")
                slozka.mkdirs()
                File(slozka, jmeno).outputStream().use { obraz.compress(Bitmap.CompressFormat.PNG, 100, it) }
                kam = slozka.absolutePath
            }
            obraz.recycle()
            "Uloženo ${vse.size} výřezů: $kam ($jmeno)"
        }.getOrElse { "Uložení se nepovedlo: ${it.message}" }
    }
}
