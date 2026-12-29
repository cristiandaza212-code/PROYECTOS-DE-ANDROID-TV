package com.cristian.x3wifibridge

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Gravity
import android.widget.*
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.Executors
import org.json.JSONObject

class MainActivity : Activity() {
    private val sender = Executors.newSingleThreadExecutor()
    private var host = "192.168.1.100"
    private var port = 26760
    private var active = false
    private var socket: DatagramSocket? = null
    private lateinit var status: TextView
    private lateinit var ip: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 24, 36, 24)
        }
        val title = TextView(this).apply { text = "X3 WiFi Bridge"; textSize = 26f }
        ip = EditText(this).apply {
            hint = "IP de tu PC (ej. 192.168.1.20)"
            setSingleLine(true)
            setText(host)
        }
        val portInput = EditText(this).apply {
            hint = "Puerto UDP"
            setSingleLine(true)
            setText(port.toString())
            inputType = 2
        }
        val connect = Button(this).apply {
            text = "Conectar"
            setOnClickListener {
                host = ip.text.toString().trim()
                port = portInput.text.toString().toIntOrNull() ?: 26760
                active = host.isNotBlank() && port in 1..65535
                status.text = if (active) "Conectado. Mantén esta app abierta y usa tu mando." else "Revisa la IP y el puerto."
                if (active) send(JSONObject().put("type", "hello"))
            }
        }
        status = TextView(this).apply { text = "1. Conecta el mando X3 por Bluetooth al TV.\n2. Escribe la IP local de Windows.\n3. Pulsa Conectar." }
        layout.addView(title)
        layout.addView(ip)
        layout.addView(portInput)
        layout.addView(connect)
        layout.addView(status)
        setContentView(layout)
    }

    private fun send(json: JSONObject) {
        if (!active) return
        sender.execute {
            try {
                val bytes = json.toString().toByteArray(Charsets.UTF_8)
                val address = InetAddress.getByName(host)
                if (socket == null || socket!!.isClosed) socket = DatagramSocket()
                socket!!.send(DatagramPacket(bytes, bytes.size, address, port))
            } catch (_: Exception) {
                runOnUiThread { status.text = "No se pudo enviar. Revisa que PC y TV estén en la misma Wi‑Fi." }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (active && event.action != KeyEvent.ACTION_MULTIPLE) {
            send(JSONObject().put("type", "key").put("code", event.keyCode).put("down", event.action == KeyEvent.ACTION_DOWN))
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (active && event.source and android.view.InputDevice.SOURCE_JOYSTICK == android.view.InputDevice.SOURCE_JOYSTICK &&
            event.action == MotionEvent.ACTION_MOVE) {
            val axes = JSONObject()
                .put("x", event.getAxisValue(MotionEvent.AXIS_X))
                .put("y", event.getAxisValue(MotionEvent.AXIS_Y))
                .put("rx", event.getAxisValue(MotionEvent.AXIS_Z))
                .put("ry", event.getAxisValue(MotionEvent.AXIS_RZ))
                .put("lt", event.getAxisValue(MotionEvent.AXIS_LTRIGGER))
                .put("rt", event.getAxisValue(MotionEvent.AXIS_RTRIGGER))
            send(JSONObject().put("type", "axes").put("axes", axes))
            return true
        }
        return super.dispatchGenericMotionEvent(event)
    }

    override fun onDestroy() {
        active = false
        sender.shutdown()
        socket?.close()
        super.onDestroy()
    }
}
