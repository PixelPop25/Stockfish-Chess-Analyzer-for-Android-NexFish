package androidx.documentfile.provider
import android.content.Context
import android.net.Uri
class DocumentFile {
    val name: String? = null; val uri: Uri = Uri(); val isDirectory = false; val isFile = true
    fun length(): Long = 0
    fun listFiles(): Array<DocumentFile> = arrayOf()
    companion object { fun fromTreeUri(c: Context, u: Uri): DocumentFile? = null }
}
