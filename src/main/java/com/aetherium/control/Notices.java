package com.aetherium.control;

import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Avisos en pantalla. Se envían desde el comando o al detectar una subida. */
final class Notices {
    static final String CHANNEL = "aetherium:notice";

    private final AetheriumControlPlugin plugin;
    private final Map<UUID, Integer> levels = new HashMap<>();

    Notices(AetheriumControlPlugin plugin) {
        this.plugin = plugin;
    }

    void send(Player player, String title, String text, String image) {
        JsonObject json = new JsonObject();
        json.addProperty("title", limit(title, 60));
        json.addProperty("text", limit(text, 200));
        if (!image.isBlank()) json.addProperty("image", image);
        player.sendPluginMessage(plugin, CHANNEL, Wire.encode(json.toString()));
    }

    /** Compara el nivel de clase de CHARACTERS con el de la revisión anterior. */
    void checkLevel(Player player) {
        if (!plugin.getConfig().getBoolean("avisos.nivel_de_clase", true)) return;
        Plugin characters = Bukkit.getPluginManager().getPlugin("AETHERIUM-CHARACTERS");
        if (characters == null || !characters.isEnabled()) return;
        try {
            Object value = characters.getClass().getMethod("characterLevel", UUID.class)
                    .invoke(characters, player.getUniqueId());
            if (!(value instanceof Integer level)) return;
            Integer before = levels.put(player.getUniqueId(), level);
            if (before != null && level > before) {
                send(player, "¡Subiste de nivel!", "Tu clase ha llegado al nivel " + level + ".", "");
            }
        } catch (ReflectiveOperationException ignored) {
            // CHARACTERS anterior a 0.6: no tiene niveles de clase.
        }
    }

    void forget(UUID player) {
        levels.remove(player);
    }

    private static String limit(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }
}
