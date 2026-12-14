package christmascalendar;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;

public final class ChristmasCalendar extends JavaPlugin implements Listener, TabExecutor {

    private static final int LAST_DAY = 25;

    private ZoneId zone;
    private String headTexture;
    private File giftsFile, claimsFile;
    private YamlConfiguration gifts, claims;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            zone = ZoneId.of(getConfig().getString("timezone", "GMT+2"));
        } catch (DateTimeException e) {
            getLogger().warning("Invalid timezone in config.yml, using GMT+2");
            zone = ZoneId.of("GMT+2");
        }
        headTexture = getConfig().getString("gift-head-texture", "");

        giftsFile = new File(getDataFolder(), "gifts.yml");
        claimsFile = new File(getDataFolder(), "claims.yml");
        gifts = YamlConfiguration.loadConfiguration(giftsFile);
        claims = YamlConfiguration.loadConfiguration(claimsFile);

        getCommand("christmas").setExecutor(this);
        getCommand("christmas").setTabCompleter(this);
        getServer().getPluginManager().registerEvents(this, this);
    }

    /** Today's calendar day (1-25), or 0 when the calendar is closed. */
    private int today() {
        LocalDate d = LocalDate.now(zone);
        return d.getMonth() == Month.DECEMBER && d.getDayOfMonth() <= LAST_DAY ? d.getDayOfMonth() : 0;
    }

    // ---------- commands ----------

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }
        if (args.length == 0 || !args[0].equalsIgnoreCase("calendar")) {
            player.sendMessage(Component.text("Usage: /christmas calendar", NamedTextColor.RED));
            return true;
        }
        if (args.length == 1) {
            if (today() == 0) {
                player.sendMessage(Component.text("The Christmas calendar is closed. It opens on December 1st!", NamedTextColor.RED));
                return true;
            }
            player.openInventory(new CalendarHolder(player).getInventory());
            return true;
        }
        String sub = args[1].toLowerCase();
        if (!List.of("set", "get", "reset").contains(sub)) {
            player.sendMessage(Component.text("Usage: /christmas calendar", NamedTextColor.RED));
            return true;
        }
        if (!player.hasPermission("christmascalendar.admin")) {
            player.sendMessage(Component.text("You don't have permission to do that.", NamedTextColor.RED));
            return true;
        }

        if (sub.equals("reset")) {
            if (args.length == 2) {
                for (String key : claims.getKeys(false)) claims.set(key, null);
                save(claims, claimsFile);
                player.sendMessage(Component.text("Reset the calendar for all players.", NamedTextColor.GREEN));
            } else {
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
                if (target == null) {
                    player.sendMessage(Component.text("Unknown player: " + args[2], NamedTextColor.RED));
                    return true;
                }
                claims.set(target.getUniqueId().toString(), null);
                save(claims, claimsFile);
                player.sendMessage(Component.text("Reset the calendar for " + args[2] + ".", NamedTextColor.GREEN));
            }
            return true;
        }

        int day;
        try {
            day = args.length == 3 ? Integer.parseInt(args[2]) : -1;
        } catch (NumberFormatException e) {
            day = -1;
        }
        if (day < 1 || day > LAST_DAY) {
            player.sendMessage(Component.text("Usage: /christmas calendar " + sub + " <1-25>", NamedTextColor.RED));
            return true;
        }
        if (sub.equals("set")) {
            player.openInventory(new EditHolder(day).getInventory());
        } else {
            List<ItemStack> list = giftsFor(day);
            if (list.isEmpty()) {
                player.sendMessage(Component.text("Day " + day + " has no gift.", NamedTextColor.YELLOW));
            } else {
                giveGifts(player, list);
                player.sendMessage(Component.text("Gave you the gift for day " + day + ".", NamedTextColor.GREEN));
            }
        }
        return true;
    }

    private void giveGifts(Player player, List<ItemStack> list) {
        for (ItemStack gift : list) {
            // Items that don't fit are dropped at the player's feet instead of being lost.
            player.getInventory().addItem(gift.clone()).values()
                    .forEach(left -> player.getWorld().dropItemNaturally(player.getLocation(), left));
        }
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command cmd, @NotNull String label, String[] args) {
        if (args.length == 1) return List.of("calendar");
        if (args.length == 2 && sender.hasPermission("christmascalendar.admin")) return List.of("set", "get", "reset");
        if (args.length == 3 && args[1].equalsIgnoreCase("reset")) {
            return Bukkit.getOnlinePlayers().stream().map(Player::getName).toList();
        }
        if (args.length == 3 && (args[1].equalsIgnoreCase("set") || args[1].equalsIgnoreCase("get"))) {
            List<String> days = new ArrayList<>();
            for (int i = 1; i <= LAST_DAY; i++) days.add(String.valueOf(i));
            return days;
        }
        return List.of();
    }

    // ---------- data ----------

    @SuppressWarnings("unchecked")
    private List<ItemStack> giftsFor(int day) {
        List<ItemStack> list = (List<ItemStack>) gifts.getList("days." + day, new ArrayList<>());
        return list == null ? new ArrayList<>() : list;
    }

    private boolean hasClaimed(UUID uuid, int day) {
        return claims.getIntegerList(uuid.toString()).contains(day);
    }

    private void save(YamlConfiguration yaml, File file) {
        try {
            yaml.save(file);
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Could not save " + file.getName(), e);
        }
    }

    // ---------- items ----------

    private static ItemStack named(ItemStack item, String name, NamedTextColor color) {
        item.editMeta(meta -> meta.displayName(Component.text(name, color).decoration(TextDecoration.ITALIC, false)));
        return item;
    }

    private ItemStack giftHead() {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (!headTexture.isEmpty()) {
            head.editMeta(SkullMeta.class, meta -> {
                PlayerProfile profile = Bukkit.createProfile(UUID.nameUUIDFromBytes(headTexture.getBytes(StandardCharsets.UTF_8)));
                profile.setProperty(new ProfileProperty("textures", headTexture));
                meta.setPlayerProfile(profile);
            });
        }
        return head;
    }

    /** Calendar slot for a day: days fill rows 2-5, columns 2-8 of a 6-row chest. */
    private static int slotOf(int day) {
        int i = day - 1;
        return (i / 7 + 1) * 9 + (i % 7 + 1);
    }

    private static int dayAt(int slot) {
        int row = slot / 9, col = slot % 9;
        if (row < 1 || row > 4 || col < 1 || col > 7) return 0;
        int day = (row - 1) * 7 + col;
        return day <= LAST_DAY ? day : 0;
    }

    // ---------- calendar GUI ----------

    private final class CalendarHolder implements InventoryHolder {
        private final Inventory inv;

        CalendarHolder(Player player) {
            inv = Bukkit.createInventory(this, 54, Component.text("Christmas Calendar"));
            for (int slot = 0; slot < 54; slot++) {
                Material pane = (slot / 9 + slot % 9) % 2 == 0 ? Material.RED_STAINED_GLASS_PANE : Material.WHITE_STAINED_GLASS_PANE;
                inv.setItem(slot, named(new ItemStack(pane), " ", NamedTextColor.WHITE));
            }
            int today = today();
            for (int day = 1; day <= LAST_DAY; day++) {
                ItemStack item;
                if (hasClaimed(player.getUniqueId(), day)) {
                    item = named(new ItemStack(Material.LIME_STAINED_GLASS_PANE), "Day " + day + " - Collected", NamedTextColor.GREEN);
                } else if (day < today) {
                    item = named(new ItemStack(Material.GRAY_STAINED_GLASS_PANE), "Day " + day + " - Missed", NamedTextColor.DARK_GRAY);
                } else if (day == today) {
                    item = named(giftHead(), "Day " + day + " - Click to open!", NamedTextColor.GOLD);
                    item.editMeta(meta -> meta.setEnchantmentGlintOverride(true));
                } else {
                    item = named(giftHead(), "Day " + day + " - Locked", NamedTextColor.GRAY);
                }
                inv.setItem(slotOf(day), item);
            }
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inv;
        }
    }

    private final class EditHolder implements InventoryHolder {
        private final Inventory inv;
        final int day;

        EditHolder(int day) {
            this.day = day;
            inv = Bukkit.createInventory(this, 27, Component.text("Day " + day + " gifts"));
            inv.setContents(giftsFor(day).toArray(new ItemStack[0]));
        }

        @Override
        public @NotNull Inventory getInventory() {
            return inv;
        }
    }

    // ---------- events ----------

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof CalendarHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player) || e.getClickedInventory() != e.getInventory()) return;

        int day = dayAt(e.getSlot());
        if (day == 0) return;
        int today = today();
        if (day != today) {
            if (day > today) player.sendMessage(Component.text("This gift is still locked!", NamedTextColor.RED));
            return;
        }
        if (hasClaimed(player.getUniqueId(), day)) return;

        List<ItemStack> list = giftsFor(day);
        if (list.isEmpty()) {
            player.sendMessage(Component.text("There's no gift today. Check back tomorrow!", NamedTextColor.YELLOW));
            return;
        }

        // Mark as claimed and save before handing out items, so a crash can't give it twice.
        List<Integer> claimed = new ArrayList<>(claims.getIntegerList(player.getUniqueId().toString()));
        claimed.add(day);
        claims.set(player.getUniqueId().toString(), claimed);
        save(claims, claimsFile);

        giveGifts(player, list);
        player.sendMessage(Component.text("You opened your gift for day " + day + "!", NamedTextColor.GREEN));
        // Reopen next tick: opening an inventory inside a click event is unsafe.
        Bukkit.getScheduler().runTask(this, () -> player.openInventory(new CalendarHolder(player).getInventory()));
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder(false) instanceof CalendarHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder(false) instanceof EditHolder holder)) return;
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : e.getInventory().getContents()) {
            if (item != null && !item.getType().isAir()) items.add(item);
        }
        gifts.set("days." + holder.day, items.isEmpty() ? null : items);
        save(gifts, giftsFile);
        e.getPlayer().sendMessage(Component.text("Saved " + items.size() + " gift item(s) for day " + holder.day + ".", NamedTextColor.GREEN));
    }
}
