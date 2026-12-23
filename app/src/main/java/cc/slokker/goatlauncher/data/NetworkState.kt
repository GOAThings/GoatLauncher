package cc.slokker.goatlauncher.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Como a box está ligada à rede, para o ícone no canto do ecrã inicial. */
enum class NetworkKind { WIFI, ETHERNET, NONE }

fun networkKind(context: Context): Flow<NetworkKind> = callbackFlow {
    val cm = context.getSystemService(ConnectivityManager::class.java)
    // Vale o que cada aviso traz, e não a rede "ativa" desse momento: com a TV a dormir o Android tapa a rede às apps e
    // a ativa vem vazia. Um launcher que arrancasse nessa altura (acabado de atualizar) ficava com o ícone de "sem
    // rede" depois de a TV acordar, porque aí já nada mudava na rede.
    val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) { trySend(kind(caps)) }
        override fun onLost(network: Network) { trySend(NetworkKind.NONE) }
    }
    trySend(runCatching { kind(cm.getNetworkCapabilities(cm.activeNetwork)) }.getOrDefault(NetworkKind.NONE))
    runCatching { cm.registerDefaultNetworkCallback(callback) }
    awaitClose { runCatching { cm.unregisterNetworkCallback(callback) } }
}.distinctUntilChanged()

private fun kind(caps: NetworkCapabilities?): NetworkKind = when {
    caps == null -> NetworkKind.NONE
    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkKind.ETHERNET
    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkKind.WIFI
    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> NetworkKind.WIFI
    else -> NetworkKind.NONE
}
