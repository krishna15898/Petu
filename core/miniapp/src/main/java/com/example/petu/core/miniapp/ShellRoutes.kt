package com.example.petu.core.miniapp

import kotlinx.serialization.Serializable

/** Shell destination that mini-apps may link to without depending on :app. */
@Serializable
object ProfileRoute


/** Shell-owned AI model picker that feature error/recovery flows may open. */
@Serializable
object ModelSelectionRoute
