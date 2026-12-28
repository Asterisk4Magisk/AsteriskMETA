// Copyright 2026, AsteriskMETA contributors
// SPDX-License-Identifier: GPL-3.0

package ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import app.LocalIsWideScreen
import app.R
import ui.layout.LocalDetailPaneActive
import ui.layout.pageHorizontalPadding
import ui.layout.rememberPageGutter
import ui.theme.AsteriskMotion
import ui.icons.AsteriskIcons as Icons

@Composable
internal fun AsteriskSearchTopAppBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    title: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    scrollBehavior: TopAppBarScrollBehavior? = null,
    searchAvailable: Boolean = true,
    searchResetTrigger: Int = 0,
    searchContentMaxWidth: Dp? = null,
    beforeSearch: @Composable RowScope.() -> Unit = {},
    onSearchOpened: () -> Unit = {},
    searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        AsteriskSearchField(
            query = query,
            onQueryChange = onQueryChange,
            placeholder = placeholder,
            clearContentDescription = stringResource(R.string.common_clear),
            modifier = fieldModifier,
            highlightContainerOnFocus = false,
        )
    },
) {
    var searchActive by rememberSaveable { mutableStateOf(false) }
    val paneActive = LocalDetailPaneActive.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val searchFieldWidth = if (searchContentMaxWidth != null && LocalIsWideScreen.current) {
        searchContentMaxWidth - rememberPageGutter() * 2
    } else {
        null
    }
    fun closeSearch() {
        searchActive = false
        onQueryChange("")
        focusManager.clearFocus()
        keyboardController?.hide()
    }

    LaunchedEffect(searchAvailable) {
        if (!searchAvailable && searchActive) closeSearch()
    }

    var handledSearchResetTrigger by remember { mutableIntStateOf(searchResetTrigger) }
    LaunchedEffect(searchResetTrigger) {
        if (handledSearchResetTrigger != searchResetTrigger) {
            handledSearchResetTrigger = searchResetTrigger
            if (searchActive) closeSearch()
        }
    }

    // Outgoing content remains composed during the fade, but must not handle back events.
    if (searchActive && searchAvailable && paneActive) {
        val backState = rememberNavigationEventState(NavigationEventInfo.None)
        NavigationBackHandler(
            state = backState,
            isBackEnabled = true,
            onBackCompleted = { closeSearch() },
        )
    }

    AsteriskSearchTopBarTransition(searchActive = searchActive && searchAvailable) { showSearch, searchSettled ->
        if (showSearch) {
            val focusRequester = remember { FocusRequester() }
            val shouldFocus = searchSettled && searchActive && searchAvailable && paneActive
            LaunchedEffect(shouldFocus) {
                if (shouldFocus) focusRequester.requestFocus()
            }
            AsteriskTopAppBar(
                modifier = modifier,
                centerTitle = searchFieldWidth != null,
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = { closeSearch() }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            stringResource(R.string.common_back),
                        )
                    }
                },
                actions = {
                    // Reserve the same width as the back button when space is limited.
                    if (searchFieldWidth != null) Spacer(Modifier.width(48.dp))
                },
                title = {
                    val fieldModifier = if (searchFieldWidth != null) {
                        Modifier.width(searchFieldWidth)
                    } else {
                        Modifier.fillMaxWidth().padding(end = 8.dp)
                    }
                    searchField(fieldModifier.focusRequester(focusRequester))
                },
            )
        } else {
            AsteriskTopAppBar(
                title = title,
                modifier = modifier,
                navigationIcon = navigationIcon,
                scrollBehavior = scrollBehavior,
                actions = {
                    beforeSearch()
                    if (searchAvailable) {
                        IconButton(
                            onClick = {
                                onSearchOpened()
                                searchActive = true
                            },
                        ) {
                            Icon(Icons.Rounded.Search, stringResource(R.string.common_search))
                        }
                    }
                    actions()
                },
            )
        }
    }
}

@Composable
private fun AsteriskSearchTopBarTransition(
    searchActive: Boolean,
    content: @Composable (Boolean, Boolean) -> Unit,
) {
    val effectsSpec = AsteriskMotion.effects<Float>()
    val fadeTransition = AsteriskMotion.fadeThrough<Boolean>(effectsSpec)
    val transition = updateTransition(targetState = searchActive, label = "search-top-bar")
    val searchSettled = transition.currentState && transition.targetState && !transition.isRunning
    transition.AnimatedContent(
        // Keep the same bottom spacing in the title and search states.
        modifier = Modifier.padding(bottom = TopBarBottomSpacing),
        transitionSpec = { fadeTransition().using(null) },
    ) { showSearch ->
        content(showSearch, searchSettled)
    }
}

@Composable
internal fun AsteriskTopBarControls(
    modifier: Modifier = Modifier,
    alignEndToAppBarActions: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val horizontalPadding = if (alignEndToAppBarActions) {
        Modifier
            .windowInsetsPadding(TopAppBarDefaults.windowInsets.only(WindowInsetsSides.Horizontal))
            // Match the standard app bar's trailing action inset.
            .padding(start = rememberPageGutter(), end = 4.dp)
    } else {
        Modifier.pageHorizontalPadding()
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(horizontalPadding)
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}
