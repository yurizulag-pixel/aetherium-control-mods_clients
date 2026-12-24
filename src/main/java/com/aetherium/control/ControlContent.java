package com.aetherium.control;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.scheduler.BukkitTask;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

/** Envío de imágenes por trozos y botones interactivos. */
final class ControlContent implements PluginMessageListener, Listener {
    private static final String ASSET = "aetherium:asset";
    private static final String REQUEST = "aetherium:asset_request";
    private static final String ACTION = "aetherium:action";
    private static final int CHUNK = 24_000;
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ASSETS = 64;
    private static final int CHUNKS_PER_TICK = 2;

    private record Chunk(String sha256, int index, int total) {}

    private final AetheriumControlPlugin plugin;
    private final Map<String, byte[]> assets = new HashMap<>();
    private final Map<UUID, Queue<Chunk>> pending = new HashMap<>();
    private final Map<UUID, Set<String>> queued = new HashMap<>();
    private final Map<UUID, Long> lastAction = new HashMap<>();
    private BukkitTask sender;

    ControlContent(AetheriumControlPlugin plugin) {
        this.plugin = plugin;
    }

    void register() {
        var messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, ASSET);
        messenger.registerIncomingPluginChannel(plugin, REQUEST, this);
        messenger.registerIncomingPluginChannel(plugin, ACTION, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        sender = Bukkit.getScheduler().runTaskTimer(plugin, this::sendPending, 1L, 1L);
    }

    void unregister() {
        if (sender != null) sender.cancel();
        var messenger = Bukkit.getMessenger();
        messenger.unregisterOutgoingPluginChannel(plugin, ASSET);
        messenger.unregisterIncomingPluginChannel(plugin, REQUEST);
        messenger.unregisterIncomingPluginChannel(plugin, ACTION);
    }

    /** Lee las carpetas de imágenes y devuelve la sección "assets" del manifiesto. */
    JsonArray scanAssets() {
        assets.clear();
        pending.clear();
        queued.clear();
        JsonArray result = new JsonArray();
        scan(result, "fondos", "fondo");
        scan(result, "marcos", "marco");
        return result;
    }

    private void scan(JsonArray result, String folder, String kind) {
        File directory = new File(plugin.getDataFolder(), "imagenes/" + folder);
        if (!directory.isDirectory() && !directory.mkdirs()) return;
        File[] files = directory.listFiles((dir, name) -> name.toLowerCase().endsWith(".png"));
        if (files == null) return;
        Arrays.sort(files);
        for (File file : files) {
            if (result.size() >= MAX_ASSETS) return;
            try {
                if (file.length() > MAX_BYTES) {
                    plugin.getLogger().warning(file.getName() + " supera 2 MB; no se envía.");
                    continue;
                }
                byte[] bytes = Files.readAllBytes(file.toPath());
                if (!isValidPng(bytes)) {
                    plugin.getLogger().warning(file.getName() + " no es un PNG válido de hasta 2048 px.");
                    continue;
                }
                String sha256 = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
                assets.put(sha256, bytes);
                String name = file.getName().substring(0, file.getName().length() - 4);
                JsonObject json = new JsonObject();
                json.addProperty("id", kind + ":" + name);
                json.addProperty("kind", kind);
                json.addProperty("name", name);
                json.addProperty("sha256", sha256);
                json.addProperty("size", bytes.length);
                var layout = plugin.getConfig().getDoubleList("marcos." + name);
                if (kind.equals("marco") && layout.size() == 7) {
                    JsonArray values = new JsonArray();
                    layout.forEach(values::add);
                    json.add("layout", values);
                }
                result.add(json);
            } catch (IOException | NoSuchAlgorithmException exception) {
                plugin.getLogger().warning("No se pudo leer " + file.getName() + ": " + exception.getMessage());
            }
        }
    }

    /** Comprueba la firma PNG y las medidas declaradas en la cabecera. */
    private static boolean isValidPng(byte[] bytes) {
        if (bytes.length < 24 || ByteBuffer.wrap(bytes).getLong() != 0x89504E470D0A1A0AL) return false;
        int width = ByteBuffer.wrap(bytes, 16, 4).getInt();
        int height = ByteBuffer.wrap(bytes, 20, 4).getInt();
        return width > 0 && width <= 2048 && height > 0 && height <= 2048;
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        // El cliente envía una sola cadena corta: longitud (1 byte) + texto.
        if (message.length < 2 || message[0] < 0 || message[0] > 64 || message[0] != message.length - 1) return;
        String value = new String(message, 1, message.length - 1, StandardCharsets.UTF_8);
        if (channel.equals(REQUEST)) queue(player, value);
        else if (channel.equals(ACTION)) run(player, value);
    }

    private void queue(Player player, String sha256) {
        byte[] bytes = assets.get(sha256);
        if (bytes == null || !queued.computeIfAbsent(player.getUniqueId(), id -> new HashSet<>()).add(sha256)) return;
        int total = (bytes.length + CHUNK - 1) / CHUNK;
        Queue<Chunk> queue = pending.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>());
        for (int i = 0; i < total; i++) queue.add(new Chunk(sha256, i, total));
    }

    private void sendPending() {
        pending.forEach((id, queue) -> {
            Player player = Bukkit.getPlayer(id);
            if (player == null) return;
            for (int i = 0; i < CHUNKS_PER_TICK && !queue.isEmpty(); i++) {
                Chunk chunk = queue.poll();
                byte[] bytes = assets.get(chunk.sha256());
                if (bytes == null) continue;
                int start = chunk.index() * CHUNK;
                int length = Math.min(CHUNK, bytes.length - start);
                player.sendPluginMessage(plugin, ASSET, encode(chunk, bytes, start, length));
                if (chunk.index() == chunk.total() - 1) queued.get(id).remove(chunk.sha256());
            }
        });
    }

    private static byte[] encode(Chunk chunk, byte[] bytes, int start, int length) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] sha = chunk.sha256().getBytes(StandardCharsets.UTF_8);
        writeVarInt(out, sha.length);
        out.writeBytes(sha);
        writeVarInt(out, chunk.index());
        writeVarInt(out, chunk.total());
        writeVarInt(out, length);
        out.write(bytes, start, length);
        return out.toByteArray();
    }

    private static void writeVarInt(ByteArrayOutputStream out, int value) {
        while ((value & ~0x7F) != 0) {
            out.write((value & 0x7F) | 0x80);
            value >>>= 7;
        }
        out.write(value);
    }

    /** Solo se ejecutan las acciones escritas en config.yml, nunca texto enviado por el cliente. */
    private void run(Player player, String action) {
        if (!action.matches("[a-zA-Z0-9_-]+")) return;
        String command = plugin.getConfig().getString("acciones." + action + ".comando", "");
        if (command.isBlank()) return;
        String permission = plugin.getConfig().getString("acciones." + action + ".permiso", "");
        if (!permission.isBlank() && !player.hasPermission(permission)) {
            player.sendMessage("No tienes permiso para usar este botón.");
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastAction.getOrDefault(player.getUniqueId(), 0L) < 1000L) return;
        lastAction.put(player.getUniqueId(), now);
        player.performCommand(command);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        pending.remove(id);
        queued.remove(id);
        lastAction.remove(id);
    }
}
