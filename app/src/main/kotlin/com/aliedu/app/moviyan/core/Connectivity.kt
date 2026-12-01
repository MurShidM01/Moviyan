package com.aliedu.app.moviyan.core

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Cheap connectivity probe used by the splash before it talks to GitHub. */
object Connectivity {

    fun isOnline(context: Context): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}
