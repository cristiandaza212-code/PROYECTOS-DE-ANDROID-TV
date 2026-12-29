# X3 Wi-Fi Bridge

Puente experimental para usar un mando X3 emparejado por Bluetooth con Google TV y enviar sus entradas al PC por la red local.

## Componentes
- `app/`: aplicación Android TV.
- `PC-Windows/receiver.py`: receptor UDP para Windows y mando virtual Xbox 360 mediante ViGEmBus.

## Compilar APK
El APK se compila automáticamente con GitHub Actions al subir cambios. También se puede ejecutar manualmente desde **Actions → Build X3 Wi-Fi Bridge APK → Run workflow**. El resultado aparece como artefacto `X3-WiFi-Bridge-debug-apk`.

## Preparación del PC
1. Instala Python 3.
2. En CMD dentro de `PC-Windows`: `py -m pip install -r requirements.txt`
3. Ejecuta `ipconfig` y apunta la IPv4 del adaptador Wi-Fi.
4. Ejecuta `py receiver.py`.
5. Permite Python en el Firewall de Windows para redes privadas cuando lo solicite.

## Preparación del TV
1. Empareja el X3 desde Ajustes → Mandos y accesorios.
2. Abre X3 Wi-Fi Bridge, introduce la IPv4 del PC y pulsa Conectar.
3. Deja la aplicación abierta y enfocada mientras juegas.

Ambos equipos deben estar en la misma red local. Puerto UDP: **26760**.

## Limitaciones conocidas
- Prototipo inicial; el mapeo de botones puede variar según el modo del X3.
- La app debe permanecer abierta y enfocada.
- La app no incluye un servicio en segundo plano ni oculta su actividad.
- No se ha probado aún en el modelo concreto de Google TV ni con este mando.
