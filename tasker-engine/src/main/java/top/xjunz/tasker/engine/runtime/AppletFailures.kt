/*
 * Copyright (c) 2024 xjunz. All rights reserved.
 */

package top.xjunz.tasker.engine.runtime

/**
 * 1.4.7 `aa.j`: an exception carrying a user-facing failure message.
 *
 * A [top.xjunz.tasker.engine.applet.base.Flow] converts it into a failed
 * [top.xjunz.tasker.engine.applet.base.AppletResult] whose actual value is [message], instead of
 * an error result that reports an exception.
 */
class AppletFailure(message: String) : IllegalStateException(message)

/**
 * User-facing failure messages produced by the engine. The engine has no resources, so the host
 * app installs resource-backed formatters at startup (1.4.7 `v3.c.n` with
 * `format_failure_reference_not_registered`, `format_failure_null_reference` and
 * `failure_null_target`).
 */
object AppletFailureMessages {

    var referenceNotRegistered: (String) -> String = { name ->
        "【$name】不存在，可能是因为： \n• 提供【$name】的规则未被执行或执行失败 \n• 用户新增了规则，但是却没有引用该规则"
    }

    var nullReference: (String) -> String = { name -> "【$name】的内容为空。" }

    var nullTarget: () -> String = { "该规则无法单独运行，请运行它的父规则。" }
}
