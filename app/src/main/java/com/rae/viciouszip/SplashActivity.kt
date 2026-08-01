package com.rae.viciouszip

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity

/**
 * Branded splash screen (Zip Vicious wordmark on black) shown briefly on
 * cold launch, then hands off to MainActivity. This is the app's declared
 * launcher activity; MainActivity itself is no longer launcher-facing.
 */
class SplashActivity : ComponentActivity() {

    private val splashDurationMs = 1100L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_splash)

        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, splashDurationMs)
    }
}
