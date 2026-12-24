package app.zivak.tv

import java.text.Normalizer

/** Porovnavani nazvu kanalu bez ohledu na diakritiku, velikost pismen a oznaceni kvality. */
object Names {
    private val MARKS = Regex("\\p{M}+")
    private val NOISE = Regex("\\b(hd|fhd|uhd|4k|8k|sd|hq|hevc|h264|h265|raw|backup|cz|cze|czech|sk|svk|tv|channel|kanal)\\b")
    private val KEEP = Regex("[^\\p{L}\\p{N}+]+")

    private fun fold(s: String) = MARKS.replace(Normalizer.normalize(s, Normalizer.Form.NFKD), "").lowercase()

    fun plain(s: String): String = KEEP.replace(fold(s), "")

    fun norm(s: String): String {
        val f = fold(s)
        val n = KEEP.replace(NOISE.replace(KEEP.replace(f, " "), " "), "")
        return n.ifEmpty { KEEP.replace(f, "") }
    }
}
