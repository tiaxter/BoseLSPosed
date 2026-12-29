package dev.tiaxter.bosepanel.hook

import android.annotation.SuppressLint
import android.app.Activity
import android.app.Application
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import dev.tiaxter.bosepanel.SystemActions

/**
 * Esegue per conto dell'app le azioni Bluetooth riservate al sistema.
 * Solo chi possiede il permesso "signature" dell'app può inviare richieste.
 */
@SuppressLint("MissingPermission")
internal object SystemBridge {

    private const val POLICY_FORBIDDEN = 0
    private const val POLICY_ALLOWED = 100
    private var registered = false

    fun install() {
        XposedHelpers.findAndHookMethod(
            Application::class.java,
            "onCreate",
            object : XC_MethodHook() {
                override fun afterHookedMethod(param: MethodHookParam) {
                    guarded("ricevitore") { register(param.thisObject as Application) }
                }
            },
        )
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private fun register(app: Application) {
        if (registered) return
        registered = true
        val filter = IntentFilter(SystemActions.ACTION)
        if (Build.VERSION.SDK_INT >= 33) {
            app.registerReceiver(receiver, filter, SystemActions.PERMISSION, null, Context.RECEIVER_EXPORTED)
        } else {
            app.registerReceiver(receiver, filter, SystemActions.PERMISSION, null)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            guarded("azione") {
                val done = perform(context, intent)
                if (isOrderedBroadcast) resultCode = if (done) Activity.RESULT_OK else Activity.RESULT_CANCELED
            }
        }
    }

    private fun perform(context: Context, intent: Intent): Boolean {
        val address = intent.getStringExtra(SystemActions.EXTRA_ADDRESS) ?: return false
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        val device = adapter.bondedDevices.firstOrNull { it.address == address } ?: return false
        return when (intent.getStringExtra(SystemActions.EXTRA_COMMAND)) {
            SystemActions.CONNECT -> XposedHelpers.callMethod(device, "connect") == 0
            SystemActions.DISCONNECT -> XposedHelpers.callMethod(device, "disconnect") == 0
            SystemActions.UNPAIR -> XposedHelpers.callMethod(device, "removeBond") == true
            SystemActions.SET_PROFILE -> {
                val profile = intent.getIntExtra(SystemActions.EXTRA_PROFILE, -1)
                if (profile != BluetoothProfile.A2DP && profile != BluetoothProfile.HEADSET) return false
                val policy =
                    if (intent.getBooleanExtra(SystemActions.EXTRA_ENABLED, true)) POLICY_ALLOWED else POLICY_FORBIDDEN
                adapter.getProfileProxy(context.applicationContext, PolicySetter(device, policy) { id, proxy ->
                    adapter.closeProfileProxy(id, proxy)
                }, profile)
            }
            else -> false
        }
    }

    private class PolicySetter(
        private val device: BluetoothDevice,
        private val policy: Int,
        private val release: (Int, BluetoothProfile) -> Unit,
    ) : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            guarded("profilo") { XposedHelpers.callMethod(proxy, "setConnectionPolicy", device, policy) }
            release(profile, proxy)
        }

        override fun onServiceDisconnected(profile: Int) = Unit
    }
}
