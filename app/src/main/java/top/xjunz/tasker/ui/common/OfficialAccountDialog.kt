/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.common

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.xjunz.tasker.R
import top.xjunz.tasker.databinding.DialogOfficialAccountBinding
import top.xjunz.tasker.ktx.makeContentUri
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ktx.toast
import top.xjunz.tasker.ui.base.BaseDialogFragment
import top.xjunz.tasker.util.ClickListenerUtil.setNoDoubleClickListener
import java.io.File
import java.io.FileOutputStream

/**
 * 1.4.7 `rb/i1`：教程【获取更多教程和资源】打开的公众号二维码弹窗。
 *
 * 展示公众号二维码，点【保存到本地】把二维码图片写到 `cache/share/自动任务APP微信公众号.png`，
 * 已安装微信则直接拉起微信，否则用系统分享面板发送该图片。
 */
class OfficialAccountDialog : BaseDialogFragment<DialogOfficialAccountBinding>() {

    override val isFullScreen: Boolean = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnSave.setNoDoubleClickListener { saveQrCode() }
    }

    private fun saveQrCode() {
        lifecycleScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(requireContext().cacheDir, "share").apply { mkdirs() }
                    val file = File(dir, R.string.official_account_image_name.str)
                    val bitmap = (binding.ivQrcode.drawable as BitmapDrawable).bitmap
                    FileOutputStream(file).use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    file
                }
            }.getOrNull()
            if (file == null) {
                toast(R.string.failed)
                return@launch
            }
            toast(R.string.saved_to_storage)
            val weChat = requireContext().packageManager
                .getLaunchIntentForPackage("com.tencent.mm")
            if (weChat != null) {
                // 1.4.7 rb/i1.N0：已安装微信则直接打开
                requireContext().startActivity(weChat)
            } else {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, file.makeContentUri())
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                requireContext().startActivity(
                    Intent.createChooser(intent, R.string.official_account.str)
                )
            }
        }
    }
}
