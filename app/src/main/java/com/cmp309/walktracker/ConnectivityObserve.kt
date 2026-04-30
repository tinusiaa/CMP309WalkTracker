package com.cmp309.walktracker

import kotlinx.coroutines.flow.Flow

//An abstraction layer for monitoring device network connectivity
interface ConnectivityObserver {
    fun observe(): Flow<Status>

    enum class Status {
        Available, Unavailable, Losing, Lost
    }
}