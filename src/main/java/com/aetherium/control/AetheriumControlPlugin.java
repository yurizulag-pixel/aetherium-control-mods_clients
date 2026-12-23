package com.aetherium.control;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public final class AetheriumControlPlugin extends JavaPlugin implements Listener {
    public static final String CHANNEL = "aetherium:control";
    private static final int MAX_MANIFEST_BYTES = 30_000;
    private volatile byte[] manifestPayload;

    @Override
    public void onEnable() {
        saveResource("manifest.json", false);
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        Bukkit.getPluginManager().registerEvents(this, this);
        if (!reloadManifest()) {
            getLogger().severe("Manifiesto inválido. CONTROL no enviará configuraciones hasta corregir plugins/AETHERIUM-Control/manifest.json.");
        }
        getLogger().info("AETHERIUM CONTROL habilitado. Canal: " + CHANNEL);
    }

    @Override
    public void onDisable() {
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(this, CHANNEL);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && manifestPayload != null) sendManifest(player);
        }, 40L);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("aetherium.control.admin")) {
            sender.sendMessage("No tienes permiso para administrar AETHERIUM CONTROL.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!reloadManifest()) {
                sender.sendMessage("El manifiesto no es válido. Se conserva la última versión válida.");
                return true;
            }
            int sent = 0;
            for (Player player : Bukkit.getOnlinePlayers()) {
                sendManifest(player);
                sent++;
            }
            sender.sendMessage("AETHERIUM CONTROL: manifiesto recargado y enviado a " + sent + " jugadores.");
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("status")) {
            sender.sendMessage("AETHERIUM CONTROL: " + (manifestPayload == null ? "sin manifiesto válido" : manifestPayload.length + " bytes listos para distribuir") + ".");
            return true;
        }
        sender.sendMessage("Uso: /aetheriumcontrol <reload|status>");
        return true;
    }

    private boolean reloadManifest() {
        Path path = getDataFolder().toPath().resolve("manifest.json");
        try {
            byte[] bytes = Files.readAllBytes(path);
            if (bytes.length == 0 || bytes.length > MAX_MANIFEST_BYTES) {
                getLogger().warning("manifest.json vacío o supera el límite de " + MAX_MANIFEST_BYTES + " bytes.");
                return false;
            }
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("schema") || !"aetherium:client_manifest".equals(json.get("schema").getAsString())
                    || !json.has("schemaVersion") || json.get("schemaVersion").getAsInt() != 1
                    || !json.has("revision")) {
                getLogger().warning("manifest.json no cumple el esquema aetherium:client_manifest v1.");
                return false;
            }
            if (!validateAssets(json)) return false;
            manifestPayload = bytes;
            getLogger().info("Manifiesto cargado: revisión " + json.get("revision").getAsLong() + " (" + bytes.length + " bytes).");
            return true;
        } catch (IOException | RuntimeException exception) {
            getLogger().warning("No se pudo cargar manifest.json: " + exception.getMessage());
            return false;
        }
    }

    private boolean validateAssets(JsonObject manifest) {
        if (!manifest.has("assets") || !manifest.get("assets").isJsonArray()) {
            getLogger().warning("El manifiesto debe incluir assets como una lista JSON.");
            return false;
        }
        JsonArray assets = manifest.getAsJsonArray("assets");
        if (assets.size() > 64) {
            getLogger().warning("El manifiesto supera el máximo de 64 imágenes.");
            return false;
        }
        Set<String> assetIds = new HashSet<>();
        for (JsonElement element : assets) {
            try {
                JsonObject asset = element.getAsJsonObject();
                String id = asset.get("id").getAsString();
                String type = asset.get("type").getAsString();
                URI uri = URI.create(asset.get("url").getAsString());
                String sha256 = asset.get("sha256").getAsString();
                long size = asset.get("size").getAsLong();
                if (!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+") || !assetIds.add(id)) {
                    getLogger().warning("ID de imagen inválido o duplicado: " + id);
                    return false;
                }
                if (!type.equals("image/png") && !type.equals("image/jpeg")) {
                    getLogger().warning("Tipo de imagen no permitido para " + id + ": " + type);
                    return false;
                }
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getUserInfo() != null) {
                    getLogger().warning("La imagen " + id + " debe usar una URL HTTPS válida.");
                    return false;
                }
                if (!sha256.matches("(?i)[0-9a-f]{64}") || size < 1 || size > 2L * 1024L * 1024L) {
                    getLogger().warning("SHA-256 o tamaño no válido para la imagen " + id + ".");
                    return false;
                }
            } catch (RuntimeException exception) {
                getLogger().warning("Entrada de imagen inválida en manifest.json: " + exception.getMessage());
                return false;
            }
        }
        return validateAssetReferences(manifest, assetIds);
    }

    private boolean validateAssetReferences(JsonObject manifest, Set<String> assetIds) {
        if (!manifest.has("ui") || !manifest.get("ui").isJsonObject()) return true;
        JsonObject ui = manifest.getAsJsonObject("ui");
        if (ui.has("background") && !assetIds.contains(ui.get("background").getAsString())) {
            getLogger().warning("ui.background referencia una imagen que no está declarada en assets.");
            return false;
        }
        if (!ui.has("menus") || !ui.get("menus").isJsonArray()) return true;
        for (JsonElement menuElement : ui.getAsJsonArray("menus")) {
            JsonObject menu = menuElement.getAsJsonObject();
            if (!menu.has("components") || !menu.get("components").isJsonArray()) continue;
            for (JsonElement componentElement : menu.getAsJsonArray("components")) {
                JsonObject component = componentElement.getAsJsonObject();
                if (component.has("icon") && !assetIds.contains(component.get("icon").getAsString())) {
                    getLogger().warning("Un botón referencia un icono que no está declarado en assets: "
                            + component.get("icon").getAsString());
                    return false;
                }
            }
        }
        return true;
    }

    private void sendManifest(Player player) {
        byte[] json = manifestPayload;
        if (json == null || !player.isOnline()) return;
        byte[] encoded = encodeMinecraftString(new String(json, StandardCharsets.UTF_8));
        if (encoded.length > 32_767) {
            getLogger().warning("Manifiesto demasiado grande para plugin messaging; no se envió a " + player.getName() + ".");
            return;
        }
        player.sendPluginMessage(this, CHANNEL, encoded);
    }

    // Minecraft's writeString format: VarInt byte length followed by UTF-8 bytes.
    private byte[] encodeMinecraftString(String value) {
        byte[] data = value.getBytes(StandardCharsets.UTF_8);
        int length = data.length;
        byte[] prefix = new byte[5];
        int count = 0;
        do {
            int part = length & 0x7F;
            length >>>= 7;
            if (length != 0) part |= 0x80;
            prefix[count++] = (byte) part;
        } while (length != 0);
        byte[] result = Arrays.copyOf(prefix, count + data.length);
        System.arraycopy(data, 0, result, count, data.length);
        return result;
    }
}
