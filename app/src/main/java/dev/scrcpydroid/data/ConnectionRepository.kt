package dev.scrcpydroid.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.scrcpydroid.data.model.DeviceConnection
import dev.scrcpydroid.data.model.DeviceSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.connectionDataStore: DataStore<Preferences> by preferencesDataStore(name = "scrcpydroid_connections")

@Singleton
class ConnectionRepository @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val recentConnectionsKey = stringPreferencesKey("recent_connections")

    fun getRecentConnections(): Flow<List<DeviceConnection>> = context.connectionDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { preferences ->
            decodeConnections(preferences[recentConnectionsKey])
        }

    suspend fun getConnection(host: String, port: Int, deviceId: String = ""): DeviceConnection? {
        val list = getRecentConnections().first()
        return findSavedConnection(list, host = host, port = port, deviceId = deviceId)
    }

    suspend fun addConnection(connection: DeviceConnection) {
        context.connectionDataStore.edit { preferences ->
            val current = decodeConnections(preferences[recentConnectionsKey])
            val updated = upsertConnection(current, connection)
            preferences[recentConnectionsKey] = json.encodeToString(updated)
        }
    }

    suspend fun saveManualConnection(
        host: String,
        port: Int,
        customName: String = "",
        customSettings: DeviceSettings? = null,
    ) {
        val trimmedHost = host.trim()
        if (trimmedHost.isBlank() || port !in 1..65535) return
        addConnection(
            DeviceConnection(
                host = trimmedHost,
                port = port,
                customName = customName.trim(),
                customSettings = customSettings,
                lastConnected = System.currentTimeMillis(),
            )
        )
    }

    suspend fun updateConnection(
        originalKey: String,
        customName: String,
        host: String,
        port: Int,
        customSettings: DeviceSettings,
    ) {
        context.connectionDataStore.edit { preferences ->
            val current = decodeConnections(preferences[recentConnectionsKey])
            val updated = editSavedConnection(
                current = current,
                originalKey = originalKey,
                customName = customName,
                host = host,
                port = port,
                customSettings = customSettings,
            )
            preferences[recentConnectionsKey] = json.encodeToString(updated)
        }
    }

    suspend fun renameConnection(key: String, newName: String) {
        context.connectionDataStore.edit { preferences ->
            val current = decodeConnections(preferences[recentConnectionsKey])
            val updated = current.map { entry ->
                if (entry.uniqueKey == key) entry.copy(customName = newName.trim()) else entry
            }
            preferences[recentConnectionsKey] = json.encodeToString(updated)
        }
    }

    suspend fun updateDeviceSettings(key: String, settings: DeviceSettings) {
        context.connectionDataStore.edit { preferences ->
            val current = decodeConnections(preferences[recentConnectionsKey])
            val updated = current.map { entry ->
                if (entry.uniqueKey == key) entry.copy(customSettings = settings) else entry
            }
            preferences[recentConnectionsKey] = json.encodeToString(updated)
        }
    }

    suspend fun removeConnection(connection: DeviceConnection) {
        context.connectionDataStore.edit { preferences ->
            val current = decodeConnections(preferences[recentConnectionsKey])
            val updated = removeSavedConnection(current, connection)
            preferences[recentConnectionsKey] = json.encodeToString(updated)
        }
    }

    private fun decodeConnections(raw: String?): List<DeviceConnection> {
        if (raw.isNullOrEmpty()) return emptyList()
        return runCatching { json.decodeFromString<List<DeviceConnection>>(raw) }.getOrDefault(emptyList())
    }
}

private const val MAX_SAVED_CONNECTIONS = 20

internal fun DeviceConnection.hasStrongIdentity(): Boolean =
    id.isNotBlank() || adbSerial.isNotBlank() || discoveryId.isNotBlank()

internal fun connectionsShareIdentity(a: DeviceConnection, b: DeviceConnection): Boolean {
    if (a.id.isNotBlank() && b.id.isNotBlank()) return a.id == b.id
    if (a.adbSerial.isNotBlank() && b.adbSerial.isNotBlank()) return a.adbSerial == b.adbSerial
    if (a.id.isNotBlank() && b.adbSerial.isNotBlank() && a.id == b.adbSerial) return true
    if (a.adbSerial.isNotBlank() && b.id.isNotBlank() && a.adbSerial == b.id) return true
    if (a.discoveryId.isNotBlank() && b.discoveryId.isNotBlank()) {
        return a.discoveryId.equals(b.discoveryId, ignoreCase = true)
    }
    val sameEndpoint = a.hasNetworkEndpoint && b.hasNetworkEndpoint && a.host == b.host && a.port == b.port
    if (!sameEndpoint) return false
    // Do not merge two different verified physical devices that happened to reuse an IP:port.
    return !(a.hasStrongIdentity() && b.hasStrongIdentity())
}

internal fun findSavedConnection(
    saved: List<DeviceConnection>,
    host: String,
    port: Int,
    deviceId: String = "",
    serial: String = "",
): DeviceConnection? {
    if (deviceId.isNotBlank()) {
        saved.firstOrNull { it.id == deviceId || it.adbSerial == deviceId }?.let { return it }
    }
    if (serial.isNotBlank()) {
        saved.firstOrNull { it.adbSerial == serial || it.id == serial }?.let { return it }
    }
    if (host.isNotBlank() && port in 1..65535) {
        return saved.firstOrNull { it.host == host && it.port == port }
    }
    return null
}

internal fun upsertConnection(
    current: List<DeviceConnection>,
    incoming: DeviceConnection,
): List<DeviceConnection> {
    val matches = current.filter { connectionsShareIdentity(it, incoming) }
    val remainder = current.filterNot { connectionsShareIdentity(it, incoming) }

    val merged = matches.fold(incoming) { acc, existing ->
        val incomingHasRealName = acc.deviceName.isNotBlank() &&
            acc.deviceName != "${acc.host}:${acc.port}"
        val resolvedHost = if (acc.hasNetworkEndpoint) acc.host else existing.host
        val resolvedPort = if (acc.hasNetworkEndpoint) acc.port else existing.port
        acc.copy(
            id = acc.id.ifBlank { existing.id },
            host = resolvedHost,
            port = resolvedPort,
            deviceName = if (incomingHasRealName) acc.deviceName else existing.deviceName.ifBlank { acc.deviceName },
            customName = acc.customName.ifBlank { existing.customName },
            customSettings = acc.customSettings ?: existing.customSettings,
            discoveryId = acc.discoveryId.ifBlank { existing.discoveryId },
            adbSerial = acc.adbSerial.ifBlank { existing.adbSerial },
            lastConnected = maxOf(acc.lastConnected, existing.lastConnected),
        )
    }

    return (listOf(merged) + remainder).take(MAX_SAVED_CONNECTIONS)
}

internal fun editSavedConnection(
    current: List<DeviceConnection>,
    originalKey: String,
    customName: String,
    host: String,
    port: Int,
    customSettings: DeviceSettings,
): List<DeviceConnection> {
    val trimmedHost = host.trim()
    val validEndpoint = trimmedHost.isNotBlank() && port in 1..65535
    return current.map { entry ->
        if (entry.uniqueKey == originalKey) {
            entry.copy(
                customName = customName.trim(),
                host = if (validEndpoint) trimmedHost else entry.host,
                port = if (validEndpoint) port else entry.port,
                customSettings = customSettings,
            )
        } else {
            entry
        }
    }
}

internal fun removeSavedConnection(
    current: List<DeviceConnection>,
    target: DeviceConnection,
): List<DeviceConnection> = current.filterNot { entry ->
    entry.uniqueKey == target.uniqueKey || connectionsShareIdentity(entry, target)
}
