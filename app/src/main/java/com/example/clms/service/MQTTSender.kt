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
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import kotlin.concurrent.thread

class MQTTSender(
    private val broker: String = "a22aaf91.ala.asia-southeast1.emqxsl.com",
    private val port: Int = 8883,
    private val deviceId: String = Settings.Secure.ANDROID_ID,
    private val topic: String = "clms/devices/$deviceId/telemetry",
    private val client: String = "android-$deviceId",
    private val context: Context

) {
    fun sendTelemetry(
        time: Long, latitude: Double, longitude: Double,
        altitude: Double, speed: Float, battery: String?
    ) {
        thread {
            try {
                val serverURL = "ssl://$broker:$port"
                val client = MqttClient(serverURL,client, MemoryPersistence())
                val option = MqttConnectOptions().apply {

                    connectionTimeout = 10
                    isCleanSession = true
                    userName = "clms"
                    password = "CLMS2026".toCharArray()
                    socketFactory = createTlsSocketFactory(context,R.raw.emqxsl_ca)

                }
                Log.d("Connection","Preparing connection...")
                client.connect(option)
                Log.d("Connection","Connected to broker: $broker")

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
                client.publish(topic,message)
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

}