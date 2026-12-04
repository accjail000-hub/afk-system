# afk-system

**AFK Guardian Remote** — proyecto Android para monitoreo remoto autorizado de un dispositivo propio.

## Estado del proyecto

Fase inicial: estructura Android y compilación automática del APK de depuración.

## Componentes previstos

- **Android agent:** aplicación Kotlin para el dispositivo vigilado.
- **Captura remota:** MediaProjection, siempre con autorización explícita del usuario en Android.
- **Control remoto:** AccessibilityService habilitado manualmente por el propietario del dispositivo.
- **Transporte:** WebRTC para video y canal de datos autenticado para gestos.
- **Dashboard:** panel web adaptable para visualizar y controlar el dispositivo vinculado.

## Dispositivo de prueba inicial

- Samsung Galaxy A04s
- Juego de prueba: MU Online
- Objetivo inicial de video: 480p, 5–10 FPS, sin audio.
- Control remoto: únicamente después de vincular y autorizar ambos dispositivos.

## Seguridad

No se deben guardar tokens, contraseñas, claves privadas ni credenciales en el repositorio. La captura de pantalla y la accesibilidad requieren autorización visible del propietario del teléfono. El agente no implementa control remoto en esta compilación inicial.

## Compilación

Cada push a `main` y cada ejecución manual activa el workflow **Android APK**. El APK de depuración se publica como artefacto de GitHub Actions.

## Próximas fases

1. Captura de pantalla con MediaProjection.
2. Canal WebRTC de video bajo demanda.
3. Vinculación segura entre agente y administrador.
4. Gestos remotos mediante AccessibilityService.
5. Panel web de administración.
