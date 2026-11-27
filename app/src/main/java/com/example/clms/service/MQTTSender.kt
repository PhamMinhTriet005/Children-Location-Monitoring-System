package com.example.clms.service

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.example.clms.R
import org.eclipse.paho.client.mqttv3.MqttClient
import org.eclipse.paho.client.mqttv3.MqttConnectOptions
import org.eclipse.paho.client.mqttv3.MqttMessage
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence
import org.json.JSONObject
import java.security.KeyStore
import java.security.cert.CertificateFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLServerSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

class MQTTSender(
    private val broker: String = "a22aaf91.ala.asia-southeast1.emqxsl.com",
    private val port: Int = 8883,
    private val deviceId: String = Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID),
    private val topic: String = "clms/devices/$deviceId/telemetry",
    private val client: String = "android-$deviceId",
    private val context: Context

) {

    private var mqttClient: MqttClient? = null
    init {
         connectAsync()
    }
    private fun connectAsync() {

        thread {
            try {
                val socketFactory = createTlsSocketFactory(context,R.raw.emqxsl_ca)
                val serverURL = "ssl://$broker:$port"
                mqttClient = MqttClient(serverURL,client, MemoryPersistence())
                val option = MqttConnectOptions().apply {

                    connectionTimeout = 10
                    isCleanSession = true
                    userName = "clms"
                    password = "CLMS2026".toCharArray()
                    this.socketFactory = socketFactory
                    isAutomaticReconnect = true

                }
                Log.d("Connection","Preparing connection...")
                mqttClient?.connect(option)
                Log.d("Connection","Connected to broker: $broker")

            } catch (e: Exception) {
                Log.e("MQTT Error Handler","Detail: ",e)
            }
        }
    }

    fun sendTelemetry(
        time: Long, latitude: Double, longitude: Double,
        altitude: Double, speed: Float, battery: String?
    ) {
        thread {
            try {

                val payload = JSONObject().apply {
                    put("ChildId","001")
                    put("DeviceId",deviceId)
                    put("Time",time)
                    put("Location", JSONObject().apply {
                        put("Latitude",latitude)
                        put("Longitude",longitude)
                        put("Altitude",altitude)
                        put("Speed",speed)
                        put("LocationSource","FUSED")
                    })
                    put("DeviceStatus", JSONObject().apply {
                        put("Battery",battery)
                        put("Network", "Null")
                        put("DeviceActivity","Null")
                    })
                    put("EventType", JSONObject.NULL)
                }
                val message = MqttMessage(payload.toString().toByteArray(Charsets.UTF_8)).apply {
                    qos = 1
                }
                mqttClient?.let {
                    client ->
                        if (client.isConnected) {
                            client.publish(topic,message)
                        } else {
                            throw IllegalStateException("MQTT client not connected")
                        }

                }
                Log.d("Publish","Payload: $payload")





            } catch (e: Exception) {
                Log.e("MQTT Error Handler","Detail: ",e)
            }
        }
    }
    private fun createTlsSocketFactory(context: Context,caResId: Int): SSLSocketFactory {
        // Read CA file
        val cf = CertificateFactory.getInstance("X.509")
        val caCertificate = context.resources.openRawResource(caResId).use {
            inputStream -> cf.generateCertificate(inputStream)
        }
        // Load CA into RAM
        val keystore = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null,null)
            setCertificateEntry("emqxsl_ca",caCertificate)
        }
        // Create TMF base on this keystore
        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(keystore)
        }
        // Create SSLContext
        val sslContext = SSLContext.getInstance("TLSv1.2").apply {
            init(null,tmf.trustManagers,null)
        }
        return sslContext.socketFactory



    }
    fun release() {
        thread {
            try {
                val client = mqttClient
                if (client != null && client.isConnected) {
                    client.disconnect()
                    client.close()
                }
                mqttClient = null
            } catch (e: Exception) {
                Log.e("MQTTSender","Release error: ",e)
            }
        }
    }

}