/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker

import android.app.Application
import android.content.SharedPreferences
import android.content.res.Resources.Theme
import android.os.Build
import android.os.UserManager
import androidx.core.content.edit
import androidx.lifecycle.MutableLiveData
import com.microsoft.appcenter.AppCenter
import com.microsoft.appcenter.analytics.Analytics
import com.microsoft.appcenter.crashes.Crashes
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.sui.Sui
import top.xjunz.tasker.api.UpdateInfo
import top.xjunz.tasker.engine.runtime.AppletFailureMessages
import top.xjunz.tasker.ktx.format
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.premium.PremiumMixin
import java.io.File
import java.lang.ref.WeakReference


/**
 * @author xjunz 2021/6/25
 */
val isAppProcess: Boolean get() = App.instance != null

val isPrivilegedProcess: Boolean get() = !isAppProcess

val app: App get() = requireNotNull(App.instance)

const val upForGrabs = true

class App : Application() {

    var updateInfo = MutableLiveData<UpdateInfo>()

    private lateinit var appThemeRef: WeakReference<Theme>

    val appTheme get() = requireNotNull(appThemeRef.get())

    companion object {

        var instance: App? = null
            private set

        private const val SHARED_FILE_CACHE_SUBDIR_NAME = "share"

        private const val PREF_MIGRATED_TO_DPS = "migrated_to_dps"
    }

    fun setAppTheme(theme: Theme) {
        appThemeRef = WeakReference(theme)
    }

    fun getSharedFileCacheDir(): File {
        return File(cacheDir, SHARED_FILE_CACHE_SUBDIR_NAME)
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        // 1.4.7: localized failure messages for missing references and targets.
        AppletFailureMessages.referenceNotRegistered = { name ->
            R.string.format_failure_reference_not_registered.format(name)
        }
        AppletFailureMessages.nullReference = { name ->
            R.string.format_failure_null_reference.format(name)
        }
        AppletFailureMessages.nullTarget = { R.string.failure_null_target.str }
        Sui.init(BuildConfig.APPLICATION_ID)
        if (!BuildConfig.DEBUG) {
            AppCenter.start(
                this, "5cc80607-5168-4c05-b3d6-acbbfc25f8df",
                Analytics::class.java, Crashes::class.java
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            HiddenApiBypass.addHiddenApiExemptions("")
        }
        // Direct boot (1.4.7 directBootAware): external storage is not mounted before the
        // user unlocks, so getExternalFilesDir() can be null there.
        getExternalFilesDir("")?.let {
            PremiumMixin.premiumContextStoragePath =
                File(it, PremiumMixin.PREMIUM_CONTEXT_FILE_NAME).path
            PremiumMixin.loadPremiumFromFileSafely()
        }
    }

    /**
     * 1.4.7 `GlobalPreferences.init()`: the global preferences live in device-protected storage
     * and are migrated out of the credential-encrypted storage once, so that the boot receiver
     * and the standby service can read them before the user unlocks the device.
     */
    fun sharedPrefsOf(name: String): SharedPreferences {
        val dp = createDeviceProtectedStorageContext()
        var prefs = dp.getSharedPreferences(name, MODE_PRIVATE)
        if (name == "global" && !prefs.getBoolean(PREF_MIGRATED_TO_DPS, false)) {
            val unlocked = getSystemService(UserManager::class.java)?.isUserUnlocked ?: true
            if (unlocked) {
                if (runCatching { dp.moveSharedPreferencesFrom(this, name) }.getOrDefault(false)) {
                    prefs = dp.getSharedPreferences(name, MODE_PRIVATE)
                }
                prefs.edit().putBoolean(PREF_MIGRATED_TO_DPS, true).apply()
            }
        }
        return prefs
    }
}

