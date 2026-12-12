package com.example.productivity.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import com.example.productivity.AppContainer
import com.example.productivity.ProductivityApp

/**
 * Pops [entry] only while it's the screen in front, so a double tap, or a screen leaving
 * itself after a deletion it triggered, can't pop the screen underneath too.
 */
internal fun NavController.backFrom(entry: NavBackStackEntry): () -> Unit = {
    if (entry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) popBackStack()
}

@Composable
internal fun container(): AppContainer =
    (LocalContext.current.applicationContext as ProductivityApp).container
