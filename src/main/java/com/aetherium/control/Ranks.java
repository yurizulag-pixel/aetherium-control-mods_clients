package com.aetherium.control;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.UUID;

/** Ventajas escritas en config.yml y rango actual según AETHERIUM-CHARACTERS. */
final class Ranks {
    private static final String[] IDS = {
            "F", "E", "D", "C", "B", "A", "S", "SS", "SSS", "SSS_PLUS", "LEGENDARIO", "MITICO"
    };
    private static final String PROVIDER = "com.aetherium.characters.api.AdventurerRankProvider";

    private Ranks() {}

    static JsonObject benefits(FileConfiguration config) {
        JsonObject result = new JsonObject();
        for (String id : IDS) {
            JsonArray lines = new JsonArray();
            config.getStringList("rangos." + id).forEach(lines::add);
            result.add(id, lines);
        }
        return result;
    }

    /** Vacío si CHARACTERS no está instalado. Se consulta por el servicio, sin depender de su JAR. */
    static String of(Player player) {
        for (Class<?> service : Bukkit.getServicesManager().getKnownServices()) {
            if (!service.getName().equals(PROVIDER)) continue;
            RegisteredServiceProvider<?> registration = Bukkit.getServicesManager().getRegistration(service);
            if (registration == null) continue;
            try {
                Object rank = service.getMethod("rankOf", UUID.class)
                        .invoke(registration.getProvider(), player.getUniqueId());
                return rank == null ? "" : rank.toString();
            } catch (ReflectiveOperationException exception) {
                return "";
            }
        }
        return "";
    }
}
