/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.ui.task.editor

import android.content.Context
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.FragmentManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import top.xjunz.tasker.R
import top.xjunz.tasker.ktx.show
import top.xjunz.tasker.ktx.str
import top.xjunz.tasker.ui.common.OfficialAccountDialog
import top.xjunz.tasker.ui.common.PreferenceHelpDialog
import top.xjunz.tasker.ui.demo.DragToMoveDemo
import top.xjunz.tasker.ui.demo.LongClickToSelectDemo
import top.xjunz.tasker.ui.demo.SwipeToRemoveDemo

/**
 * 任务编辑页【教程】弹窗（AutoTask 1.3.0 / 1.4.7 `vb/u1` + `vb/k1..q1`）。
 *
 * 列表里是「什么是规则 / 什么是条件 / 规则如何被执行」三段图文说明，以及移除、移动、多选三条
 * 动画演示（与 1.4.7 教程弹窗相同的 demo 绑定：demo-swipe-to-remove / demo-drag-to-move /
 * demo-long-click-to-select）。
 */
object RuleTutorialDialog {

    fun show(context: Context, fm: FragmentManager) {
        // 1.4.7 vb/r1.d：Rule, Execution, Condition, Select, Remove, Move, More
        val titles = arrayOf(
            R.string.tutorial_title_rule,
            R.string.tutorial_title_execution,
            R.string.tutorial_title_condition,
            R.string.tutorial_title_select,
            R.string.tutorial_title_remove,
            R.string.tutorial_title_move,
            R.string.tutorial_title_more,
        )
        MaterialAlertDialogBuilder(context)
            .setTitle(R.string.tutorial)
            .setItems(titles.map { it.str }.toTypedArray()) { _, which ->
                when (which) {
                    0 -> showText(context, R.string.tutorial_title_rule, R.string.rationale_rule)
                    1 -> showText(
                        context, R.string.tutorial_title_execution, R.string.rationale_execution
                    )

                    2 -> showText(
                        context, R.string.tutorial_title_condition, R.string.rationale_condition
                    )

                    3 -> PreferenceHelpDialog()
                        .init(R.string.tutorial_title_select, R.string.tip_long_click_to_select) {}
                        .setDemonstration { LongClickToSelectDemo(it) }
                        .show(fm)

                    4 -> PreferenceHelpDialog()
                        .init(R.string.tutorial_title_remove, R.string.tip_swipe_to_remove) {}
                        .setDemonstration { SwipeToRemoveDemo(it) }
                        .show(fm)

                    5 -> PreferenceHelpDialog()
                        .init(R.string.tutorial_title_move, R.string.tip_drag_to_move) {}
                        .setDemonstration { DragToMoveDemo(it) }
                        .show(fm)

                    // 1.4.7 vb/m1：获取更多教程和资源 → 公众号二维码弹窗 rb/i1
                    else -> OfficialAccountDialog().show(fm)
                }
            }
            .show()
    }

    private fun showText(context: Context, titleRes: Int, contentRes: Int): AlertDialog {
        return MaterialAlertDialogBuilder(context)
            .setTitle(titleRes)
            .setMessage(contentRes.str)
            .setPositiveButton(android.R.string.ok, null)
            .show()
    }
}
