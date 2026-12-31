# AETHERIUM CONTROL Paper 0.9.2

Plugin de distribución de manifiestos, pantallas y acciones de AETHERIUM para Paper 26.4.1 / Java 25.

## Integración oficial

- Cliente: AETHERIUM-VISUAL Fabric 0.9.11.
- Interfaz de respaldo: AETHERIUM-PAPER-VISUAL 0.3.0.
- Economía: AETHERIUM-ECONOMY-AC 0.16.1.
- Canal de manifiesto: `aetherium:control`.
- Tienda: recibe `aetherium:shop_request` y `aetherium:shop_buy`; consulta `NpcMarketApi` por Bukkit ServicesManager y no mantiene saldos propios.
- Mercados de jugadores: obtiene metadatos mediante `NpcMarketApi.shops()`.
- Subastas: reenvía las solicitudes `aetherium:auction_*` al puente autoritativo de Economy AC.

Economy AC conserva la autoridad de AC, precios, stock, custodia, pagos, entregas y subastas. CONTROL no depende de Vault y no debe usar Vault para operaciones internas de AETHERIUM.

## Compatibilidad y arranque

El plugin declara Economy como dependencia opcional. Si Economy AC no está habilitado, el resto de CONTROL puede distribuir la interfaz y las funciones económicas muestran el estado no disponible; no se mantiene una economía duplicada.

Paper Visual declara CONTROL como `softdepend`, por lo que se inicia después de este plugin cuando ambos están instalados. Vault es opcional y solo lo consume Economy AC para compatibilidad con plugins externos.

## Compilar

```bash
gradle clean build --no-daemon
```

El artefacto generado es `build/libs/aetherium-control-0.9.2.jar`.
