package com.example.screenautomation

interface ProfileStore {
    fun getSpeed(pkg: String): Float
    fun setSpeed(pkg: String, speed: Float)
}

class AppProfileBridge(
    private val profileStore: ProfileStore,
    private val scrollController: ScrollController,
) {

    fun onForegroundAppChanged(packageName: String) {
        val speed = profileStore.getSpeed(packageName)
        scrollController.setSpeed(speed)
    }

    fun onSpeedChangedByUser(packageName: String, speed: Float) {
        profileStore.setSpeed(packageName, speed)
        scrollController.setSpeed(speed)
    }
}
