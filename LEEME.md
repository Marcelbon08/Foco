# Foco: bloqueador de apps para estudiar

App para Android (8.0 o superior) que bloquea las apps que elijas durante el tiempo que marques.

## Qué hace
- Eliges las apps que te distraen (TikTok, Instagram, juegos…).
- Marcas cuánto vas a estudiar (de 5 minutos a 3 horas).
- **Modo estricto**: no puedes parar la sesión hasta que acabe.
- **Bloquear Ajustes** (opcional, solo en modo estricto): tampoco puedes entrar en Ajustes ni desinstalar Foco para hacer trampas.
- Si abres una app bloqueada, te devuelve al inicio y te enseña una pantalla con el tiempo que falta.
- Las llamadas, la cámara y cualquier app que no hayas marcado siguen funcionando.

## Cómo instalarla en tu móvil

### 1. Instala Android Studio en el PC
Descárgalo gratis de developer.android.com/studio y sigue el instalador con las opciones por defecto.

### 2. Abre el proyecto
1. Descomprime `Foco.zip`.
2. En Android Studio: **File > Open** y elige la carpeta `Foco`.
3. Espera a que termine el "Gradle sync" (abajo a la derecha). La primera vez tarda unos minutos porque descarga cosas.
   - Si te sugiere actualizar Gradle o el "Android Gradle Plugin", puedes aceptar.

### 3. Prepara el móvil
1. **Ajustes > Información del teléfono** y toca 7 veces **Número de compilación** hasta que diga que eres desarrollador.
2. **Ajustes > Sistema > Opciones de desarrollador** y activa **Depuración USB**.
3. Conecta el móvil al PC con el cable USB y acepta el aviso de "¿Permitir depuración USB?".

### 4. Instala
Arriba en Android Studio, elige tu móvil en la lista de dispositivos y pulsa el botón verde ▶ (**Run**). La app se instala y se abre sola.

> ¿Prefieres un APK para pasarlo al móvil? **Build > Build App Bundle(s) / APK(s) > Build APK(s)**. Lo encontrarás en `app/build/outputs/apk/debug/app-debug.apk`.

### 5. Activa el permiso
1. Abre Foco y pulsa **Activar permiso**.
2. Busca **Foco** (a veces está en "Apps instaladas" o "Servicios descargados") y actívalo.
3. **Si sale "Ajuste restringido"** (Android 13 o superior): ve a **Ajustes > Aplicaciones > Foco**, toca los **⋮** de arriba a la derecha y elige **Permitir ajustes restringidos**. Luego vuelve al paso 2.

## Ojo
- Si activas "Bloquear Ajustes", durante la sesión no podrás entrar en Ajustes. Para cosas urgentes, el teléfono y las llamadas siguen funcionando.
- Si reinicias el móvil, el bloqueo sigue cuando vuelve a encenderse (el permiso de accesibilidad se reactiva solo).
- Algunas marcas (Xiaomi, Huawei…) cierran apps en segundo plano. Si deja de bloquear, desactiva el "ahorro de batería" para Foco.

## Archivos
- `MainActivity.kt`: pantalla principal (elegir apps, tiempo, empezar).
- `BlockerService.kt`: el servicio que detecta qué app abres y la bloquea.
- `BlockActivity.kt`: la pantalla de "Ahora toca estudiar".
- `Store.kt`: guarda la configuración y el fin de la sesión.
