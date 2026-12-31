package com.aetherium.control;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Catálogo filtrado en servidor. CONTROL consulta Economy; Economy conserva la autoridad económica. */
final class Shop implements PluginMessageListener, Listener {
    private static final String DATA = "aetherium:shop";
    private static final String REQUEST = "aetherium:shop_request";
    private static final String BUY = "aetherium:shop_buy";
    private static final int MAX_ITEMS = 60;

    private final AetheriumControlPlugin plugin;
    private final Map<UUID, Long> lastRequest = new LinkedHashMap<>();
    private final Map<UUID, Long> lastBuy = new LinkedHashMap<>();
    private final Map<UUID, String> viewing = new LinkedHashMap<>();
    private final Map<UUID, Integer> viewingPage = new LinkedHashMap<>();
    private final Map<UUID, String> viewingCategory = new LinkedHashMap<>();
    private final Map<UUID, String> viewingGroup = new LinkedHashMap<>();

    Shop(AetheriumControlPlugin plugin) {
        this.plugin = plugin;
    }

    void register() {
        var messenger = Bukkit.getMessenger();
        messenger.registerOutgoingPluginChannel(plugin, DATA);
        messenger.registerIncomingPluginChannel(plugin, REQUEST, this);
        messenger.registerIncomingPluginChannel(plugin, BUY, this);
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        String value = Wire.decode(message);
        if (value == null) return;
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (channel.equals(REQUEST)) {
            if (now - lastRequest.getOrDefault(id, 0L) < 350L) return;
            lastRequest.put(id, now);
            sendShop(player, value);
        } else if (channel.equals(BUY)) {
            if (now - lastBuy.getOrDefault(id, 0L) < 1000L) return;
            lastBuy.put(id, now);
            buy(player, value);
        }
    }

    private void buy(Player player, String order) {
        if (order.equals("reclamar")) {
            player.performCommand("tienda reclamar");
            return;
        }
        String[] parts = order.split("\\|");
        if (parts.length != 3 || !shops().containsKey(parts[0]) || !parts[1].matches("[A-Z0-9_]{1,64}")
                || !parts[2].matches("[0-9]{1,2}")) return;
        Material material = Material.matchMaterial(parts[1]);
        int quantity = Integer.parseInt(parts[2]);
        if (material == null || material.isAir() || quantity < 1 || quantity > material.getMaxStackSize()) return;
        player.performCommand("tienda comprar " + parts[0] + " " + parts[1] + " " + quantity);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && parts[0].equals(viewing.get(player.getUniqueId()))) {
                sendShop(player, currentRequest(player.getUniqueId()));
            }
        }, 20L);
    }

    private String currentRequest(UUID id) {
        return viewing.getOrDefault(id, "aetherium:vanilla") + "|"
                + viewingPage.getOrDefault(id, 0) + "|"
                + viewingCategory.getOrDefault(id, "TODO") + "|"
                + viewingGroup.getOrDefault(id, "");
    }

    private Map<String, String> shops() {
        Map<String, String> result = new LinkedHashMap<>();
        for (Map<?, ?> entry : plugin.getConfig().getMapList("tiendas")) {
            Object id = entry.get("id");
            Object name = entry.get("nombre");
            if (id == null || !id.toString().matches("[a-z0-9_.:-]{2,96}")) continue;
            result.put(id.toString(), name == null ? id.toString() : name.toString());
        }
        Plugin economy = Bukkit.getPluginManager().getPlugin("AetheriumEconomy");
        if (economy != null && economy.isEnabled()) {
            result.putIfAbsent("aetherium:vanilla", "Tienda general");
            try {
                Class<?> api = Class.forName("com.aetherium.economy.shop.NpcMarketApi", true,
                        economy.getClass().getClassLoader());
                RegisteredServiceProvider<?> registration = Bukkit.getServicesManager().getRegistration(api);
                if (registration != null) {
                    Object market = registration.getProvider();
                    @SuppressWarnings("unchecked")
                    List<Object> marketShops = (List<Object>) api.getMethod("shops").invoke(market);
                    for (Object info : marketShops) {
                        String shopId = (String) info.getClass().getMethod("shopId").invoke(info);
                        if (!shopId.startsWith("player:")) continue;
                        UUID seller = (UUID) info.getClass().getMethod("sellerAccount").invoke(info);
                        String owner = Bukkit.getOfflinePlayer(seller).getName();
                        if (owner == null || owner.isBlank()) owner = seller.toString().substring(0, 8);
                        result.put(shopId, "Mercado de " + owner);
                    }
                }
            } catch (ReflectiveOperationException | RuntimeException ex) {
                plugin.getLogger().warning("No se pudieron listar los mercados de jugadores: " + ex.getMessage());
            }
        }
        return result;
    }

    private void sendShop(Player player, String wanted) {
        String[] request = (wanted == null ? "" : wanted).split("\\|", -1);
        String requestedShop = request.length > 0 ? request[0] : "";
        int requestedPage = 0;
        if (request.length > 1) {
            try { requestedPage = Math.max(0, Math.min(10_000, Integer.parseInt(request[1]))); }
            catch (NumberFormatException ignored) { requestedPage = 0; }
        }
        String category = request.length > 2 ? request[2].toUpperCase(java.util.Locale.ROOT) : "TODO";
        String group = request.length > 3 ? request[3].toUpperCase(java.util.Locale.ROOT) : "";
        if (!List.of("TODO", "BLOQUES", "DECORACION", "COMIDA", "ARMADURA", "HERRAMIENTAS",
                "COMBATE", "REDSTONE", "TRANSPORTE").contains(category)) category = "TODO";
        if (!List.of("", "MADERA", "PIEDRA", "BAMBU", "METALES", "OTROS").contains(group)) group = "";

        final int page = requestedPage;
        final String selectedCategory = category;
        final String selectedGroup = group;
        boolean playersOnly = requestedShop.equals("aetherium:players") || requestedShop.startsWith("player:");
        Map<String, String> shopList = shops();
        if (playersOnly) shopList.entrySet().removeIf(entry -> !entry.getKey().startsWith("player:"));
        if (shopList.isEmpty()) {
            reply(player, shopList, "", 0, 1, new JsonArray(), new JsonArray(), category, group,
                    playersOnly ? "Todavía no hay mercados de jugadores publicados." : "El servidor no tiene tiendas configuradas.");
            return;
        }
        String shop = shopList.containsKey(requestedShop) ? requestedShop : shopList.keySet().iterator().next();
        UUID uuid = player.getUniqueId();
        viewing.put(uuid, shop);
        viewingPage.put(uuid, page);
        viewingCategory.put(uuid, category);
        viewingGroup.put(uuid, group);

        Plugin economy = Bukkit.getPluginManager().getPlugin("AetheriumEconomy");
        if (economy == null || !economy.isEnabled()) {
            reply(player, shopList, shop, 0, 1, new JsonArray(), new JsonArray(), category, group,
                    "AetheriumEconomy no está instalado.");
            return;
        }
        try {
            Class<?> api = Class.forName("com.aetherium.economy.shop.NpcMarketApi", true,
                    economy.getClass().getClassLoader());
            RegisteredServiceProvider<?> registration = Bukkit.getServicesManager().getRegistration(api);
            if (registration == null) {
                reply(player, shopList, shop, 0, 1, new JsonArray(), new JsonArray(), category, group,
                        "Esta versión de Economy no tiene mercados.");
                return;
            }
            Object market = registration.getProvider();
            Method stockSnapshot = api.getMethod("stockSnapshot", String.class);
            Method quote = api.getMethod("quote", String.class, String.class, long.class);
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                JsonArray items = new JsonArray();
                JsonArray groups = new JsonArray();
                String message = "";
                int pages = 1;
                int safePage = 0;
                try {
                    Map<?, ?> stock = (Map<?, ?>) stockSnapshot.invoke(market, shop);
                    List<String> allMaterials = new ArrayList<>();
                    stock.keySet().forEach(key -> allMaterials.add(key.toString()));
                    allMaterials.sort(Comparator.naturalOrder());

                    Map<String, GroupSummary> groupSummary = new LinkedHashMap<>();
                    for (String materialName : allMaterials) {
                        Material material = Material.matchMaterial(materialName);
                        if (material == null || material.isAir()) continue;
                        String groupId = materialGroup(material);
                        GroupSummary summary = groupSummary.computeIfAbsent(groupId,
                                ignored -> new GroupSummary(groupName(groupId), material.name()));
                        summary.count++;
                    }
                    groupSummary.forEach((id, summary) -> {
                        JsonObject entry = new JsonObject();
                        entry.addProperty("id", id);
                        entry.addProperty("name", summary.name);
                        entry.addProperty("icon", summary.icon);
                        entry.addProperty("count", summary.count);
                        groups.add(entry);
                    });

                    List<String> filtered = new ArrayList<>();
                    if (!selectedCategory.equals("TODO") || !selectedGroup.isBlank()) {
                        for (String materialName : allMaterials) {
                            Material material = Material.matchMaterial(materialName);
                            if (material == null || material.isAir()) continue;
                            if (!selectedCategory.equals("TODO") && !categoryMatches(material, selectedCategory)) continue;
                            if (selectedCategory.equals("TODO") && !selectedGroup.isBlank()
                                    && !materialGroup(material).equals(selectedGroup)) continue;
                            filtered.add(materialName);
                        }
                    }

                    pages = Math.max(1, (filtered.size() + MAX_ITEMS - 1) / MAX_ITEMS);
                    safePage = Math.min(page, pages - 1);
                    int start = safePage * MAX_ITEMS;
                    int end = Math.min(filtered.size(), start + MAX_ITEMS);
                    for (int i = start; i < end; i++) {
                        String material = filtered.get(i);
                        long available = ((Number) stock.get(material)).longValue();
                        long price = 0L;
                        if (available > 0) {
                            Object result = quote.invoke(market, shop, material, 1L);
                            price = ((Number) result.getClass().getMethod("unitPriceAc").invoke(result)).longValue();
                        }
                        JsonObject item = new JsonObject();
                        item.addProperty("item", material);
                        item.addProperty("price", price);
                        item.addProperty("stock", available);
                        items.add(item);
                    }
                    if (selectedCategory.equals("TODO") && selectedGroup.isBlank()) {
                        message = "Elige un grupo de materiales para ver sus productos.";
                    } else if (filtered.isEmpty()) {
                        message = "No hay artículos en esta categoría.";
                    }
                } catch (ReflectiveOperationException | RuntimeException exception) {
                    plugin.getLogger().warning("No se pudo leer la tienda " + shop + ": "
                            + (exception.getCause() == null ? exception : exception.getCause()).getMessage());
                    message = "No se pudo leer la tienda.";
                }
                String responseMessage = message;
                int resultPage = safePage;
                int resultPages = pages;
                if (!plugin.isEnabled()) return;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        viewingPage.put(player.getUniqueId(), resultPage);
                        reply(player, shopList, shop, resultPage, resultPages, items, groups,
                                selectedCategory, selectedGroup, responseMessage);
                    }
                });
            });
        } catch (ReflectiveOperationException exception) {
            reply(player, shopList, shop, 0, 1, new JsonArray(), new JsonArray(), category, group,
                    "Esta versión de Economy no tiene mercados.");
        }
    }

    private static final class GroupSummary {
        final String name;
        final String icon;
        int count;
        GroupSummary(String name, String icon) {
            this.name = name;
            this.icon = icon;
        }
    }

    private String materialGroup(Material material) {
        String name = material.name();
        if (name.contains("BAMBOO")) return "BAMBU";
        if (name.contains("WOOD") || name.contains("PLANK") || name.contains("LOG")
                || name.contains("STEM") || name.contains("HYPHAE") || name.contains("CHEST")
                || name.contains("BOAT") || name.contains("SIGN") || name.contains("DOOR")
                || name.contains("FENCE") || name.contains("TRAPDOOR") || name.contains("BUTTON")
                || name.contains("PRESSURE_PLATE") || name.contains("HANGING_SIGN")) return "MADERA";
        if (name.contains("STONE") || name.contains("DEEPSLATE") || name.contains("COBBLE")
                || name.contains("GRANITE") || name.contains("DIORITE") || name.contains("ANDESITE")
                || name.contains("TUFF") || name.contains("CALCITE") || name.contains("BLACKSTONE")
                || name.contains("BASALT") || name.contains("BRICK") || name.contains("SANDSTONE")) return "PIEDRA";
        if (name.contains("IRON") || name.contains("GOLD") || name.contains("COPPER")
                || name.contains("NETHERITE") || name.contains("DIAMOND") || name.contains("EMERALD")
                || name.contains("LAPIS") || name.contains("REDSTONE") || name.contains("QUARTZ")) return "METALES";
        return "OTROS";
    }

    private String groupName(String id) {
        return switch (id) {
            case "MADERA" -> "Madera";
            case "PIEDRA" -> "Piedra";
            case "BAMBU" -> "Bambú";
            case "METALES" -> "Metales";
            default -> "Otros";
        };
    }

    private boolean categoryMatches(Material material, String category) {
        String name = material.name();
        return switch (category) {
            case "COMIDA" -> material.isEdible();
            case "ARMADURA" -> containsAny(name, "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS", "ELYTRA", "TURTLE_HELMET");
            case "HERRAMIENTAS" -> containsAny(name, "PICKAXE", "AXE", "SHOVEL", "HOE", "SHEARS", "FISHING_ROD", "FLINT_AND_STEEL", "BRUSH");
            case "COMBATE" -> containsAny(name, "SWORD", "BOW", "CROSSBOW", "TRIDENT", "MACE", "ARROW", "SHIELD");
            case "REDSTONE" -> containsAny(name, "REDSTONE", "REPEATER", "COMPARATOR", "OBSERVER", "PISTON",
                    "LEVER", "BUTTON", "PRESSURE_PLATE", "HOPPER", "DISPENSER", "DROPPER", "TARGET", "TRIPWIRE", "DAYLIGHT_DETECTOR");
            case "TRANSPORTE" -> containsAny(name, "BOAT", "MINECART", "RAIL", "SADDLE", "ELYTRA", "HORSE_ARMOR");
            case "DECORACION" -> material.isBlock() && containsAny(name, "FLOWER", "TULIP", "ORCHID", "ALLIUM",
                    "AZALEA", "BANNER", "CARPET", "CANDLE", "PAINTING", "POT", "HEAD", "SKULL", "LANTERN",
                    "TORCH", "BED", "GLASS_PANE", "SIGN", "CORAL", "LEAVES", "SAPLING", "VINE", "FAN");
            case "BLOQUES" -> material.isBlock() && !categoryMatches(material, "DECORACION")
                    && !categoryMatches(material, "REDSTONE");
            default -> false;
        };
    }

    private boolean containsAny(String value, String... fragments) {
        for (String fragment : fragments) if (value.contains(fragment)) return true;
        return false;
    }

    private void reply(Player player, Map<String, String> shops, String shop, int page, int pages,
                       JsonArray items, JsonArray groups, String category, String group, String message) {
        if (!player.isOnline()) return;
        JsonObject json = new JsonObject();
        JsonArray list = new JsonArray();
        shops.forEach((id, name) -> {
            JsonObject entry = new JsonObject();
            entry.addProperty("id", id);
            entry.addProperty("name", name);
            list.add(entry);
        });
        json.add("shops", list);
        json.addProperty("shop", shop);
        json.addProperty("page", page);
        json.addProperty("pages", pages);
        json.addProperty("category", category);
        json.addProperty("group", group);
        json.add("groups", groups);
        json.add("items", items);
        json.addProperty("message", message);
        player.sendPluginMessage(plugin, DATA, Wire.encode(json.toString()));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        lastRequest.remove(id);
        lastBuy.remove(id);
        viewing.remove(id);
        viewingPage.remove(id);
        viewingCategory.remove(id);
        viewingGroup.remove(id);
    }
}
