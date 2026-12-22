/*
 * Copyright (c) 2022 xjunz. All rights reserved.
 */

package top.xjunz.tasker.task.inspector

import android.os.SystemClock
import androidx.lifecycle.MutableLiveData
import androidx.test.uiautomator.PointerGesture
import top.xjunz.tasker.engine.task.XTask
import top.xjunz.tasker.ktx.text
import top.xjunz.tasker.task.applet.flow.ref.ComponentInfoWrapper
import top.xjunz.tasker.task.gesture.SerializableInputEvent

/**
 * @author xjunz 2022/10/13
 */
class InspectorViewModel {

    val toastText = MutableLiveData<CharSequence?>()

    val currentComponent = MutableLiveData<ComponentInfoWrapper>()

    val currentMode = MutableLiveData<InspectorMode>()

    val onKeyUpOrCancelled = MutableLiveData<Int>()

    val onKeyLongPressed = MutableLiveData<Int>()

    val onCoordinateSelected = MutableLiveData<Boolean>()

    val onComponentSelected = MutableLiveData<Boolean>()

    val isCollapsed = MutableLiveData(true)

    val showGamePad = MutableLiveData(false)

    val showNodeInfo = MutableLiveData(false)

    val showGrids = MutableLiveData(true)

    val pinScreenShot = MutableLiveData(true)

    val currentNodeTree = MutableLiveData<StableNodeInfo?>()

    val showNodeTree = MutableLiveData(false)

    val showGestures = MutableLiveData<Boolean>()

    val highlightNode = MutableLiveData<StableNodeInfo>()

    val isConfirmButtonEnabled = MutableLiveData(true)

    private val _recordedEvents = mutableListOf<SerializableInputEvent>()

    val recordedEvents = MutableLiveData(_recordedEvents)

    val isRecordingGesture = MutableLiveData<Boolean>()

    val requestRecordingState = MutableLiveData<Boolean>()

    val requestReplayGestures = MutableLiveData<Collection<SerializableInputEvent>>()

    val onGesturePlaybackStarted = MutableLiveData<PointerGesture>()

    val currentGesturePlaybackDuration = MutableLiveData<Long>()

    val onGesturePlaybackEnded = MutableLiveData<Boolean>()

    val requestLaunchOneshotTask = MutableLiveData<XTask>()

    /**
     * 1.4.7: 测试规则页长按「运行」后交给悬浮助手运行的临时任务。
     */
    val instantRunTask = MutableLiveData<XTask>()

    /**
     * 1.3.0：悬浮助手会话（session）标识 —— 由发起悬浮助手的对话框生成并持有，
     * 会话结束时（该对话框关闭）用它比对是否仍是自己的会话，是则自动关闭悬浮助手。
     */
    var sessionToken: Any? = null

    var windowWidth: Int = -1

    var windowHeight: Int = -1

    var bubbleX: Int = 0

    var bubbleY: Int = 0

    var currentRunningOneshotTask: XTask? = null

    private var previousRecordTimestamp = -1L

    fun makeToast(any: Any?, post: Boolean = false) {
        val text = when (any) {
            is Int -> any.text
            is CharSequence -> any
            else -> any.toString()
        }
        if (post) {
            toastText.postValue(text)
        } else {
            toastText.value = text
        }
    }

    fun onConfigurationChanged() {
        // Collapse the inspector and dismiss node info and node tree overlays
        isCollapsed.value = true
        showNodeInfo.value = false
        showNodeTree.value = false
    }

    fun recordGesture(gesture: PointerGesture) {
        _recordedEvents.add(SerializableInputEvent.wrap(gesture))
        previousRecordTimestamp = SystemClock.uptimeMillis()
    }

    fun recordKeyEvent(keyCode: Int) {
        if (previousRecordTimestamp == -1L) {
            _recordedEvents.add(SerializableInputEvent.wrap(keyCode))
        } else {
            _recordedEvents.add(
                SerializableInputEvent.wrap(
                    keyCode, SystemClock.uptimeMillis() - previousRecordTimestamp
                )
            )
        }
        previousRecordTimestamp = SystemClock.uptimeMillis()
    }

    fun clearAllRecordedEvents() {
        _recordedEvents.clear()
        previousRecordTimestamp = -1
        isConfirmButtonEnabled.value = false
    }
}