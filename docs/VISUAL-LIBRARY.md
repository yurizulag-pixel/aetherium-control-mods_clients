# Biblioteca visual dinámica — AETHERIUM CONTROL

## Requisitos
- Paper 1.21.4 y Java 21.
- El plugin AETHERIUM-Control instalado en `plugins/`.
- El mod cliente AETHERIUM Visual compatible con los canales `aetherium:control`,
  `aetherium:asset_request`, `aetherium:asset` y `aetherium:action`.

## Publicar fondos y marcos
1. Inicia el servidor una vez para que se creen las carpetas.
2. Copia archivos PNG a:
   - `plugins/AETHERIUM-Control/imagenes/fondos/`
   - `plugins/AETHERIUM-Control/imagenes/marcos/`
3. Cada imagen debe pesar como máximo 2 MB y medir como máximo 2048 x 2048 px.
4. Ejecuta `/aetheriumcontrol reload`.
5. Los clientes compatibles reciben el manifiesto y solicitan las imágenes por hash SHA-256.
   El servidor transmite los archivos en fragmentos para limitar el tamaño de cada mensaje.

Se admiten hasta 64 imágenes. Los nombres de archivo se usan como identificadores visibles
en la biblioteca del cliente.

## Botones interactivos
En `manifest.json`, un botón puede usar:
```json
{
  "action": {
    "type": "send_module_action",
    "target": "evento"
  }
}
```
La clave `evento` se configura en `config.yml` bajo `acciones`. El comando configurado
lo ejecuta el jugador, no la consola, por lo que se respetan sus permisos. También puede
definirse una permission explícita en `permiso`. Se aplica un intervalo mínimo de un
segundo entre acciones por jugador.

## Ajuste de marcos
Para un marco cuyo retrato no coincida con la geometría estándar, añade siete fracciones
bajo `marcos.<nombre>` en `config.yml`: centro X, centro Y, radio, inicio X del texto,
fin X del texto, Y de la primera fila y Y de la última fila.

## Comandos
- `/aetheriumcontrol reload`: recarga configuración, vuelve a escanear imágenes y envía
  el manifiesto actualizado a los jugadores conectados.
- `/aetheriumcontrol status`: muestra si hay un manifiesto válido preparado.

El acceso a estos comandos requiere `aetherium.control.admin` (por defecto, operadores).
