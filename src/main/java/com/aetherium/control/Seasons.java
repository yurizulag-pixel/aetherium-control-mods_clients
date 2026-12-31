package com.aetherium.control;

import com.google.gson.JsonObject;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.List;

/** Temporada que corresponde enviar, según temporadas.yml. */
final class Seasons {
    private static final List<String> FIELDS = List.of("tema", "borde", "adorno", "fondo", "flecha", "estela");

    private final AetheriumControlPlugin plugin;
    private YamlConfiguration config = new YamlConfiguration();

    Seasons(AetheriumControlPlugin plugin) {
        this.plugin = plugin;
    }

    void load() {
        File file = new File(plugin.getDataFolder(), "temporadas.yml");
        if (!file.exists()) plugin.saveResource("temporadas.yml", false);
        config = YamlConfiguration.loadConfiguration(file);
        String wanted = config.getString("activa", "ninguna");
        if (!wanted.equals("ninguna") && !wanted.equals("auto") && section(wanted) == null) {
            plugin.problem("temporadas.yml: no existe la temporada \"" + wanted + "\".");
        }
    }

    /** La sección "season" del manifiesto, o null si hoy no hay temporada. */
    JsonObject current() {
        String id = activeId();
        ConfigurationSection season = section(id);
        if (season == null) return null;
        JsonObject json = new JsonObject();
        json.addProperty("id", id);
        json.addProperty("nombre", limit(season.getString("nombre", id)));
        for (String field : FIELDS) {
            String value = season.getString(field, "");
            if (!value.isBlank()) json.addProperty(field, limit(value));
        }
        return json;
    }

    String activeId() {
        String wanted = config.getString("activa", "ninguna");
        if (!wanted.equals("auto")) return section(wanted) == null ? "" : wanted;
        ConfigurationSection all = config.getConfigurationSection("temporadas");
        if (all == null) return "";
        MonthDay today = MonthDay.from(LocalDate.now(zone()));
        for (String id : all.getKeys(false)) {
            ConfigurationSection season = section(id);
            if (season != null && contains(season.getString("desde", ""), season.getString("hasta", ""), today)) return id;
        }
        return "";
    }

    /** Fechas "MM-dd" incluidas; un rango puede cruzar el año (12-01 a 01-06). */
    private static boolean contains(String from, String to, MonthDay today) {
        try {
            MonthDay start = MonthDay.parse("--" + from);
            MonthDay end = MonthDay.parse("--" + to);
            if (!start.isAfter(end)) return !today.isBefore(start) && !today.isAfter(end);
            return !today.isBefore(start) || !today.isAfter(end);
        } catch (DateTimeException exception) {
            return false;
        }
    }

    private ZoneId zone() {
        try {
            return ZoneId.of(config.getString("zona", ""));
        } catch (DateTimeException exception) {
            return ZoneId.systemDefault();
        }
    }

    private ConfigurationSection section(String id) {
        return id.isBlank() ? null : config.getConfigurationSection("temporadas." + id);
    }

    private static String limit(String value) {
        return value.length() <= 80 ? value : value.substring(0, 80);
    }
}
