// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package app.navigation

import androidx.navigation3.runtime.NavKey

class Navigator(
    val backStack: MutableList<NavKey>,
) {
    /**
     * Push a key onto the back stack.
     */
    fun push(key: NavKey) {
        backStack.add(key)
    }

    /**
     * Pop the top key if present.
     */
    fun pop() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    fun current() = backStack.lastOrNull()

    fun backStackSize() = backStack.size
}
