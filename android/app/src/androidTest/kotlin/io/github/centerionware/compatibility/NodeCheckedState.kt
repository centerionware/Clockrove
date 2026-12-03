package io.github.centerionware.compatibility

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo

internal val AccessibilityNodeInfo.checkedForTest: Boolean
    @Suppress("DEPRECATION")
    get() = if (Build.VERSION.SDK_INT >= 36) getChecked() == AccessibilityNodeInfo.CHECKED_STATE_TRUE else isChecked
