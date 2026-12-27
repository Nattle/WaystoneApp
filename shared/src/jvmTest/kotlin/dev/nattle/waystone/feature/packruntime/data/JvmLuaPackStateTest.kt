package dev.nattle.waystone.feature.packruntime.data

class JvmLuaPackStateTest : NativeLuaStateContract() {
    override fun createRuntime() = NativeBridgeLuaPackRuntime()
}
