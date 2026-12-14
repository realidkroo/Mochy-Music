// listen 2gather's pages: the room you're in, the servers you know and whether they answer, making and joining rooms

package com.mochyy.mochymusic.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mochyy.mochymusic.together.RoomProblem
import com.mochyy.mochymusic.together.RoomUi
import com.mochyy.mochymusic.together.ServerHealth
import com.mochyy.mochymusic.together.Together
import com.mochyy.mochymusic.together.TogetherServers
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TogetherViewModel @Inject constructor(
    private val together: Together,
    private val servers: TogetherServers,
) : ViewModel() {

    val room: StateFlow<RoomUi?> = together.room
    val problems: SharedFlow<RoomProblem> = together.problems
    val serverList: StateFlow<List<String>> = servers.servers
    val selected: StateFlow<String> = servers.selected

    private val _health = MutableStateFlow<Map<String, ServerHealth?>>(emptyMap())
    /** each server's last health check; a missing key means it hasn't answered yet */
    val health: StateFlow<Map<String, ServerHealth?>> = _health.asStateFlow()

    fun checkHealth(url: String) {
        viewModelScope.launch { _health.value = _health.value + (url to servers.health(url)) }
    }

    fun select(url: String) {
        servers.select(url)
        checkHealth(url)
    }

    fun addServer(typed: String): Boolean {
        val url = servers.add(typed) ?: return false
        checkHealth(url)
        return true
    }

    fun removeServer(url: String) = servers.remove(url)

    /** [local] makes the room on this phone for the same wi-fi instead of on the selected server. */
    suspend fun create(size: Int, roomBased: Boolean, password: String?, local: Boolean): RoomProblem? =
        if (local) together.createLocal(size, roomBased) else together.create(selected.value, size, roomBased, password)

    suspend fun join(code: String, password: String?, local: Boolean): RoomProblem? =
        if (local) together.joinLocal(code) else together.join(selected.value, code, password)

    fun leave() = together.leave()

    fun pickSeat(index: Int?) = together.pickSeat(index)

    fun movePosition(x: Float, z: Float, yaw: Float? = null, immediate: Boolean = false) = together.movePosition(x, z, yaw, immediate)

    fun setUse3d(on: Boolean) = together.setUse3d(on)

    fun kick(memberId: String) = together.kick(memberId)
}
