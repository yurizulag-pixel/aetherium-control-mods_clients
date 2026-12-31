package com.aetherium.control;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Interfaces propias definidas en interfaces.yml. */
final class Screens {
    private static final Set<String> TYPES = Set.of("cuadro", "imagen", "texto", "boton");

    private final AetheriumControlPlugin plugin;
    private YamlConfiguration config = new YamlConfiguration();

    Screens(AetheriumControlPlugin plugin) {
        this.plugin = plugin;
    }

    /** La sección "screens" del manifiesto. */
    JsonObject load() {
        File file = new File(plugin.getDataFolder(), "interfaces.yml");
        if (!file.exists()) plugin.saveResource("interfaces.yml", false);
        config = YamlConfiguration.loadConfiguration(file);
        JsonObject result = new JsonObject();
        ConfigurationSection all = config.getConfigurationSection("interfaces");
        if (all == null) return result;
        for (String id : all.getKeys(false)) {
            ConfigurationSection screen = all.getConfigurationSection(id);
            if (screen == null || !id.matches("[a-z0-9_]{1,32}") || result.size() >= 16) {
                plugin.problem("interfaces.yml: se ignora \"" + id + "\".");
                continue;
            }
            JsonObject json = new JsonObject();
            for (String field : List.of("titulo", "fondo", "icono", "descripcion")) {
                json.addProperty(field, screen.getString(field, ""));
            }
            json.addProperty("menu", screen.getBoolean("menu", false));
            List<Map<?, ?>> elements = new ArrayList<>();
            for (Map<?, ?> element : screen.getMapList("elementos")) {
                if (TYPES.contains(String.valueOf(element.get("tipo"))) && numbers(element) && elements.size() < 40) {
                    elements.add(element);
                } else {
                    plugin.problem("interfaces.yml: elemento no válido en \"" + id + "\": " + element);
                }
            }
            json.add("elementos", new Gson().toJsonTree(elements));
            result.add(id, json);
        }
        return result;
    }

    boolean exists(String id) {
        return config.getConfigurationSection("interfaces." + id) != null;
    }

    /** Un número mal escrito haría que el cliente rechazara todo el manifiesto. */
    private static boolean numbers(Map<?, ?> element) {
        for (String key : List.of("x", "y", "ancho", "alto")) {
            Object value = element.get(key);
            if (value != null && !(value instanceof Number)) return false;
        }
        return true;
    }
}
