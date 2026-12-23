# Especificación: AETHERIUM Control Manifest v1

Este documento define una configuración declarativa. No es código ejecutable.

## Ejemplo

```json
{
  "schema": "aetherium:client_manifest",
  "schemaVersion": 1,
  "revision": 1,
  "minecraft": "1.21.4",
  "client": {
    "modId": "aetherium_visuals",
    "minVersion": "0.1.0",
    "maxVersion": "*"
  },
  "assets": [
    {
      "id": "aetherium:menu_background",
      "type": "image/png",
      "url": "https://tu-dominio.example/aetherium/menu-background.png",
      "sha256": "REEMPLAZAR_POR_SHA256_REAL_DE_64_CARACTERES",
      "size": 12345
    }
  ],
  "ui": {\n    "background": "aetherium:menu_background",
    "menus": [
      {
        "id": "player.main",
        "components": [
          {
            "id": "button.profile",
            "type": "button",
            "label": "Perfil",
            "icon": "aetherium:icon_profile",
            "visible": true,
            "order": 10,
            "action": {
              "type": "open_screen",
              "target": "player.profile"
            }
          }
        ]
      }
    ]
  },
  "modules": []
}
```

Los valores del ejemplo son ilustrativos. No apuntan a recursos reales. Cada imagen referenciada debe declararse en `assets`. El cliente actual admite `image/png` y `image/jpeg`, hasta 2 MiB y 2048×2048 píxeles por imagen; la URL debe ser HTTPS y el SHA-256 debe coincidir con el archivo descargado.

## Componentes admitidos

El cliente implementará un conjunto limitado y versionado de componentes: button, image, label, spacer, panel, tab, badge, progress y list. Los componentes nuevos requieren soporte previo en el cliente.

## Acciones admitidas

Las acciones son IDs tipados, no comandos libres:
- open_screen: abre una pantalla registrada.
- request_module_view: solicita una vista de módulo registrado.
- send_module_action: envía una solicitud tipada a un módulo registrado.
- open_url: solo URLs HTTPS permitidas, con confirmación si corresponde.

CONTROL no ejecuta acciones de dominio. Las reenvía al adaptador registrado y Paper valida permisos, argumentos, estado y cooldowns.

## Reglas de recursos

- HTTPS obligatorio.
- SHA-256 obligatorio.
- Formatos habilitados en esta versión del cliente: PNG y JPEG.
- Límites configurables de bytes y dimensiones.
- No SVG activo, HTML, JavaScript, JAR ni archivos ejecutables.
- El hash forma parte de la identidad de caché.
- No reemplazar la última configuración válida hasta terminar todas las verificaciones.

## Configurar una imagen\n\n1. Publicar el archivo PNG/JPEG en una URL HTTPS directa.\n2. Calcular el SHA-256 del archivo y conocer su tamaño exacto en bytes.\n3. Añadir un objeto a `assets` con `id`, `type`, `url`, `sha256` y `size`.\n4. Para un fondo, asignar el ID a `ui.background`. Para un icono, asignarlo a `icon` en el botón correspondiente.\n5. Guardar `plugins/AETHERIUM-Control/manifest.json` y ejecutar `/aetheriumcontrol reload`.\n\nCONTROL valida los metadatos y las referencias antes de publicar. El cliente vuelve a comprobar HTTPS, tamaño, SHA-256 y dimensiones, guarda el recurso en `config/aetherium_visuals/dynamic-assets` y conserva la última imagen válida si falla una descarga.\n\n## Actualización

El servidor envía primero revision + hash del manifiesto. El cliente compara, descarga diferencias y valida. Solo entonces activa la revisión completa. Si algo falla, conserva la anterior.
