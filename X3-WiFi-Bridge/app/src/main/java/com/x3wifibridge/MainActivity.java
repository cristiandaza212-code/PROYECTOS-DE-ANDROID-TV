package com.x3wifibridge;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.InputDevice;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;
import org.json.JSONObject;
import java.net.*;

public class MainActivity extends Activity {
    private EditText ip;
    private TextView status;
    private DatagramSocket socket;
    private InetAddress host;
    private volatile boolean connected = false;
    private static final int PORT = 26760;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER);
        layout.setPadding(40, 30, 40, 30);
        TextView title = new TextView(this);
        title.setText("X3 Wi-Fi Bridge");
        title.setTextSize(28);
        title.setGravity(Gravity.CENTER);
        TextView help = new TextView(this);
        help.setText("1. Empareja el X3 por Bluetooth con Google TV.\n2. Escribe la IP local del PC.\n3. Pulsa Conectar y deja esta app abierta.");
        help.setTextSize(18);
        help.setGravity(Gravity.CENTER);
        ip = new EditText(this);
        ip.setSingleLine(true);
        ip.setText("192.168.1.");
        ip.setHint("IP del PC (ej. 192.168.1.20)");
        Button connect = new Button(this);
        connect.setText("Conectar al PC");
        connect.setOnClickListener(v -> connect());
        Button disconnect = new Button(this);
        disconnect.setText("Desconectar");
        disconnect.setOnClickListener(v -> closeConnection());
        status = new TextView(this);
        status.setText("Estado: desconectado");
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        layout.addView(title); layout.addView(help); layout.addView(ip);
        layout.addView(connect); layout.addView(disconnect); layout.addView(status);
        setContentView(layout);
        layout.setFocusableInTouchMode(true);
        layout.requestFocus();
    }

    private void connect() {
        try {
            host = InetAddress.getByName(ip.getText().toString().trim());
            socket = new DatagramSocket();
            connected = true;
            status.setText("Conectado: " + host.getHostAddress() + ":" + PORT);
            send(new JSONObject().put("type", "hello"));
            getWindow().getDecorView().requestFocus();
        } catch (Exception e) {
            connected = false;
            status.setText("No se pudo conectar. Revisa la IP del PC.");
        }
    }

    private void send(JSONObject obj) {
        if (!connected || socket == null || host == null) return;
        final byte[] data = obj.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
        final DatagramSocket s = socket;
        final InetAddress h = host;
        new Thread(() -> {
            try { s.send(new DatagramPacket(data, data.length, h, PORT)); }
            catch (Exception ignored) {}
        }).start();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (connected && (e.getAction() == KeyEvent.ACTION_DOWN || e.getAction() == KeyEvent.ACTION_UP)) {
            if (e.getRepeatCount() == 0 || e.getAction() == KeyEvent.ACTION_UP) {
                try {
                    send(new JSONObject().put("type", "key").put("code", e.getKeyCode())
                        .put("down", e.getAction() == KeyEvent.ACTION_DOWN));
                } catch (Exception ignored) {}
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        if (connected && (e.getSource() & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
                && e.getAction() == MotionEvent.ACTION_MOVE) {
            try {
                JSONObject axes = new JSONObject()
                    .put("x", e.getAxisValue(MotionEvent.AXIS_X))
                    .put("y", e.getAxisValue(MotionEvent.AXIS_Y))
                    .put("rx", e.getAxisValue(MotionEvent.AXIS_Z))
                    .put("ry", e.getAxisValue(MotionEvent.AXIS_RZ))
                    .put("lt", e.getAxisValue(MotionEvent.AXIS_LTRIGGER))
                    .put("rt", e.getAxisValue(MotionEvent.AXIS_RTRIGGER));
                send(new JSONObject().put("type", "axes").put("axes", axes));
            } catch (Exception ignored) {}
            return true;
        }
        return super.dispatchGenericMotionEvent(e);
    }

    private void closeConnection() {
        connected = false;
        if (socket != null) { socket.close(); socket = null; }
        host = null;
        if (status != null) status.setText("Estado: desconectado");
    }
    @Override protected void onDestroy() { closeConnection(); super.onDestroy(); }
}
