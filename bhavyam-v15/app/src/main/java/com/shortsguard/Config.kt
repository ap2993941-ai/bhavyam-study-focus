package com.shortsguard

// Paste from Firebase console. All group members must use the same build.
object Config {
    const val API_KEY = ""   // Project settings > Web API Key
    const val DB_URL = ""    // Realtime Database URL, no slash at the end
    val ready get() = API_KEY.isNotEmpty() && DB_URL.isNotEmpty()
}
