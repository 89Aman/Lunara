package com.lunara.tracker

import android.app.Application
import io.sentry.SentryOptions
import io.sentry.android.core.SentryAndroid

class LunaraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val dsn = BuildConfig.SENTRY_DSN.trim()
        if (dsn.isNotEmpty()) {
            runCatching {
                SentryAndroid.init(this) { options ->
                    options.dsn = dsn
                    options.tracesSampleRate = if (BuildConfig.DEBUG) 1.0 else 0.2
                    options.isDebug = BuildConfig.DEBUG
                    options.isSendDefaultPii = false
                    options.isAnrEnabled = true
                    options.isEnableAutoSessionTracking = true
                    options.beforeSend = SentryOptions.BeforeSendCallback { event, _ ->
                        // Strip email/user PII before sending crash telemetry.
                        event.user = event.user?.apply {
                            email = null
                            username = null
                            ipAddress = null
                        }
                        event
                    }
                }
            }
        }
    }
}
