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

    /** Pozadí obrazovky: tmavě modrý přechod, vlevo dole fialová záře. */
    fun pozadi(v: View): Drawable {
        val dm = v.resources.displayMetrics
        val zaklad = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF020A2B.toInt(), 0xFF06226F.toInt(), 0xFF0E46C8.toInt())
        )
        val zare = GradientDrawable().apply {
            gradientType = GradientDrawable.RADIAL_GRADIENT
            setGradientCenter(0f, 1f)
            gradientRadius = maxOf(dm.widthPixels, dm.heightPixels) * 0.9f
            colors = intArrayOf(0x778A5CFF, 0x008A5CFF)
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
            horni = 0x3AFFFFFF
            dolni = 0x14FFFFFF
        } else {
            horni = (barva and 0x00FFFFFF) or (0xB0 shl 24)
            dolni = (barva and 0x00FFFFFF) or (0x66 shl 24)
        }
        g.orientation = GradientDrawable.Orientation.TOP_BOTTOM
        g.colors = intArrayOf(horni, dolni)
        if (ramecek != null) g.setStroke((3 * hustota).toInt(), ramecek)
        else g.setStroke(maxOf(1, (1.5f * hustota).toInt()), 0x66FFFFFF)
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
