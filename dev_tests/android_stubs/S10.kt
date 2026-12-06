package android.media
class AudioAttributes { 
    companion object { const val USAGE_GAME = 14; const val CONTENT_TYPE_SONIFICATION = 4 }
    class Builder { fun setUsage(u: Int) = this; fun setContentType(c: Int) = this; fun build() = AudioAttributes() } }
class AudioFormat {
    companion object { const val ENCODING_PCM_16BIT = 2; const val CHANNEL_OUT_MONO = 4 }
    class Builder { fun setEncoding(e: Int) = this; fun setSampleRate(r: Int) = this; fun setChannelMask(m: Int) = this; fun build() = AudioFormat() } }
class AudioTrack {
    companion object { const val MODE_STATIC = 0 }
    class Builder { fun setAudioAttributes(a: AudioAttributes) = this; fun setAudioFormat(a: AudioFormat) = this; fun setBufferSizeInBytes(b: Int) = this; fun setTransferMode(m: Int) = this; fun build() = AudioTrack() }
    fun write(a: ShortArray, o: Int, n: Int): Int = n
    fun play() {}
    fun release() {}
}
