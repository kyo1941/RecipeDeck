package com.example.recipedeck.app

import androidx.compose.runtime.Composable
import com.example.recipedeck.ui.RecipeDeckApp

@Composable
fun App(appGraph: AppGraph) {
    RecipeDeckApp(viewModels = appGraph, appVersion = appGraph.appVersion)
}
