package com.aetherium.control;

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

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class AetheriumControlPlugin extends JavaPlugin implements Listener {
    public static final String CHANNEL = "aetherium:control";
    private static final int MAX_MANIFEST_BYTES = 30_000;
    private volatile byte[] manifestPayload;
    private ControlContent content;
    private final Notices notices = new Notices(this);
    private final Seasons seasons = new Seasons(this);
    private String sentSeason = "";
    private final Screens screens = new Screens(this);
    /** Problemas de la última carga, para contárselos a quien ejecuta /aetheriumcontrol reload. */
    private final java.util.List<String> problems = new java.util.ArrayList<>();

    void problem(String message) {
        getLogger().warning(message);
        problems.add(message);
    }
    private static final String OPEN_CHANNEL = "aetherium:open_screen";
    private final Map<UUID, String> sentRanks = new HashMap<>();

    @Override
    public void onEnable() {
        if (!new File(getDataFolder(), "manifest.json").exists()) saveResource("manifest.json", false);
        saveDefaultConfig();
        content = new ControlContent(this);
        content.register();
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        Bukkit.getPluginManager().registerEvents(this, this);
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, Notices.CHANNEL);
        new Shop(this).register();
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, OPEN_CHANNEL);
        if (!reloadManifest()) {
            getLogger().severe("Manifiesto inválido. CONTROL no enviará configuraciones hasta corregir plugins/AETHERIUM-Control/manifest.json.");
        }
        // Cada 5 s: avisos de subida y manifiesto nuevo a quien haya cambiado de rango.
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            // Con "activa: auto" la temporada puede empezar o terminar sin recargar.
            if (manifestPayload != null && !sentSeason.equals(seasons.activeId()) && reloadManifest()) {
                Bukkit.getOnlinePlayers().forEach(this::sendManifest);
            }
            for (Player player : Bukkit.getOnlinePlayers()) {
                notices.checkLevel(player);
                String last = sentRanks.get(player.getUniqueId());
                String rank = Ranks.of(player);
                if (last != null && !last.equals(rank)) {
                    sendManifest(player);
                    if (!rank.isEmpty() && getConfig().getBoolean("avisos.rango", true)) {
                        notices.send(player, "Nuevo rango", "Tu rango de aventurero ahora es "
                                + rank.replace("SSS_PLUS", "SSS+") + ".", "");
                    }
                }
            }
        }, 100L, 100L);
        getLogger().info("AETHERIUM CONTROL habilitado. Canal: " + CHANNEL);
    }

    @Override
    public void onDisable() {
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(this, CHANNEL);
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(this, Notices.CHANNEL);
        content.unregister();
        Bukkit.getMessenger().unregisterOutgoingPluginChannel(this, OPEN_CHANNEL);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (player.isOnline() && manifestPayload != null) sendManifest(player);
        }, 40L);
    }

    @EventHandler
    public void onQuit(org.bukkit.event.player.PlayerQuitEvent event) {
        sentRanks.remove(event.getPlayer().getUniqueId());
        notices.forget(event.getPlayer().getUniqueId());
    }

    /** /aetheriumcontrol aviso <jugador|todos> <título> | <texto> | [imagen, p. ej. fondo:evento] */
    private void announce(CommandSender sender, String[] args) {
        String[] parts = String.join(" ", Arrays.copyOfRange(args, 2, args.length)).split("\\|", 3);
        if (parts.length < 2) {
            sender.sendMessage("Uso: /aetheriumcontrol aviso <jugador|todos> <título> | <texto> | [imagen]");
            return;
        }
        java.util.List<Player> targets = new java.util.ArrayList<>();
        if (args[1].equalsIgnoreCase("todos")) targets.addAll(Bukkit.getOnlinePlayers());
        else if (Bukkit.getPlayerExact(args[1]) != null) targets.add(Bukkit.getPlayerExact(args[1]));
        for (Player target : targets) {
            notices.send(target, parts[0].trim(), parts[1].trim(), parts.length > 2 ? parts[2].trim() : "");
        }
        sender.sendMessage("Aviso enviado a " + targets.size() + " jugadores.");
    }

    /** /aetheriumcontrol abrir <jugador|todos> <interfaz> */
    private void open(CommandSender sender, String who, String id) {
        if (!screens.exists(id)) {
            sender.sendMessage("No existe la interfaz \"" + id + "\" en interfaces.yml.");
            return;
        }
        java.util.List<Player> targets = new java.util.ArrayList<>();
        if (who.equalsIgnoreCase("todos")) targets.addAll(Bukkit.getOnlinePlayers());
        else if (Bukkit.getPlayerExact(who) != null) targets.add(Bukkit.getPlayerExact(who));
        targets.forEach(target -> target.sendPluginMessage(this, OPEN_CHANNEL, encodeMinecraftString(id)));
        sender.sendMessage("Interfaz enviada a " + targets.size() + " jugadores.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("aetherium.control.admin")) {
            sender.sendMessage("No tienes permiso para administrar AETHERIUM CONTROL.");
            return true;
        }
        if (args.length >= 3 && args[0].equalsIgnoreCase("aviso")) {
            announce(sender, args);
            return true;
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("abrir")) {
            open(sender, args[1], args[2]);
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            boolean ok = reloadManifest();
            problems.forEach(problem -> sender.sendMessage("[!] " + problem));
            if (!ok) {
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
            sender.sendMessage("AETHERIUM CONTROL: " + (manifestPayload == null ? "sin manifiesto válido" : manifestPayload.length + " bytes listos para distribuir")
                    + ". Temporada: " + (seasons.activeId().isEmpty() ? "ninguna" : seasons.activeId()) + ".");
            return true;
        }
        sender.sendMessage("Uso: /aetheriumcontrol <reload|status|aviso|abrir>");
        return true;
    }

    private boolean reloadManifest() {
        Path path = getDataFolder().toPath().resolve("manifest.json");
        problems.clear();
        try {
            reloadConfig();
            byte[] bytes = Files.readAllBytes(path);
            if (bytes.length == 0 || bytes.length > MAX_MANIFEST_BYTES) {
                problem("manifest.json vacío o supera el límite de " + MAX_MANIFEST_BYTES + " bytes.");
                return false;
            }
            JsonObject json = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
            if (!json.has("schema") || !"aetherium:client_manifest".equals(json.get("schema").getAsString())
                    || !json.has("schemaVersion") || json.get("schemaVersion").getAsInt() != 1
                    || !json.has("revision")) {
                problem("manifest.json no cumple el esquema aetherium:client_manifest v1.");
                return false;
            }
            json.add("assets", content.scanAssets());
            json.add("ranks", Ranks.benefits(getConfig()));
            json.add("screens", screens.load());
            seasons.load();
            sentSeason = seasons.activeId();
            JsonObject season = seasons.current();
            if (season == null) json.remove("season");
            else json.add("season", season);
            bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_MANIFEST_BYTES) {
                problem("El manifiesto con las imágenes supera " + MAX_MANIFEST_BYTES + " bytes.");
                return false;
            }
            manifestPayload = bytes;
            getLogger().info("Manifiesto cargado: revisión " + json.get("revision").getAsLong() + " (" + bytes.length + " bytes).");
            return true;
        } catch (IOException | RuntimeException exception) {
            problem("No se pudo cargar manifest.json: " + exception.getMessage());
            return false;
        }
    }

    private void sendManifest(Player player) {
        byte[] json = manifestPayload;
        if (json == null || !player.isOnline()) return;
        JsonObject personal = JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        String rank = Ranks.of(player);
        sentRanks.put(player.getUniqueId(), rank);
        if (!rank.isEmpty()) personal.addProperty("playerRank", rank);
        personal.add("sections", Sections.forPlayer(getConfig(), player));
        byte[] encoded = encodeMinecraftString(personal.toString());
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
