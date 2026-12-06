package android.os
class Looper { companion object { fun getMainLooper(): Looper = Looper() } }
class Handler(l: Looper) { fun postDelayed(r: Runnable, ms: Long): Boolean = true }
class VibrationEffect { companion object { fun createOneShot(ms: Long, a: Int): VibrationEffect = VibrationEffect() } }
class Vibrator { fun vibrate(e: VibrationEffect) {} }
