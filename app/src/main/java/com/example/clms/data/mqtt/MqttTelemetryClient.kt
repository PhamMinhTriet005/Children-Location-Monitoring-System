package com.example.clms.data.mqtt

import android.content.Context
import android.util.Log
import com.example.clms.R
import com.example.clms.domain.model.ConnectionConfig
import com.example.clms.domain.model.MqttConnectionState
import com.example.clms.domain.model.SosPayload
import com.example.clms.domain.model.TelemetryPayload
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.util.concurrent.Executors
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.eclipse.paho.client.mqttv3.IMqttDeliveryToken
import org.eclipse.paho.client.mqttv3.MqttCallbackExtended
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence

/**
 * Serialized, TLS-capable Eclipse Paho MQTT client publishing QoS 1 telemetry and SOS packets.
 */
class MqttTelemetryClient(
    private val context: Context,
    private val payloadBuilder: MqttPayloadBuilder = MqttPayloadBuilder()
) {
    private val appContext = context.applicationContext
    private val mqttExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "clms-mqtt-worker")
    }
    private val mqttDispatcher = mqttExecutor.asCoroutineDispatcher()

    private val _connectionState = MutableStateFlow(MqttConnectionState.DISCONNECTED)
    val connectionState: StateFlow<MqttConnectionState> = _connectionState.asStateFlow()

    private var mqttClient: MqttClient? = null
    private var lastConfigKey: String? = null

    val isConnected: Boolean
        get() = mqttClient?.isConnected == true

    suspend fun connect(config: ConnectionConfig, deviceId: String): Result<Unit> =
        withContext(mqttDispatcher) {
            runCatching {
                val configKey = "${config.mqttHost}:${config.mqttPort}:${config.mqttTls}:" +
                    "${config.mqttUsername}:$deviceId"
                if (mqttClient?.isConnected == true && lastConfigKey == configKey) {
                    _connectionState.value = MqttConnectionState.CONNECTED
                    return@runCatching
                }

                disconnectInternal()
                _connectionState.value = MqttConnectionState.CONNECTING

                val scheme = if (config.mqttTls) "ssl" else "tcp"
                val serverUrl = "$scheme://${config.mqttHost}:${config.mqttPort}"
                val clientId = "clms-android-$deviceId"
                val client = MqttClient(serverUrl, clientId, MemoryPersistence())

                client.setCallback(object : MqttCallbackExtended {
                    override fun connectComplete(reconnect: Boolean, serverURI: String?) {
                        Log.i(TAG, "MQTT connected (reconnect=$reconnect) to $serverURI")
                        _connectionState.value = MqttConnectionState.CONNECTED
                    }

                    override fun connectionLost(cause: Throwable?) {
                        Log.w(TAG, "MQTT connection lost", cause)
                        _connectionState.value = MqttConnectionState.ERROR
                    }

                    override fun messageArrived(topic: String?, message: MqttMessage?) = Unit

                    override fun deliveryComplete(token: IMqttDeliveryToken?) = Unit
                })

                val options = MqttConnectOptions().apply {
                    connectionTimeout = CONNECT_TIMEOUT_SECONDS
                    keepAliveInterval = KEEP_ALIVE_SECONDS
                    isCleanSession = true
                    isAutomaticReconnect = true
                    if (config.mqttUsername.isNotBlank()) {
                        userName = config.mqttUsername
                    }
                    if (config.mqttPassword.isNotBlank()) {
                        password = config.mqttPassword.toCharArray()
                    }
                    if (config.mqttTls) {
                        socketFactory = createTlsSocketFactory(appContext, R.raw.emqxsl_ca)
                    }
                }

                client.connect(options)
                mqttClient = client
                lastConfigKey = configKey
                _connectionState.value = MqttConnectionState.CONNECTED
            }.onFailure { error ->
                Log.e(TAG, "MQTT connection failed", error)
                _connectionState.value = MqttConnectionState.ERROR
            }
        }

    suspend fun publishTelemetry(payload: TelemetryPayload): Result<Unit> {
        val topic = payloadBuilder.telemetryTopic(payload.deviceId)
        val json = payloadBuilder.toJson(payload)
        return publishJson(topic, json)
    }

    suspend fun publishSos(payload: SosPayload): Result<Unit> {
        val topic = payloadBuilder.sosTopic(payload.deviceId)
        val json = payloadBuilder.toJson(payload)
        return publishJson(topic, json)
    }

    suspend fun disconnect() = withContext(mqttDispatcher) {
        disconnectInternal()
    }

    fun release() {
        mqttExecutor.execute {
            disconnectInternal()
        }
        mqttExecutor.shutdown()
    }

    private suspend fun publishJson(topic: String, json: String): Result<Unit> =
        withContext(mqttDispatcher) {
            runCatching {
                val client = mqttClient
                if (client == null || !client.isConnected) {
                    throw IllegalStateException("MQTT client is not connected")
                }
                val message = MqttMessage(json.toByteArray(Charsets.UTF_8)).apply {
                    qos = QOS_AT_LEAST_ONCE
                }
                client.publish(topic, message)
                Unit
            }.onFailure { error ->
                Log.w(TAG, "MQTT publish failed on $topic: ${error.message}")
            }
        }

    private fun disconnectInternal() {
        val client = mqttClient ?: run {
            _connectionState.value = MqttConnectionState.DISCONNECTED
            return
        }
        runCatching {
            if (client.isConnected) {
                client.disconnect()
            }
            client.close()
        }.onFailure { error ->
            Log.w(TAG, "MQTT disconnect cleanup warning: ${error.message}")
        }
        mqttClient = null
        lastConfigKey = null
        _connectionState.value = MqttConnectionState.DISCONNECTED
    }

    private fun createTlsSocketFactory(context: Context, caResId: Int): SSLSocketFactory {
        val certFactory = CertificateFactory.getInstance("X.509")
        val caCertificate = context.resources.openRawResource(caResId).use { inputStream ->
            certFactory.generateCertificate(inputStream)
        }
        val keyStore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("emqxsl_ca", caCertificate)
        }
        val trustManagerFactory =
            TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
                init(keyStore)
            }
        val sslContext = SSLContext.getInstance("TLSv1.2").apply {
            init(null, trustManagerFactory.trustManagers, null)
        }
        return sslContext.socketFactory
    }

    companion object {
        private const val TAG = "MqttTelemetryClient"
        private const val QOS_AT_LEAST_ONCE = 1
        private const val CONNECT_TIMEOUT_SECONDS = 10
        private const val KEEP_ALIVE_SECONDS = 20
    }
}
