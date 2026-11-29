# My Life Movies v0.3.0
Android TV 14. Registro de Netflix con confirmación en Discord.

## Uso
Configura un webhook de tu canal privado directamente en la app, sin compartirlo. Prueba la conexión. Concede acceso multimedia únicamente si tienes permiso para hacerlo; es un permiso amplio de Android. Inicia **Iniciar seguimiento de mi película (4 h)** antes de reproducir tu propia película. No se requiere título ni duración al inicio. Vuelve a la app cuando termines. Si hay un posible final pendiente, se abre un diálogo para introducir el título y confirmar la publicación, descartar o posponer. Si no aparece, puedes registrar manualmente tu película terminada. No se envía nada sin confirmación.

El seguimiento termina al detectar un candidato, al detenerlo o después de cuatro horas. No continúa con la siguiente película automáticamente. Con duración ausente, el sistema busca un reinicio de posición o una sesión detenida/ausente por 10 segundos tras observar reproducción suficiente (posición de al menos cinco minutos y un minuto de observación). Pausar no se considera finalizar. Cambiar de película, salir de Netflix o buscar hacia atrás puede producir un candidato incorrecto; algunas finalizaciones no se detectarán. No se lee contenido de notificaciones ni se capturan pantallas. Revoca el acceso cuando no lo uses.

## APK
Descarga My-Life-Movies-v0.3.0 desde Actions y extrae app-debug.apk. Si la firma debug cambió y Android rechaza la actualización, desinstala la anterior (perderás sus ajustes locales), instala la nueva y configura el webhook nuevamente.