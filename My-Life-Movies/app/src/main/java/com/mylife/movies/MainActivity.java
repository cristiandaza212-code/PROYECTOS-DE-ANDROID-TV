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
        layout.addView(text("NETFLIX + DISCORD  /  V0.4.0",14,0xffaaaab9));
        TextView intro = text("Inicia el seguimiento de tu propia película y abre Netflix. Al detectar un posible final, te pediremos el título al volver. No se publica nada sin tu confirmación.",17,0xffe8e8ef); intro.setPadding(0,dp(10),0,dp(12)); layout.addView(intro);
        button(layout,"1. Abrir ajustes de acceso a notificaciones",v -> {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); }
            catch (RuntimeException ex) { Toast.makeText(this,"Tu TV no ofrece este ajuste. No se puede autorizar la prueba desde aquí.",Toast.LENGTH_LONG).show(); }
        });
        button(layout,"2. Iniciar prueba (10 min)",v -> {
            if (!MediaProbe.connected) { Toast.makeText(this,"Primero concede acceso y regresa a la app.",Toast.LENGTH_LONG).show(); return; }
            if (prefs.getBoolean("pendingMovie",false)) { showPendingMovie(); return; }
            prefs.edit().clear().putBoolean("running",true).putLong("deadline",SystemClock.elapsedRealtime()+600000L).putString("status","Esperando Netflix...").apply(); render();
        });
        button(layout,"3. Abrir Netflix",v -> {
            Intent i = getPackageManager().getLeanbackLaunchIntentForPackage("com.netflix.ninja");
            if (i == null) i = getPackageManager().getLaunchIntentForPackage("com.netflix.ninja");
            if (i != null) startActivity(i); else Toast.makeText(this,"Abre Netflix desde el inicio del TV.",Toast.LENGTH_LONG).show();
        });
        button(layout,"4. Detener prueba",v -> { prefs.edit().putBoolean("running",false).remove("pcMode").remove("movieTracking").remove("autoTitle").remove("autoDuration").putString("status","Prueba detenida por el usuario").apply(); render(); });
        button(layout,"Borrar resultados",v -> { prefs.edit().clear().apply(); render(); });
        button(layout,"Discord: configurar webhook",v -> configureDiscord());
        button(layout,"Discord: enviar mensaje de prueba",v -> {
            new AlertDialog.Builder(this).setTitle("Enviar prueba a Discord").setMessage("Se enviará un mensaje de prueba sin información de películas al canal configurado.").setNegativeButton("Cancelar",null).setPositiveButton("Enviar",(d,w)->DiscordSender.send(this,"My Life Movies: conexión de prueba.")).show();
        });
        button(layout,"Iniciar seguimiento de mi película (4 h)",v -> startMovieTracking());
        button(layout,"Windows: configurar conexión",v -> configurePc());
        button(layout,"Windows: iniciar seguimiento de mi película (4 h)",v -> startPcTracking());
        button(layout,"Revisar película pendiente",v -> showPendingMovie());
        button(layout,"Discord: confirmar y registrar título manualmente",v -> manualMovie());
        button(layout,"Discord: desactivar y olvidar webhook",v -> {
            prefs.edit().clear().apply();
            DiscordSender.forget(this); render();
        });
        result = text("",18,0xffeeeeff); result.setPadding(dp(18),dp(16),dp(18),dp(16)); result.setBackground(shape(0xff23232e)); layout.addView(result); render();
    }
    @Override protected void onResume() { super.onResume(); handler.removeCallbacks(update); handler.post(update); if (prefs.getBoolean("pendingMovie",false) && !prefs.getBoolean("pcMode",false)) showPendingMovie(); }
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
    private void configurePc() {
        SharedPreferences pc=getSharedPreferences("pc",MODE_PRIVATE);
        LinearLayout fields=new LinearLayout(this);fields.setOrientation(LinearLayout.VERTICAL);
        EditText ip=new EditText(this);ip.setSingleLine(true);ip.setHint("IP privada del PC");ip.setText(pc.getString("ip",""));fields.addView(ip);
        EditText token=new EditText(this);token.setSingleLine(true);token.setHint("Código de conexión del PC");token.setText(pc.getString("token",""));fields.addView(token);
        new AlertDialog.Builder(this).setTitle("Conectar con Windows").setMessage("Usa solo tu PC autorizado en la misma red privada. Se enviarán únicamente posición y estado durante el seguimiento que inicies.").setView(fields)
          .setNegativeButton("Cancelar",null).setPositiveButton("Guardar",(d,w)->{
              String host=ip.getText().toString().trim(),key=token.getText().toString().trim();
              if(!PcBridge.validIp(host)||!key.matches("[a-f0-9]{24}")){Toast.makeText(this,"IP privada o código inválido",Toast.LENGTH_LONG).show();return;}
              prefs.edit().putBoolean("running",false).remove("pcMode").apply();
              pc.edit().putString("ip",host).putString("token",key).apply();render();
          }).show();
    }
    private void startPcTracking(){
        SharedPreferences pc=getSharedPreferences("pc",MODE_PRIVATE);
        if(!MediaProbe.connected||!PcBridge.validIp(pc.getString("ip",""))||!pc.getString("token","").matches("[a-f0-9]{24}")){
            Toast.makeText(this,"Configura el PC y concede acceso multimedia primero.",Toast.LENGTH_LONG).show();return;
        }
        if(prefs.getBoolean("pendingMovie",false)&&!prefs.getBoolean("pcMode",false)){showPendingMovie();return;}
        new AlertDialog.Builder(this).setTitle("Enviar progreso a mi PC").setMessage("Confirma que es tu propia reproducción y que puedes usar ambos dispositivos. El PC recibirá posición y estado por hasta 4 horas. No recibirá títulos, cuentas ni notificaciones. No se publicará nada automáticamente.")
        .setNegativeButton("Cancelar",null).setPositiveButton("Iniciar",(d,w)->{
            prefs.edit().clear().putBoolean("running",true).putBoolean("movieTracking",true).putBoolean("pcMode",true)
              .putString("pcSession",java.util.UUID.randomUUID().toString()).putLong("deadline",SystemClock.elapsedRealtime()+14400000L)
              .putString("status","Seguimiento para Windows activo").apply();render();
        }).show();
    }
    private boolean pendingDialogOpen;
    private void startMovieTracking() {
        if (prefs.getBoolean("pendingMovie",false)) { showPendingMovie(); return; }
        if (!MediaProbe.connected) {
            Toast.makeText(this,"Primero concede acceso multimedia.",Toast.LENGTH_LONG).show(); return;
        }
        new AlertDialog.Builder(this).setTitle("Seguir mi película")
            .setMessage("Confirma que vas a ver tu propia película. Durante un máximo de cuatro horas, se buscará un posible final. No se enviará nada hasta que confirmes el título.")
            .setNegativeButton("Cancelar",null).setPositiveButton("Iniciar",(d,w)->{
                prefs.edit().clear().putBoolean("running",true).putBoolean("movieTracking",true)
                    .putLong("deadline",SystemClock.elapsedRealtime()+14400000L).putString("status","Esperando reproducción de Netflix").apply(); render();
            }).show();
    }
    private void showPendingMovie() {
        if (pendingDialogOpen) return;
        if (prefs.getBoolean("pcMode",false)) { Toast.makeText(this,"Revisa el seguimiento desde Windows. Puedes borrar resultados para descartarlo.",Toast.LENGTH_LONG).show(); return; }
        if (!prefs.getBoolean("pendingMovie",false)) {
            Toast.makeText(this,"No hay película pendiente.",Toast.LENGTH_SHORT).show(); return;
        }
        EditText input=new EditText(this); input.setSingleLine(true);
        input.setHint("Título de la película");
        input.setText(prefs.getString("pendingTitle",""));
        AlertDialog dialog=new AlertDialog.Builder(this)
            .setTitle("¿Terminaste una película?")
            .setMessage("Netflix cambió o terminó la reproducción. Última posición: "+time(prefs.getLong("pendingPosition",-1))+".\nConfirma que tú la terminaste y escribe su título. Si solo saliste o cambiaste de película, descártala.")
            .setView(input).setCancelable(false)
            .setNegativeButton("Descartar",(d,w)->clearPending())
            .setNeutralButton("Más tarde",null)
            .setPositiveButton("Confirmar y publicar",null).create();
        pendingDialogOpen=true;
        dialog.setOnDismissListener(d->{pendingDialogOpen=false;render();});
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String title=input.getText().toString().trim();
            if(title.isEmpty()){input.setError("Escribe el título");return;}
            if(!DiscordSender.configured(this)){Toast.makeText(this,"Configura Discord primero. Pulsa Más tarde.",Toast.LENGTH_LONG).show();return;}
            clearPending();
            DiscordSender.send(this,"Película vista en Netflix: "+title);
            dialog.dismiss();
        }));
        dialog.show();
    }
    private void clearPending() {
        prefs.edit().remove("pendingMovie").remove("pendingPosition").remove("pendingTitle").putString("status","Registro revisado").apply();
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
        result.setText("Discord: " + (DiscordSender.configured(this)?"Configurado":"No configurado") + "\nModo Windows: " + (prefs.getBoolean("pcMode",false)?"Activo":"Inactivo") + "\nPelícula pendiente: " + (prefs.getBoolean("pendingMovie",false)?"Sí":"No") + "\nÚltimo envío: " + DiscordSender.status(this) + "\nAndroid: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\nAcceso multimedia: " + (MediaProbe.connected?"Conectado":"No conectado") + "\nPrueba: " + (prefs.getBoolean("running",false)?"Activa":"Inactiva") + "\nMuestras: " + prefs.getInt("samples",0) + "\nNetflix detectado: " + (prefs.getBoolean("seen",false)?"Sí":"Aún no") + "\nÚltimo título disponible: " + prefs.getString("title","No disponible") + "\nÚltima duración disponible: " + time(prefs.getLong("duration",-1)) + "\nÚltima posición disponible: " + time(prefs.getLong("position",-1)) + "\nÚltimo estado disponible: " + prefs.getString("playback","No disponible") + "\n\n" + prefs.getString("status","Listo para iniciar") + "\nLos últimos datos pueden provenir de muestras distintas. No prueban que una película haya terminado.");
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
