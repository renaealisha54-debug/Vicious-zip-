package com.rae.viciouszip.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.os.IBinder
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.suspendCancellableCoroutine
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume

/**
 * Wraps real Shizuku calls: permission check/request, binding the privileged
 * user service, and running commands through it. No mocked behavior - if
 * Shizuku isn't installed/running, these calls genuinely fail and this
 * class reports that honestly instead of pretending to succeed.
 */
object ShizukuManager {

    private const val REQUEST_CODE = 9001
    private var service: IPrivilegedService? = null

    val isShizukuAvailable: Boolean
        get() = try {
            Shizuku.pingBinder()
        } catch (e: Throwable) {
            false
        }

    val hasPermission: Boolean
        get() = isShizukuAvailable && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED

    fun requestPermission(onResult: (granted: Boolean) -> Unit) {
        if (!isShizukuAvailable) {
            onResult(false)
            return
        }
        if (hasPermission) {
            onResult(true)
            return
        }
        val listener = object : Shizuku.OnRequestPermissionResultListener {
            override fun onRequestPermissionResult(requestCode: Int, grantResult: Int) {
                if (requestCode == REQUEST_CODE) {
                    Shizuku.removeRequestPermissionResultListener(this)
                    onResult(grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED)
                }
            }
        }
        Shizuku.addRequestPermissionResultListener(listener)
        Shizuku.requestPermission(REQUEST_CODE)
    }

    suspend fun bind(context: Context): Boolean = suspendCancellableCoroutine { cont ->
        if (service != null) {
            cont.resume(true)
            return@suspendCancellableCoroutine
        }
        val args = Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PrivilegedUserService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("privileged")
            .debuggable(false)
            .version(1)

        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
                service = if (binder != null && binder.pingBinder()) {
                    IPrivilegedService.Stub.asInterface(binder)
                } else null
                if (cont.isActive) cont.resume(service != null)
            }

            override fun onServiceDisconnected(name: ComponentName?) {
                service = null
            }
        }
        try {
            Shizuku.bindUserService(args, connection)
        } catch (e: Throwable) {
            if (cont.isActive) cont.resume(false)
        }
    }

    /** Actually executes [command] with shell privileges and returns real stdout/stderr + exit code. */
    fun execCommand(command: String): CommandResult {
        val svc = service ?: return CommandResult(-1, "Not bound to Shizuku privileged service yet.")
        val raw = svc.execCommand(command)
        val newlineIndex = raw.indexOf('\n')
        val exit = raw.substring(0, newlineIndex).toIntOrNull() ?: -1
        val output = raw.substring(newlineIndex + 1)
        return CommandResult(exit, output)
    }

    data class CommandResult(val exitCode: Int, val output: String)
}
