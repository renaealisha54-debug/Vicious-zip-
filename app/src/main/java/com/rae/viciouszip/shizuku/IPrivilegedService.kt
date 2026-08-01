package com.rae.viciouszip.shizuku

import android.os.Binder
import android.os.IBinder
import android.os.IInterface
import android.os.Parcel

/**
 * Hand-written equivalent of what `aidl` would generate from
 * IPrivilegedService.aidl. Written by hand because the SDK's `aidl`
 * compiler binary in build-tools is x86-64 only and cannot run on this
 * ARM64 (aarch64) device under Termux - it is not a Kotlin/Java
 * compatibility issue, purely a missing native tool. The wire protocol
 * below (transaction codes, descriptor, Parcel read/write order) matches
 * exactly what `aidl` would have produced for the interface:
 *
 *   interface IPrivilegedService {
 *       String execCommand(in String command);
 *       int getRunningUid();
 *       void destroy();
 *   }
 *
 * Runs inside a process granted shell UID by Shizuku. Every method here
 * actually executes with shell privileges, not the app's normal sandbox.
 */
interface IPrivilegedService : IInterface {

    @Throws(android.os.RemoteException::class)
    fun execCommand(command: String): String

    @Throws(android.os.RemoteException::class)
    fun getRunningUid(): Int

    @Throws(android.os.RemoteException::class)
    fun destroy()

    abstract class Stub : Binder(), IPrivilegedService {

        init {
            attachInterface(this, DESCRIPTOR)
        }

        override fun asBinder(): IBinder = this

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                INTERFACE_TRANSACTION -> {
                    reply?.writeString(DESCRIPTOR)
                    return true
                }
                TRANSACTION_execCommand -> {
                    data.enforceInterface(DESCRIPTOR)
                    val command = data.readString() ?: ""
                    val result = execCommand(command)
                    reply?.writeNoException()
                    reply?.writeString(result)
                    return true
                }
                TRANSACTION_getRunningUid -> {
                    data.enforceInterface(DESCRIPTOR)
                    val result = getRunningUid()
                    reply?.writeNoException()
                    reply?.writeInt(result)
                    return true
                }
                TRANSACTION_destroy -> {
                    data.enforceInterface(DESCRIPTOR)
                    destroy()
                    reply?.writeNoException()
                    return true
                }
                else -> return super.onTransact(code, data, reply, flags)
            }
        }

        private class Proxy(private val remote: IBinder) : IPrivilegedService {
            override fun asBinder(): IBinder = remote

            override fun execCommand(command: String): String {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    data.writeString(command)
                    remote.transact(TRANSACTION_execCommand, data, reply, 0)
                    reply.readException()
                    return reply.readString() ?: ""
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun getRunningUid(): Int {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    remote.transact(TRANSACTION_getRunningUid, data, reply, 0)
                    reply.readException()
                    return reply.readInt()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }

            override fun destroy() {
                val data = Parcel.obtain()
                val reply = Parcel.obtain()
                try {
                    data.writeInterfaceToken(DESCRIPTOR)
                    remote.transact(TRANSACTION_destroy, data, reply, 0)
                    reply.readException()
                } finally {
                    reply.recycle()
                    data.recycle()
                }
            }
        }

        companion object {
            private const val DESCRIPTOR = "com.rae.viciouszip.shizuku.IPrivilegedService"
            private const val TRANSACTION_execCommand = IBinder.FIRST_CALL_TRANSACTION
            private const val TRANSACTION_getRunningUid = IBinder.FIRST_CALL_TRANSACTION + 1
            private const val TRANSACTION_destroy = IBinder.FIRST_CALL_TRANSACTION + 2

            @JvmStatic
            fun asInterface(binder: IBinder?): IPrivilegedService? {
                if (binder == null) return null
                val local = binder.queryLocalInterface(DESCRIPTOR)
                if (local is IPrivilegedService) return local
                return Proxy(binder)
            }
        }
    }
}
