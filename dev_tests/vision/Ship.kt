import com.pixelpop25.n64speedchess.vision.*
import java.io.File
import javax.imageio.ImageIO
fun main() {
    val all = File("/tmp/dl/setpng").listFiles()!!.filter { d -> d.isDirectory && "KQRBNP".all { File(d, "w$it.png").exists() } }.map { it.name }.sorted()
    val list = ArrayList<PieceTemplate>()
    val bgs = listOf(0xF0D9B5, 0x769656, 0xB58863)
    for (s in all) for (bg in bgs) for (scale in listOf(0.92)) {
        val group = ArrayList<PieceTemplate>()
        for (t in "KQRBNP") {
            val im = ImageIO.read(File("/tmp/dl/setpng/$s/w$t.png"))
            BoardImageParser.templateFor(t, composite(im, bg, 96, scale))?.let { group.add(it) }
        }
        val hmax = group.maxOfOrNull { it.f.heightFrac } ?: 1f
        for (t in group) { t.f.relHeight = (t.f.heightFrac / hmax).coerceAtMost(1f); list.add(t) }
    }
    val bytes = TemplateSet(list).toBytes()
    File("/tmp/t2/piece_templates_ship.bin").writeBytes(bytes)
    println("sets=${all.size} templates=${list.size} bytes=${bytes.size}")
    // reload sanity
    val back = TemplateSet.fromBytes(bytes)
    println("reloaded=${back.templates.size}")
}
