# My Life Movies v0.2.0
Android TV 14. Diagnóstico Netflix y envío opcional a Discord.

## Compilar
Descarga My-Life-Movies-v0.2.0 desde Actions y extrae app-debug.apk. Los APK debug de ejecuciones diferentes pueden tener firmas distintas; si Android no permite actualizar, desinstala la versión anterior (se perderán sus datos locales) antes de instalar la nueva. Usa solo métodos autorizados de instalación.

## Privacidad y uso
El acceso a notificaciones es un permiso amplio requerido por Android para consultar sesiones multimedia de otras apps. No se leen mensajes ni se capturan pantallas. No eludas restricciones del sistema. La prueba normal no envía datos, solo examina sesiones de Netflix.

Crea un webhook en un canal privado de tu servidor Discord y pégalo únicamente en la configuración de la app. Nunca lo publiques en GitHub. El webhook se guarda en preferencias privadas de la aplicación, no se incluye en el APK ni en el repositorio. Puedes enviar un mensaje de prueba. No se envían menciones.

Para el envío automático, detecta primero el título y duración, vuelve a la app, confirma que es tu propia película y autoriza ese título; vuelve a Netflix. Solo se intenta un envío al llegar al 98% del mismo título y duración durante un máximo de cuatro horas. El 98% es una aproximación, no prueba de finalización ni distingue necesariamente película de episodio; no se monitorea otro título automáticamente. Si no aparecen metadatos o el sistema interrumpe el servicio, usa el registro manual con confirmación. No se reintenta automáticamente un envío fallido. Puedes detener la prueba, borrar resultados o desactivar Discord y olvidar el webhook. Revoca el permiso desde Ajustes cuando no lo necesites.
