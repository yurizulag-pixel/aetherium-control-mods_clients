# AETHERIUM CONTROL — Mods & Clients

Plugin central de control dinámico para el ecosistema AETHERIUM (Minecraft 1.21.4 / Java 21).

## Objetivo

Permitir que el servidor publique configuraciones, recursos visuales y definiciones de interfaz para los clientes compatibles, sin exigir una descarga del mod por cada cambio de imágenes, temas, botones, orden o visibilidad.

Este proyecto será el **plugin Paper de control y distribución**. El cliente compatible (principalmente AETHERIUM-VISUAL) será el renderizador y aplicará las actualizaciones recibidas.

## Qué podrá actualizarse sin descargar un nuevo cliente

- Imágenes, iconos, fondos, marcos, retratos y decoraciones.
- Temas, paletas, estilos y opciones de personalización.
- Botones existentes: texto, icono, posición, orden, categoría, visibilidad y permisos.
- Entradas de menú declarativas para módulos nuevos.
- Configuraciones del HUD y de la Biblioteca Visual.
- Mensajes, etiquetas y metadatos de módulos.

## Límite importante

El sistema no descargará ni ejecutará código Java arbitrario en el cliente. Un botón nuevo podrá aparecer dinámicamente si usa un tipo de componente y una acción que el cliente ya conoce. Para una función completamente nueva que requiera lógica de cliente, un nuevo renderer, una pantalla especial o un protocolo nuevo, sí hará falta actualizar AETHERIUM-VISUAL (o su runtime compartido).

Las acciones sensibles siempre se ejecutan y validan en Paper. Nunca se permitirá que una configuración visual ejecute comandos arbitrarios del servidor.

## Arquitectura

1. **AETHERIUM CONTROL (este repositorio, Paper):** administra versiones de configuración, catálogo de recursos, módulos, permisos y publicación.
2. **AETHERIUM-VISUAL (Fabric):** recibe el manifiesto, descarga recursos aprobados, los almacena en caché y renderiza los componentes declarativos.
3. **AETHERIUM-CORE:** descubrimiento de módulos y contratos comunes del ecosistema.
4. **Plugins de dominio:** registran sus secciones y acciones mediante adaptadores explícitos. Cada plugin conserva la autoridad de sus datos.

## Protocolo y distribución

- Canal de integración reservado: `aetherium:control`.
- Manifiestos JSON versionados, con esquema y compatibilidad declarados.
- Recursos con SHA-256, tamaño máximo, tipo MIME permitido y URL HTTPS.
- Descarga incremental: solo recursos cuyo hash cambió.
- Caché local y fallback a la última configuración válida.
- Publicación atómica: validar el manifiesto completo antes de activarlo.
- Compatibilidad explícita de versión mínima/máxima del cliente.
- Los clientes rechazan manifiestos inválidos, recursos no permitidos o versiones incompatibles.

## Flujo de actualización

1. El administrador modifica la configuración desde el panel de Arquitecto o los archivos de control.
2. CONTROL valida la configuración y publica una nueva revisión.
3. El servidor notifica a los clientes conectados.
4. AETHERIUM-VISUAL descarga únicamente los recursos nuevos o modificados.
5. El cliente aplica la configuración sin reiniciar Minecraft, si el tipo de cambio lo permite.
6. Si falla la descarga o validación, mantiene la última versión válida.

## Seguridad

- Solo administradores autorizados pueden publicar cambios.
- El manifiesto no contiene contraseñas ni secretos.
- No se aceptan scripts, clases Java, JAR, comandos de consola ni código ejecutable como recursos.
- Los botones solo invocan IDs de acciones previamente registradas y autorizadas.
- Cada acción se valida en el plugin propietario del módulo.
- Los recursos se validan por hash, tamaño, formato y origen permitido.
- Se registra quién publicó cada revisión y cuándo.
- La interfaz del jugador no revela herramientas del panel Arquitecto.

## Alcance de cuentas y repositorios

Se mantiene la regla acordada para AETHERIUM: integrar proyectos de alcusero y darcus; de los repositorios de Yuri, únicamente Skill-Forge. Este repositorio de CONTROL es el componente de distribución/configuración y no amplía esa autorización.

## Estado

## Primera conexión implementada

El repositorio ya contiene una primera versión ejecutable del plugin Paper:
- Registra el canal de salida `aetherium:control`.
- Carga `plugins/AETHERIUM-Control/manifest.json`.
- Valida JSON, schema v1, revisión y límite de tamaño.
- Envía el manifiesto al cliente al entrar el jugador.
- Permite recargar y distribuir el manifiesto con `/aetheriumcontrol reload`.
- Permite consultar estado con `/aetheriumcontrol status`.

AETHERIUM-VISUAL ya registra el payload Fabric del canal, procesa el manifiesto y genera los botones visibles del menú principal desde `ui.menus[player.main].components`. La compilación de AETHERIUM-VISUAL terminó correctamente y generó su artefacto JAR.

## Instalación de prueba

1. Compilar e instalar el JAR de este repositorio en Paper 1.21.4.
2. Instalar el JAR Fabric compatible de AETHERIUM-VISUAL en el cliente.
3. Iniciar/reiniciar el servidor para que CONTROL cree `plugins/AETHERIUM-Control/manifest.json`.
4. Entrar con el cliente Fabric; CONTROL envía el manifiesto automáticamente.
5. Modificar el manifiesto y ejecutar `/aetheriumcontrol reload` para actualizar el menú de jugadores conectados.

## Versión 0.2.0 (requiere AETHERIUM-VISUAL 0.3.0)

- **Imágenes:** copia PNG (máx. 2 MB, 2048 px) en `plugins/AETHERIUM-Control/imagenes/fondos/` o `.../marcos/` y ejecuta `/aetheriumcontrol reload`. Se envían por el canal del juego, sin alojamiento web; el cliente las guarda en caché por SHA-256.
- **Quitar un botón:** en `manifest.json`, `"visible": false`. Si se ocultan todos, el cliente vuelve al menú base. "Ajustes" no puede quitarse.
- **Crear un botón:** añade el componente con `"action": {"type": "send_module_action", "target": "evento"}` y define `evento` en `config.yml`.
- **Canales:** `aetherium:control`, `aetherium:asset`, `aetherium:asset_request`, `aetherium:action`.

Pendiente: prueba conectada en un servidor real, iconos de botones y adornos enviados por el servidor.
