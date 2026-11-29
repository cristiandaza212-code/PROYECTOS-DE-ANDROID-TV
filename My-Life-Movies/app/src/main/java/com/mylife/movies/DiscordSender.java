package com.mylife.movies;

import android.content.Context;
import android.content.SharedPreferences;
import java.net.URL;
import javax.net.ssl.HttpsURLConnection;
import java.nio.charset.StandardCharsets;
import org.json.JSONObject;
import java.util.regex.Pattern;

final class DiscordSender {
    private static final Pattern WEBHOOK = Pattern.compile("https://discord\\.com/api/webhooks/[0-9]{10,25}/[A-Za-z0-9_-]{20,200}");
    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("discord",Context.MODE_PRIVATE); }
    static boolean configured(Context c) { return WEBHOOK.matcher(prefs(c).getString("url","")).matches(); }
    static boolean save(Context c,String url) {
        if (!WEBHOOK.matcher(url).matches()) return false;
        prefs(c).edit().putString("url",url).putString("status","Configurado; sin probar").apply(); return true;
    }
    static void forget(Context c) { prefs(c).edit().clear().apply(); }
    static String status(Context c) { return prefs(c).getString("status","Sin envíos"); }
    static void send(Context c,String message) {
        Context app = c.getApplicationContext();
        String url=prefs(app).getString("url","");
        if (!WEBHOOK.matcher(url).matches()) return;
        prefs(app).edit().putString("status","Enviando...").apply();
        new Thread(()->{
            HttpsURLConnection connection=null;
            String result;
            try {
                JSONObject json=new JSONObject();
                json.put("content",message.length()>1800?message.substring(0,1800):message);
                json.put("allowed_mentions",new JSONObject().put("parse",new org.json.JSONArray()));
                if (!url.equals(prefs(app).getString("url",""))) return;
                connection=(HttpsURLConnection)new URL(url).openConnection();
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(8000);connection.setReadTimeout(8000);
                connection.setRequestMethod("POST");connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type","application/json; charset=utf-8");
                byte[] bytes=json.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (java.io.OutputStream stream=connection.getOutputStream()) { stream.write(bytes); }
                int code=connection.getResponseCode();
                result=code>=200 && code<300?"Envío aceptado por Discord":"Error HTTP "+code;
            } catch (Exception e) { result="No se pudo enviar; comprueba la conexión"; }
            finally { if (connection!=null) connection.disconnect(); }
            if (url.equals(prefs(app).getString("url",""))) prefs(app).edit().putString("status",result).apply();
        },"discord-send").start();
    }
}
