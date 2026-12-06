package com.example.shizuku

import android.os.IBinder

object ShizukuRecorderContract {
    const val DESCRIPTOR = "com.example.shizuku.IShizukuRecorderService"
    const val TRANSACTION_START_CAPTURE = IBinder.FIRST_CALL_TRANSACTION + 0
    const val TRANSACTION_STOP_CAPTURE = IBinder.FIRST_CALL_TRANSACTION + 1
    const val TRANSACTION_DESTROY = 16777114
    const val SHIZUKU_PACKAGE_NAME = "moe.shizuku.privileged.api"
}
