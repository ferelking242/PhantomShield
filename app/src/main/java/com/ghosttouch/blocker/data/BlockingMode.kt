package com.ghosttouch.blocker.data

enum class BlockingMode {
    STATIC_GLOBAL,   // Block ALL touches globally (no touch type detection)
    STATIC_ZONES,    // Block ALL touches in defined zones (no touch type detection)
    DYNAMIC_GLOBAL,  // Block only finger touches globally, allow stylus/virtual
    DYNAMIC_ZONES    // Block only finger touches in defined zones, allow stylus/virtual
}

