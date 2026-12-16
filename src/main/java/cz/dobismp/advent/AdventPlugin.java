package cz.dobismp.advent;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.*;

public class AdventPlugin extends JavaPlugin implements CommandExecutor, Listener {

    private File dataFile;
    private FileConfiguration dataConfig;
    private final Map<UUID, Integer> editingDay = new HashMap<>();

    private static final String GIFT_TEXTURE_URL = "http://minecraft.net" + "/texture/6b4cde16a4014de0a7651f6067f12695bb5fed6feaec1e9413ca4271e7c819";
    private static final int[] DAY_SLOTS = {10, 11, 12, 13, 14, 15, 16};

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupDataFile();
        getCommand("adventcalendar").setExecutor(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("DobiSMP Calendar successfully enabled!");
    }

    private void setupDataFile() {
        dataFile = new File(getDataFolder(), "players.yml");
        if (!dataFile.exists()) {
            try {
                dataFile.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        dataConfig = YamlConfiguration.loadConfiguration(dataFile);
    }

    private void saveData() {
        try {
            dataConfig.save(dataFile);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("dobismp.advent.admin")) {
                sender.sendMessage(ChatColor.RED + "You don't have permission to do this!");
                return true;
            }
            reloadConfig();
            dataConfig = YamlConfiguration.loadConfiguration(dataFile);
            sender.sendMessage(ChatColor.GREEN + "Calendar configuration reloaded!");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this command.");
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("edit")) {
            if (!player.hasPermission("dobismp.advent.admin")) {
                player.sendMessage(ChatColor.RED + "You don't have permission to do this!");
                return true;
            }
            try {
                int day = Integer.parseInt(args[1]);
                if (day < 1 || day > 24) {
                    player.sendMessage(ChatColor.RED + "Enter a day number between 1 and 24.");
                    return true;
                }
                openLootEditor(player, day);
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "Invalid day number.");
            }
            return true;
        }

        openCalendar(player);
        return true;
    }

    public void openCalendar(Player player) {
        LocalDateTime now = LocalDateTime.now();
        int currentDay = (now.getMonth() == Month.DECEMBER) ? Math.min(24, Math.max(1, now.getDayOfMonth())) : 1;

        int startDay = Math.max(1, Math.min(18, currentDay - 4));
        int dayInWindow = (currentDay - startDay) + 1;

        String title = ChatColor.translateAlternateColorCodes('&',
                "&6&lDOBISMP &8» &f&lCALENDAR &8(" + dayInWindow + "/7)");
        Inventory inv = Bukkit.createInventory(null, 27, title);

        ItemStack grayGlass = createItem(Material.GRAY_STAINED_GLASS_PANE, " ", null);
        for (int i = 0; i < 27; i++) {
            inv.setItem(i, grayGlass);
        }

        var claimed = dataConfig.getIntegerList(player.getUniqueId() + ".claimed");
        int year = now.getYear();

        for (int i = 0; i < 7; i++) {
            int day = startDay + i;
            int slot = DAY_SLOTS[i];

            LocalDateTime unlockTime = LocalDateTime.of(year, Month.DECEMBER, day, 0, 0);
            boolean isClaimed = claimed.contains(day);
            boolean isUnlocked = !now.isBefore(unlockTime);

            String displayName = "&fDay &7• &f" + day;

            if (isClaimed) {
                inv.setItem(slot, createItem(Material.LIME_STAINED_GLASS_PANE, displayName, "&aClaimed"));
            } else if (isUnlocked) {
                inv.setItem(slot, createGiftHead(displayName, "&eClick to claim"));
            } else {
                Duration diff = Duration.between(now, unlockTime);
                String countdown = String.format("&cLocked (%dd %dh)", diff.toDays(), diff.toHoursPart());
                inv.setItem(slot, createGiftHead(displayName, countdown));
            }
        }

        player.openInventory(inv);
    }

    private void openLootEditor(Player player, int day) {
        editingDay.put(player.getUniqueId(), day);
        Inventory editor = Bukkit.createInventory(null, 27, ChatColor.DARK_GRAY + "Edit Loot: Day " + day);

        var savedItems = getConfig().getList("rewards." + day + ".items");
        if (savedItems != null) {
            for (int i = 0; i < savedItems.size() && i < 27; i++) {
                if (savedItems.get(i) instanceof ItemStack item) {
                    editor.setItem(i, item);
                }
            }
        }
        player.openInventory(editor);
        player.sendMessage(ChatColor.YELLOW + "Put items into the chest and close it to save rewards for Day " + day + ".");
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        Player player = (Player) event.getPlayer();
        if (editingDay.containsKey(player.getUniqueId())) {
            int day = editingDay.remove(player.getUniqueId());
            var items = new ArrayList<ItemStack>();
            for (ItemStack item : event.getInventory().getContents()) {
                if (item != null && item.getType() != Material.AIR) {
                    items.add(item);
                }
            }
            getConfig().set("rewards." + day + ".items", items);
            saveConfig();
            player.sendMessage(ChatColor.GREEN + "Loot for Day " + day + " successfully saved! (" + items.size() + " items)");
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        String strippedTitle = ChatColor.stripColor(title);

        if (!strippedTitle.startsWith("DOBISMP » CALENDAR")) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int dayIndex = -1;
        for (int i = 0; i < DAY_SLOTS.length; i++) {
            if (event.getSlot() == DAY_SLOTS[i]) {
                dayIndex = i;
                break;
            }
        }

        if (dayIndex != -1 && clicked.getType() == Material.PLAYER_HEAD) {
            LocalDateTime now = LocalDateTime.now();
            int currentDay = (now.getMonth() == Month.DECEMBER) ? Math.min(24, Math.max(1, now.getDayOfMonth())) : 1;
            int startDay = Math.max(1, Math.min(18, currentDay - 4));
            int day = startDay + dayIndex;

            LocalDateTime unlockTime = LocalDateTime.of(now.getYear(), Month.DECEMBER, day, 0, 0);
            if (now.isBefore(unlockTime)) {
                player.sendMessage(ChatColor.RED + "You cannot open this gift yet!");
                player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
                return;
            }

            var claimed = dataConfig.getIntegerList(player.getUniqueId() + ".claimed");
            if (claimed.contains(day)) return;

            claimed.add(day);
            dataConfig.set(player.getUniqueId() + ".claimed", claimed);
            saveData();

            var rewards = getConfig().getList("rewards." + day + ".items");
            if (rewards != null) {
                for (Object obj : rewards) {
                    if (obj instanceof ItemStack item) {
                        var left = player.getInventory().addItem(item.clone());
                        left.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
                    }
                }
            }

            var commands = getConfig().getStringList("rewards." + day + ".commands");
            for (String cmd : commands) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
            }

            player.sendMessage(ChatColor.GOLD + "DOBISMP » " + ChatColor.GREEN + "You claimed your reward for Day " + day + "!");
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
			    openCalendar(player);
        }
    }

    private ItemStack createItem(Material mat, String name, String loreLine) {
        ItemStack item = new ItemStack(mat);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        if (loreLine != null) {
            meta.setLore(Collections.singletonList(ChatColor.translateAlternateColorCodes('&', loreLine)));
        }
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createGiftHead(String name, String loreLine) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        SkullMeta meta = (SkullMeta) head.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        if (loreLine != null) {
            meta.setLore(Collections.singletonList(ChatColor.translateAlternateColorCodes('&', loreLine)));
        }
        try {
            PlayerProfile profile = Bukkit.createPlayerProfile(UUID.randomUUID());
            PlayerTextures textures = profile.getTextures();
            textures.setSkin(new URL(GIFT_TEXTURE_URL));
            profile.setTextures(textures);
            meta.setOwnerProfile(profile);
        } catch (Exception ignored) {}
        head.setItemMeta(meta);
        return head;
    }
}
