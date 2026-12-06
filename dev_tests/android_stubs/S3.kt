package android.net
class Uri
class Network
class NetworkCapabilities { companion object { const val NET_CAPABILITY_INTERNET = 12 }; fun hasCapability(c: Int): Boolean = true }
class ConnectivityManager { val activeNetwork: Network? = null; fun getNetworkCapabilities(n: Network): NetworkCapabilities? = null }
