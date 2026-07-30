package com.rae.viciouszip.shizuku

import android.os.IBinder
import android.os.IInterface
import android.os.Parcel

/**
 * This is a hand-written equivalent of what `aidl` would generate from
 * IPrivilegedService.aidl. It exists because Termux's Bionic environment
 * can't run Google's glibc-linked `aidl` compiler binary from build-tools
 * (same underlying issue as the aapt2 override elsewhere in this project).
 * AIDL is just codegen over Binder/Parcel marshalling, so this is
 * functionally identical to the generated code - not a workaround that
 * changes behavior.
 */
interface IPrivilegedService : IInterface {

    @Throws(android.os.RemoteException::class)
    fun execCommand(command: String): String

    @Throws(android.os.RemoteException::class)
    fun getRunningUid(): Int

    @Throws(android.os.RemoteException::class)
    fun destroy()

    abstract class Stub : android.os.Binder(), IPrivilegedService {

        init {
            attachInterface(this, DESCRIPTOR)
        }

        override fun asBinder(): IBinder = this

        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            when (code) {
                IBinder.INTERFACE_TRANSACTION -> {
                    reply?.writeString(DESCRIPTOR)
                    return true
                }
                TRANSACTION_execCommand -> {
                    data.enforceInterface(DESCRIPTOR)
                    val command = data.readString().orEmpty()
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

        companion object {
            const val DESCRIPTOR = "com.rae.viciouszip.shizuku.IPrivilegedService"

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

    private class Proxy(private val remote: IBinder) : IPrivilegedService {
        override fun asBinder(): IBinder = remote

        override fun execCommand(command: String): String {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(Stub.DESCRIPTOR)
                data.writeString(command)
                remote.transact(IBinder.FIRST_CALL_TRANSACTION, data, reply, 0)
                reply.readException()
                return reply.readString().orEmpty()
            } finally {
                reply.recycle()
                data.recycle()
            }
        }

        override fun getRunningUid(): Int {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeInterfaceToken(Stub.DESCRIPTOR)
                remote.transact(IBinder.FIRST_CALL_TRANSACTION + 1, data, reply, 0)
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
                data.writeInterfaceToken(Stub.DESCRIPTOR)
                remote.transact(IBinder.FIRST_CALL_TRANSACTION + 2, data, reply, 0)
                reply.readException()
            } finally {
                reply.recycle()
                data.recycle()
            }
        }
    }
}
