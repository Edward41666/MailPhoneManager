package com.mailphonemanager.app.core

sealed interface AppEvent {
    data class Message(val text: String) : AppEvent
    data object Close : AppEvent
}
