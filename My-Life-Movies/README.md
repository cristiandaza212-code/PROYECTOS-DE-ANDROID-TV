# My Life Movies v0.1.0
Diagnóstico local para Android TV 14. No es todavía un bot ni garantiza que Netflix publique metadatos.

## Compilar
En Actions ejecuta **Compilar My Life Movies** y descarga el artefacto My-Life-Movies-v0.1.0. Extrae el ZIP: contiene el APK debug firmado por Gradle. También se puede compilar dentro de esta carpeta con JDK 17, Android SDK 34 y Gradle 8.7: gradle :app:assembleDebug.

## Prueba
Instala el APK en tu TV con un método de instalación autorizado, abre la aplicación y concede acceso a notificaciones solo si estás de acuerdo: es un permiso amplio que Android exige para consultar sesiones multimedia de otras apps. La app no lee contenido de notificaciones ni solicita acceso a Internet. Inicia la prueba, abre Netflix, reproduce durante unos 30 segundos, regresa al diagnóstico y detén la prueba. Puedes borrar los datos y revocar el permiso desde Ajustes. Si el TV no ofrece ese ajuste o restringe el permiso, no intentes eludirlo.

Se consulta exclusivamente el estado multimedia de Netflix cada 2.5 segundos durante una prueba de hasta diez minutos. Se conservan localmente los últimos datos disponibles, no necesariamente simultáneos. No se capturan pantallas, mensajes ni credenciales. La prueba no acredita que un título haya finalizado. Si no se muestra una sesión, no se puede confirmar la detección automática por esta vía. No se publica nada en Discord.
