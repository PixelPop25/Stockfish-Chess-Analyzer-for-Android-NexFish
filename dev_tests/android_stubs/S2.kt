package android.content.pm
class ApplicationInfo { val nativeLibraryDir: String = System.getProperty("fakeNative") ?: "/tmp/fakenative" }
