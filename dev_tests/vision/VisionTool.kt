import com.pixelpop25.n64speedchess.vision.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

fun load(f: File): Raster {
    val im = ImageIO.read(f)
    val w = im.width; val h = im.height
    val px = IntArray(w * h)
    im.getRGB(0, 0, w, h, px, 0, w)
    return Raster(w, h, px)
}

fun composite(piece: BufferedImage, bg: Int, size: Int, scale: Double): Raster {
    val out = IntArray(size * size) { bg or (0xFF shl 24) }
    val ps = (size * scale).toInt()
    val off = (size - ps) / 2
    for (y in 0 until ps) for (x in 0 until ps) {
        val sx = x * piece.width / ps; val sy = y * piece.height / ps
        val p = piece.getRGB(sx, sy)
        val a = (p ushr 24) / 255.0
        val i = (y + off) * size + (x + off)
        val br = (out[i] shr 16) and 0xFF; val bgc = (out[i] shr 8) and 0xFF; val bb = out[i] and 0xFF
        val r = (((p shr 16) and 0xFF) * a + br * (1 - a)).toInt()
        val g = (((p shr 8) and 0xFF) * a + bgc * (1 - a)).toInt()
        val b = ((p and 0xFF) * a + bb * (1 - a)).toInt()
        out[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }
    return Raster(size, size, out)
}

val TRAIN = listOf("cburnett","merida","alpha","california","chess7","maestro","companion","leipzig","kosal","tatiana")

fun buildTemplates(sets: List<String> = TRAIN): TemplateSet {
    val list = ArrayList<PieceTemplate>()
    val bgs = listOf(0xF0D9B5, 0xB58863, 0xEEEED2, 0x769656)
    for (s in sets) for (bg in bgs) for (scale in listOf(0.9, 1.0)) {
        val group = ArrayList<PieceTemplate>()
        for (t in "KQRBNP") {
            val im = ImageIO.read(File("/tmp/dl/setpng/$s/w$t.png"))
            val r = composite(im, bg, 96, scale)
            BoardImageParser.templateFor(t, r)?.let { group.add(it) }
        }
        val hmax = group.maxOfOrNull { it.f.heightFrac } ?: 1f
        for (t in group) { t.f.relHeight = (t.f.heightFrac / hmax).coerceAtMost(1f); list.add(t) }
    }
    return TemplateSet(list)
}

fun main(args: Array<String>) {
    val ts = buildTemplates()
    println("templates: ${ts.templates.size}")
    File("/tmp/t2/piece_templates.bin").writeBytes(ts.toBytes())
    val lines = File("/tmp/dl/testboards/manifest.txt").readLines()
    var embSq = 0; var embOk = 0; var plainSq = 0; var plainOk = 0
    var boards = 0; var exact = 0; var sq = 0; var sqOk = 0; var found = 0
    val perSetOk = HashMap<String, IntArray>()
    val confusion = HashMap<String, Int>()
    for (ln in lines) {
        val (name, set, fen, split) = ln.split("\t")
        if (split != "test") continue
        val img = load(File("/tmp/dl/$name"))
        val res = BoardImageParser.parse(img, ts)
        boards++
        if (res.boardFound) found++
        val got = res.boardFen(false)
        if (got == fen) exact++
        // per-square
        val truth = expand(fen)
        val emb = Regex("_(0|2|4)\\.png").containsMatchIn(name)
        for (q in 0..63) { val ok = res.cells[q/8][q%8] == truth[q/8][q%8]; if (emb) { embSq++; if (ok) embOk++ } else { plainSq++; if (ok) plainOk++ } }
        for (r in 0..7) for (c in 0..7) {
            sq++
            if (res.cells[r][c] == truth[r][c]) sqOk++
            else { val k = "${truth[r][c]}->${res.cells[r][c]}"; confusion[k] = (confusion[k] ?: 0) + 1 }
        }
        val a = perSetOk.getOrPut(set) { IntArray(2) }
        a[0] += (0..63).count { res.cells[it / 8][it % 8] == truth[it / 8][it % 8] }; a[1] += 64
    }
    println("test boards=$boards found=$found exactFEN=$exact squareAcc=${"%.4f".format(sqOk.toDouble() / sq)}")
    for ((s, a) in perSetOk.toSortedMap()) println("   $s: ${"%.3f".format(a[0].toDouble() / a[1])}")
    println("embedded-screenshot acc=${"%.4f".format(embOk.toDouble()/embSq)} plain-board acc=${"%.4f".format(plainOk.toDouble()/plainSq)}")
    println("top confusions: " + confusion.entries.sortedByDescending { it.value }.take(14).joinToString { "${it.key}:${it.value}" })
}
fun expand(fen: String): Array<CharArray> {
    val rows = fen.split("/")
    return Array(8) { r -> val out = CharArray(8) { ' ' }; var c = 0
        for (ch in rows[r]) { if (ch.isDigit()) c += ch.digitToInt() else out[c++] = ch }; out }
}
operator fun <T> List<T>.component4() = this[3]
