# Especificación: AETHERIUM Control Manifest v1

Este documento define una configuración declarativa. No es código ejecutable.

## Ejemplo

```json
{
  "schema": "aetherium:client_manifest",
  "schemaVersion": 1,
  "revision": 1,
  "minecraft": "26.4.1",
  "client": {
    "modId": "aetherium_visuals",
    "minVersion": "0.1.0",
    "maxVersion": "*"
  },
  "assets": [
    {
      "id": "aetherium:profile_frame_01",
      "type": "image/png",
      "url": "https://assets.example.invalid/aetherium/profile-frame-01.png",
      "sha256": "REPLACE_WITH_REAL_SHA256",
      "size": 12345
    }
  ],
  "ui": {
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

Los valores del ejemplo son ilustrativos. No apuntan a recursos reales.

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
- Lista de formatos permitidos: PNG, JPEG, WEBP y OGG solo cuando el cliente soporte el tipo.
- Límites configurables de bytes y dimensiones.
- No SVG activo, HTML, JavaScript, JAR ni archivos ejecutables.
- El hash forma parte de la identidad de caché.
- No reemplazar la última configuración válida hasta terminar todas las verificaciones.

## Actualización

El servidor envía primero revision + hash del manifiesto. El cliente compara, descarga diferencias y valida. Solo entonces activa la revisión completa. Si algo falla, conserva la anterior.

## Temporadas y flechas (Visual 0.9.7)

`season` (opcional) lo genera CONTROL desde `temporadas.yml`: `id`, `nombre` y, opcionalmente,
`tema`, `borde`, `adorno`, `fondo`, `flecha`, `estela` por nombre. `fondo` y `flecha` admiten
`fondo:archivo` y `flecha:archivo` para imágenes del servidor. Los nombres desconocidos se ignoran.
La temporada se muestra sobre la elección del jugador sin borrarla y él puede apagarla.

Las imágenes de `imagenes/flechas/` viajan en `assets` con `kind: "flecha"` y `layout: [x, y]` opcional.
No se envían sonidos ni código.

## Interfaces y reemplazos (Visual 0.9.8)

`screens` sale de `interfaces.yml` (cuadros, imágenes, textos y botones; las acciones siguen
limitadas a `config.yml`). Assets `kind: "imagen"` son imágenes de esas interfaces y
`kind: "reemplazo"` sustituye una textura del mod mientras dura la conexión.
El canal `aetherium:open_screen` pide abrir una interfaz por su nombre.

## GIF animados (Visual 0.9.9)

CONTROL convierte los `.gif` de fondos, flechas e interfaz en un PNG con los cuadros en cuadrícula
(máx. 32) y añade `frames`, `columns` y `delay` (ms) al asset.
