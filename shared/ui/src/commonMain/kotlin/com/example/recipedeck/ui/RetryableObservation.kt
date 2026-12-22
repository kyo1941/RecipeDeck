package com.example.recipedeck.ui

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart

internal class RetryableObservation<T>(observe: () -> Flow<T>) {
    private val retryRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    @OptIn(ExperimentalCoroutinesApi::class)
    val results: Flow<T> = retryRequests
        .onStart { emit(Unit) }
        .flatMapLatest { observe() }

    fun retry() {
        retryRequests.tryEmit(Unit)
    }
}
