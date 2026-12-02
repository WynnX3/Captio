package cz.titulky.tv

import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.View
import android.view.ViewOutlineProvider

/**
 * Vzhled inspirovaný „Liquid Glass“: tmavě modré pozadí se září a průsvitné skleněné plochy se světlým okrajem.
 * Zapíná se jen ve verzi Captio (BuildConfig.CAPTIO); hlavní aplikace zůstává beze změny.
 */
object Sklo {
    val zapnuto: Boolean get() = BuildConfig.CAPTIO

    /** Jediná zvýrazňovací barva Captio (z ikony): modrá. Zelená a červená zůstávají jen pro stav a Zastavit. */
    val AKCENT: Int = Color.parseColor("#3D8BFF")
    val AKCENT_SVETLA: Int = Color.parseColor("#8CC4FF")

    // původní žluté a zelené zvýraznění → sjednoceno do modré / azurové
    private val MAPA = mapOf(
        "#FFC24B" to "#9AD7FF", "#FFD54A" to "#9AD7FF", "#FFC800" to "#9AD7FF", "#FFD400" to "#7FD3FF",
        "#14A23C" to "#2D7DFF", "#1E1A0C" to "#0C1530", "#5A4F22" to "#2B4A80"
    )

    /** Barva z textu; ve verzi Captio se nahradí paletou Captio. */
    fun pb(hex: String): Int = Color.parseColor(if (zapnuto) (MAPA[hex.uppercase()] ?: hex) else hex)

    /** Pozadí obrazovky: tmavě modrý přechod, vlevo dole fialová záře. */
    fun pozadi(v: View): Drawable {
        val dm = v.resources.displayMetrics
        val zaklad = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF01030D.toInt(), 0xFF040C26.toInt(), 0xFF0A1B52.toInt())
        )
        val zare = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            setGradientCenter(0f, 1f)
            gradientRadius = maxOf(dm.widthPixels, dm.heightPixels) * 0.9f
            colors = intArrayOf(0x334A2FA8, 0x004A2FA8)
        }
        return LayerDrawable(arrayOf<Drawable>(zaklad, zare))
    }

    /**
     * Z plného zaobleného pole udělá skleněnou plochu: tmavé a šedé barvy se stanou bílým sklem,
     * sytější barvy (zelená, červená…) barevným sklem. Bílé plochy (QR kód) a průhledné zůstanou.
     */
    fun naSklo(g: GradientDrawable, barva: Int, hustota: Float, ramecek: Int?) {
        val hsv = FloatArray(3)
        Color.colorToHSV(barva, hsv)
        val skoroBila = hsv[1] < 0.1f && hsv[2] > 0.9f
        if (Color.alpha(barva) < 40 || skoroBila) {
            if (ramecek != null) g.setStroke((3 * hustota).toInt(), ramecek)
            return
        }
        val neutralni = hsv[1] < 0.28f || hsv[2] < 0.4f
        val horni: Int
        val dolni: Int
        if (neutralni) {
            horni = 0x22FFFFFF
            dolni = 0x0AFFFFFF
        } else {
            horni = (barva and 0x00FFFFFF) or (0x8C shl 24)
            dolni = (barva and 0x00FFFFFF) or (0x4D shl 24)
        }
        g.orientation = GradientDrawable.Orientation.TOP_BOTTOM
        g.colors = intArrayOf(horni, dolni)
        if (ramecek != null) g.setStroke((3 * hustota).toInt(), ramecek)
        else g.setStroke(maxOf(1, (1.5f * hustota).toInt()), 0x44FFFFFF)
    }

    /** Oříznout obrázek na zaoblené rohy. */
    fun zaoblit(v: View, polomerPx: Float) {
        v.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, polomerPx)
            }
        }
        v.clipToOutline = true
    }
}

/** Povinné označení neoficiální sestavy (viz ZNACKA.md v původním projektu PlayCaption). */
object Znacka {
    const val TEXT = "Neoficiální sestava – vychází z PlayCaption © 2026 Adam Růžička: github.com/AdamRuzick4/PlayCaption-app. " +
        "Na vývoji PlayCaption se podíleli Rudolf Nohal (LG televize, opravy chyb a vývoj celé aplikace) a Michael Šubák (Samsung televize). " +
        "Soukromý fanouškovský projekt bez podpory autorů, vyvíjený s pomocí AI. " +
        "Spojení s PS5 a přenos obrazu zajišťuje Chiaki / chiaki-ng (AGPLv3), spojení s Xboxem vychází z projektů xbox-xcloud-player (MIT), XStreaming (AGPLv3) a knihovny WebRTC. " +
        "Přidané funkce vycházejí z TitulkyCZ_Fuki (AGPLv3). Licence AGPLv3."
}
