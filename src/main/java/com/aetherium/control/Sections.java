package com.aetherium.control;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Botones de cada sección del menú; solo se muestran los que el jugador puede usar. */
final class Sections {
    static final String PREFIX = "sec_";
    private static final String[] IDS = {
            "profile", "inventory", "races", "classes", "skills", "missions", "clans", "forge", "bestiary",
            "mounts", "shop", "auction", "market", "npc", "worlds", "divinities"
    };

    private Sections() {}

    static JsonObject forPlayer(FileConfiguration config, Player player) {
        JsonObject result = new JsonObject();
        for (String id : IDS) {
            List<Map<?, ?>> entries = entries(config, id);
            JsonArray buttons = new JsonArray();
            for (int i = 0; i < entries.size() && i < 6; i++) {
                Object name = entries.get(i).get("nombre");
                Object command = entries.get(i).get("comando");
                if (name == null || command == null) continue;
                // Si el plugin no está instalado, su comando no existe y el botón no aparece.
                var registered = Bukkit.getCommandMap().getCommand(command.toString().split(" ")[0]);
                if (registered == null || !registered.testPermissionSilent(player)) continue;
                JsonObject button = new JsonObject();
                button.addProperty("name", name.toString());
                button.addProperty("action", PREFIX + id + "_" + i);
                buttons.add(button);
            }
            if (!buttons.isEmpty()) result.add(id, buttons);
        }
        return result;
    }

    private static List<Map<?, ?>> entries(FileConfiguration config, String id) {
        List<Map<?, ?>> configured = config.getMapList("secciones." + id);
        if (!configured.isEmpty() || !id.equals("market")) return configured;
        // Las instalaciones con un config.yml anterior también reciben las acciones del Mercado.
        List<Map<?, ?>> defaults = new ArrayList<>();
        defaults.add(Map.of("nombre", "Ver ofertas", "comando", "mercado ver"));
        defaults.add(Map.of("nombre", "Mis ofertas", "comando", "mercado mis"));
        defaults.add(Map.of("nombre", "Reclamar objetos", "comando", "mercado reclamar"));
        return defaults;
    }

    /** Comando configurado para una acción "sec_<sección>_<posición>", o vacío. */
    static String command(FileConfiguration config, String action) {
        int separator = action.lastIndexOf('_');
        if (separator <= PREFIX.length()) return "";
        List<Map<?, ?>> entries = entries(config, action.substring(PREFIX.length(), separator));
        try {
            int index = Integer.parseInt(action.substring(separator + 1));
            if (index < 0 || index >= entries.size()) return "";
            Object command = entries.get(index).get("comando");
            return command == null ? "" : command.toString();
        } catch (NumberFormatException exception) {
            return "";
        }
    }
}
