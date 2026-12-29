package dev.tiaxter.bosepanel

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Azioni che Android riserva alle app di sistema. Le esegue il processo di Impostazioni,
 * dove il modulo ascolta: vedi hook/SystemBridge.
 */
object SystemActions {
    const val ACTION = "dev.tiaxter.bosepanel.SYSTEM_ACTION"
    const val PERMISSION = "dev.tiaxter.bosepanel.permission.SYSTEM_BRIDGE"
    const val EXTRA_ADDRESS = "address"
    const val EXTRA_COMMAND = "command"
    const val EXTRA_PROFILE = "profile"
    const val EXTRA_ENABLED = "enabled"

    const val CONNECT = "connect"
    const val DISCONNECT = "disconnect"
    const val UNPAIR = "unpair"
    const val SET_PROFILE = "set_profile"

    val HOSTS = listOf("com.oplus.wirelesssettings", "com.android.settings")

    suspend fun connect(context: Context, address: String) = run(context, CONNECT, address)

    suspend fun disconnect(context: Context, address: String) = run(context, DISCONNECT, address)

    suspend fun unpair(context: Context, address: String) = run(context, UNPAIR, address)

    suspend fun setProfile(context: Context, address: String, profile: Int, enabled: Boolean) =
        run(context, SET_PROFILE, address) {
            putExtra(EXTRA_PROFILE, profile)
            putExtra(EXTRA_ENABLED, enabled)
        }

    /** True se un processo di Impostazioni ha preso in carico la richiesta. */
    private suspend fun run(
        context: Context,
        command: String,
        address: String,
        extras: Intent.() -> Unit = {},
    ): Boolean {
        for (host in HOSTS) {
            val done = CompletableDeferred<Boolean>()
            val intent = Intent(ACTION)
                .setPackage(host)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                .putExtra(EXTRA_COMMAND, command)
                .putExtra(EXTRA_ADDRESS, address)
                .apply(extras)
            val onResult = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    done.complete(resultCode == Activity.RESULT_OK)
                }
            }
            context.sendOrderedBroadcast(intent, null, onResult, null, Activity.RESULT_CANCELED, null, null)
            if (withTimeoutOrNull(2500) { done.await() } == true) return true
        }
        return false
    }
}
