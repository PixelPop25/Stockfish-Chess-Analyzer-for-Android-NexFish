package android.content
import java.io.File
import java.io.InputStream
open class Context {
    companion object { const val MODE_PRIVATE = 0; const val CONNECTIVITY_SERVICE = "connectivity"; const val VIBRATOR_SERVICE = "vibrator"; const val AUDIO_SERVICE = "audio" }
    val filesDir: File = File(System.getProperty("fakeFiles") ?: "/tmp/fakefiles")
    val applicationInfo: android.content.pm.ApplicationInfo = android.content.pm.ApplicationInfo()
    val contentResolver: ContentResolver = ContentResolver()
    val applicationContext: Context get() = this
    fun getSharedPreferences(n: String, m: Int): SharedPreferences = SharedPreferences()
    fun getSystemService(n: String): Any? = null
    fun <T> getSystemService(c: Class<T>): T? = null
}
class SharedPreferences {
    fun getString(k: String, d: String?): String? = d
    fun getBoolean(k: String, d: Boolean): Boolean = d
    fun getInt(k: String, d: Int): Int = d
    fun edit(): Editor = Editor()
    class Editor { fun putString(k: String, v: String?): Editor = this; fun putBoolean(k: String, v: Boolean): Editor = this; fun putInt(k: String, v: Int): Editor = this; fun apply() {} }
}
class Intent { companion object { const val FLAG_GRANT_READ_URI_PERMISSION = 1 } }
class ContentResolver {
    fun takePersistableUriPermission(u: android.net.Uri, f: Int) {}
    fun openInputStream(u: android.net.Uri): InputStream? = null
}
