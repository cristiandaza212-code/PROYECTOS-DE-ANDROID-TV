package com.mylife.movies;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.text.InputType;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private TextView result;
    private final Runnable update = new Runnable() {
        public void run() { render(); handler.postDelayed(this,1000); }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("probe", MODE_PRIVATE);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true); scroll.setBackgroundColor(Color.rgb(16,16,22));
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL); layout.setPadding(dp(40),dp(24),dp(40),dp(24));
        scroll.addView(layout); setContentView(scroll);
        TextView heading = text("My Life Movies",32,0xffc4b5fd); heading.setTypeface(null,Typeface.BOLD); layout.addView(heading);
        layout.addView(text("NETFLIX + DISCORD  /  V0.2.0",14,0xffaaaab9));
        TextView intro = text("Autoriza el acceso multimedia, inicia la prueba y abre Netflix. Reproduce un título durante unos 30 segundos y vuelve aquí. La prueba normal dura 10 minutos y no envía datos. Discord es opcional; autoriza solo tu propia película y un canal privado.",17,0xffe8e8ef); intro.setPadding(0,dp(10),0,dp(12)); layout.addView(intro);
        button(layout,"1. Abrir ajustes de acceso a notificaciones",v -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
            catch (RuntimeException ex) { Toast.makeText(this,"Tu TV no ofrece este ajuste. No se puede autorizar la prueba desde aquí.",Toast.LENGTH_LONG).show(); }
        });
        button(layout,"2. Iniciar prueba (10 min)",v -> {
            if (!MediaProbe.connected) { Toast.makeText(this,"Primero concede acceso y regresa a la app.",Toast.LENGTH_LONG).show(); return; }
            prefs.edit().clear().putBoolean("running",true).putLong("deadline",SystemClock.elapsedRealtime()+600000L).putString("status","Esperando Netflix...").apply(); render();
        });
        button(layout,"3. Abrir Netflix",v -> {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage("com.netflix.ninja");
            if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.netflix.ninja");
            if (i != null) startActivity(i); else Toast.makeText(this,"Abre Netflix desde el inicio del TV.",Toast.LENGTH_LONG).show();
        });
        button(layout,"4. Detener prueba",v -> { prefs.edit().putBoolean("running",false).remove("autoTitle").remove("autoDuration").putString("status","Prueba detenida por el usuario").apply(); render(); });
        button(layout,"Borrar resultados",v -> { prefs.edit().clear().apply(); render(); });
        button(layout,"Discord: configurar webhook",v -> configureDiscord());
        button(layout,"Discord: enviar mensaje de prueba",v -> {
            new AlertDialog.Builder(this).setTitle("Enviar prueba a Discord").setMessage("Se enviará un mensaje de prueba sin información de películas al canal configurado.").setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,w)->DiscordSender.send(this,"My Life Movies: conexión de prueba.")).show();
        });
        button(layout,"Discord: autorizar envío automático del título detectado",v -> authorizeMovie());
        button(layout,"Discord: confirmar y registrar título manualmente",v -> manualMovie());
        button(layout,"Discord: desactivar y olvidar webhook",v -> {
            prefs.edit().remove("autoTitle").remove("autoDuration").putBoolean("running",false).apply();
            DiscordSender.forget(this); render();
        });
        result = text("",18,0xffeeeeff); result.setPadding(dp(18),dp(16),dp(18),dp(16)); result.setBackground(shape(0xff23232e)); layout.addView(result); render();
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(update); handler.post(update); }
    @Override protected void onPause() { handler.removeCallbacks(update); super.onPause(); }
    private void configureDiscord() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint("URL HTTPS del webhook");
        new AlertDialog.Builder(this).setTitle("Webhook de un canal privado").setMessage("Pega el webhook directamente aquí. No lo compartas ni lo publiques en GitHub. Se guarda solo en esta TV.").setView(input).setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(d,w)->{
            prefs.edit().remove("autoTitle").remove("autoDuration").apply();
            if (!DiscordSender.save(this,input.getText().toString().trim())) Toast.makeText(this,"URL de webhook no válida",Toast.LENGTH_LONG).show();
            render();
        }).show();
    }
    private void authorizeMovie() {
        String title = prefs.getString("title","");
        long duration = prefs.getLong("duration",-1);
        if (!MediaProbe.connected || title.isEmpty() || duration<=0 || !DiscordSender.configured(this)) {
            Toast.makeText(this,"Primero configura Discord y detecta título y duración de Netflix.",Toast.LENGTH_LONG).show(); return;
        }
        new AlertDialog.Builder(this).setTitle("Autorizar solo esta película").setMessage(title+"\n\nSi Netflix comunica que llegó al 98 % o más, se enviará el título a tu canal. Confirma que es tu propia reproducción y que el canal es privado. No se vigilarán otras películas después del envío.").setNegativeButton("Cancelar",null).setPositiveButton("Autorizar",(d,w)->{
            prefs.edit().putString("autoTitle",title).putLong("autoDuration",duration).putBoolean("running",true).putLong("deadline",SystemClock.elapsedRealtime()+14400000L).putString("status","Envío automático autorizado para un título").apply(); render();
        }).show();
    }
    private void manualMovie() {
        if (!DiscordSender.configured(this)) { Toast.makeText(this,"Configura el webhook primero.",Toast.LENGTH_LONG).show(); return; }
        EditText input=new EditText(this);input.setSingleLine(true);input.setText(prefs.getString("title",""));input.setHint("Título de la película");
        new AlertDialog.Builder(this).setTitle("Registrar película vista").setMessage("Confirma que tú terminaste esta película. Se enviará únicamente el título al canal configurado.").setView(input).setNegativeButton("Cancelar",null).setPositiveButton("Registrar",(d,w)->{
            String title=input.getText().toString().trim();
            if (!title.isEmpty()) {
                prefs.edit().remove("autoTitle").remove("autoDuration").apply();
                DiscordSender.send(this,"Película vista en Netflix: "+title);
            }
        }).show();
    }
    private void render() {
        if (prefs.getBoolean("running",false) && SystemClock.elapsedRealtime()>prefs.getLong("deadline",0)) prefs.edit().putBoolean("running",false).remove("autoTitle").remove("autoDuration").putString("status","Prueba finalizada.").apply();
        result.setText("Discord: " + (DiscordSender.configured(this)?"Configurado":"No configurado") + "\nEnvío autorizado: " + prefs.getString("autoTitle","Ninguno") + "\nÚltimo envío: " + DiscordSender.status(this) + "\nAndroid: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\nAcceso multimedia: " + (MediaProbe.connected?"Conectado":"No conectado") + "\nPrueba: " + (prefs.getBoolean("running",false)?"Activa":"Inactiva") + "\nMuestras: " + prefs.getInt("samples",0) + "\nNetflix detectado: " + (prefs.getBoolean("seen",false)?"Sí":"Aún no") + "\nÚltimo título disponible: " + prefs.getString("title","No disponible") + "\nÚltima duración disponible: " + time(prefs.getLong("duration",-1)) + "\nÚltima posición disponible: " + time(prefs.getLong("position",-1)) + "\nÚltimo estado disponible: " + prefs.getString("playback","No disponible") + "\n\n" + prefs.getString("status","Listo para iniciar") + "\nLos últimos datos pueden provenir de muestras distintas. No prueban que una película haya terminado.");
    }
    private String time(long ms) { if(ms<0) return "No disponible"; long s=ms/1000; return String.format(java.util.Locale.ROOT,"%d:%02d:%02d",s/3600,(s/60)%60,s%60); }
    private int dp(int n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private TextView text(String s,int size,int color) { TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);return t; }
    private GradientDrawable shape(int color) { GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(10));return d; }
    private void button(LinearLayout l,String label,View.OnClickListener listener) {
        Button b=new Button(this); b.setAllCaps(false); b.setText(label);b.setTextSize(16);b.setTextColor(Color.WHITE);b.setFocusable(true);
        StateListDrawable bg=new StateListDrawable();bg.addState(new int[]{android.R.attr.state_focused},shape(0xff6849a8));bg.addState(new int[]{},shape(0xff302b40));b.setBackground(bg);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.bottomMargin=dp(8);l.addView(b,lp);b.setOnClickListener(listener);
    }
}
