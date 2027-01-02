package com.example

import android.app.Application
import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp

class FriendBookApp : Application() {
    override fun onCreate() {
        super.onCreate()
        isFirebaseReady(this)
    }

    companion object {
        private const val TAG = "FriendBookApp"

        fun isFirebaseReady(context: Context): Boolean {
            return try {
                val appContext = context.applicationContext
                if (FirebaseApp.getApps(appContext).isNotEmpty()) {
                    true
                } else {
                    FirebaseApp.initializeApp(appContext) != null
                }
            } catch (e: Exception) {
                Log.e(TAG, "FirebaseApp init failed", e)
                false
            }
        }
    }
}
