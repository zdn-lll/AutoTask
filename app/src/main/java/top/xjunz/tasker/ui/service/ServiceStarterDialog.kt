/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.service

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.isVisible
import top.xjunz.tasker.BuildConfig
import top.xjunz.tasker.Preferences
import top.xjunz.tasker.R
import top.xjunz.tasker.app
import top.xjunz.tasker.databinding.DialogServiceStarterBinding
import top.xjunz.tasker.ktx.beginAutoTransition
import top.xjunz.tasker.ktx.observe
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.ktx.toast
import top.xjunz.tasker.service.OperatingMode
import top.xjunz.tasker.service.serviceController
import top.xjunz.tasker.ui.base.BaseBottomSheetDialog
import top.xjunz.tasker.ui.main.MainViewModel.Companion.peekMainViewModel
import top.xjunz.tasker.util.ClickListenerUtil.setNoDoubleClickListener

/**
 * @author xjunz 2022/12/24
 */
class ServiceStarterDialog : BaseBottomSheetDialog<DialogServiceStarterBinding>() {

    private val mvm by lazy {
        peekMainViewModel()
    }

    private lateinit var overlaySettingLauncher: ActivityResultLauncher<Intent>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        overlaySettingLauncher =
            registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
                if (!Settings.canDrawOverlays(app)) {
                    toast(R.string.grant_failed)
                }
            }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnStart.setNoDoubleClickListener {
            serviceController.bindService()
        }
        binding.rgModes.check(
            if (OperatingMode.CURRENT == OperatingMode.Privilege)
                R.id.rb_mode_shizuku else R.id.rb_mode_a11y
        )
        binding.rgModes.setOnCheckedChangeListener { _, checkedId ->
            mvm.setCurrentOperatingMode(
                if (checkedId == R.id.rb_mode_shizuku) OperatingMode.Privilege
                else OperatingMode.Accessibility
            )
        }
        binding.swRemember.isChecked = Preferences.rememberOperatingMode
        binding.swRemember.setOnCheckedChangeListener { _, isChecked ->
            Preferences.rememberOperatingMode = isChecked
        }
        binding.swHide.isChecked = Preferences.hideFromRecents
        binding.swHide.setOnCheckedChangeListener { _, isChecked ->
            Preferences.hideFromRecents = isChecked
            setExcludeFromRecents(isChecked)
        }
        binding.btnGrantOverlay.setNoDoubleClickListener {
            toast(R.string.pls_enable_overlay_manually)
            overlaySettingLauncher.launch(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                    .setData(Uri.parse("package:${BuildConfig.APPLICATION_ID}"))
            )
        }
        binding.btnGrantBatteryOpt.setNoDoubleClickListener {
            // 同 1.4.7 ub/d：打开系统的电池优化设置列表
            runCatching {
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        }
        observe(mvm.operatingMode) {
            binding.root.rootView.beginAutoTransition()
            binding.containerOverlayPermission.isVisible = it == OperatingMode.Accessibility
            // 1.3.1: 辅助功能模式新增【忽略电池优化】提示
            binding.containerBatteryOpt.isVisible = it == OperatingMode.Accessibility
            if (it == OperatingMode.Privilege) {
                binding.tvMode.text = R.string.shizuku.text
                binding.tvModeIntro.text = R.string.desc_shizuku_mode.text
            } else {
                binding.tvMode.text = R.string.a11y_service.text
                binding.tvModeIntro.text = R.string.desc_a11y_mode.text
            }
        }

        observe(mvm.isServiceBinding) {
            binding.btnStart.isEnabled = !it
            if (it) {
                binding.spreadContainer.clearSpreading()
                binding.tvState.text = R.string.launching.text
            } else {
                binding.spreadContainer.startSpreading()
                binding.tvState.text = R.string.service_not_started.text
            }
        }
        observe(mvm.isServiceRunning) {
            if (it) {
                toast(R.string.service_started)
                dismiss()
            }
        }
    }

    private fun updateOverlayButton() {
        binding.btnGrantOverlay.let {
            it.isEnabled = !Settings.canDrawOverlays(app)
            if (it.isEnabled) {
                it.setIconResource(R.drawable.ic_chevron_right_24px)
                it.text = R.string.goto_grant.text
            } else {
                it.setIconResource(R.drawable.ic_done_24px)
                it.text = R.string.granted.text
            }
        }
    }

    private fun setExcludeFromRecents(exclude: Boolean) {
        val appTasks = requireContext().getSystemService(android.app.ActivityManager::class.java)?.appTasks
        if (!appTasks.isNullOrEmpty()) {
            appTasks[0].setExcludeFromRecents(exclude)
        }
    }

    /**
     * 1.4.7 `ub/e.l0`：是否已忽略电池优化，决定按钮可用性与文案。
     */
    private fun updateBatteryOptButton() {
        val pm = app.getSystemService(PowerManager::class.java)
        val ignoring = pm?.isIgnoringBatteryOptimizations(BuildConfig.APPLICATION_ID) == true
        binding.btnGrantBatteryOpt.isEnabled = !ignoring
        if (ignoring) {
            binding.btnGrantBatteryOpt.text = R.string.granted.text
            binding.btnGrantBatteryOpt.setIconResource(R.drawable.ic_baseline_task_alt_24)
        } else {
            binding.btnGrantBatteryOpt.text = R.string.grant.text
            binding.btnGrantBatteryOpt.setIconResource(R.drawable.ic_chevron_right_24px)
        }
    }

    override fun onResume() {
        super.onResume()
        updateOverlayButton()
        updateBatteryOptButton()
    }

}