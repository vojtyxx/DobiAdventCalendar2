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
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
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

    private static final String GIFT_TEXTURE_URL = "http://textures.minecraft.net" + "/texture/6b4cde16a4014de0a7651f6067f12695bb5fed6feaec1e9413ca4271e7c819";
    private static final int[] DAY_SLOTS = {11, 12, 14, 15};

    @Override
    public void onEnable() {
        saveDefaultConfig();
        setupDataFile();
        getCommand("adventcalendar").setExecutor(this);
        Bukkit.getPluginManager().registerEvents(this, this);
        getLogger().info("DobiSMP Adventni Kalendar uspesne nacten!");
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
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Tento prikaz muze pouzit jen hrac.");
            return true;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("edit")) {
            if (!player.hasPermission("dobismp.advent.admin")) {
                player.sendMessage(ChatColor.RED + "Na toto nemas opravneni!");
                return true;
            }
            try {
                int day = Integer.parseInt(args[1]);
                if (day < 1 || day > 24) {
                    player.sendMessage(ChatColor.RED + "Zadej cislo dne od 1 do 24.");
                    return true;
                }
                openLootEditor(player, day);
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "Neplatne cislo dne.");
            }
            return true;
        }

        LocalDateTime now = LocalDateTime.now();
        int startDay = 1;
        if (now.getMonth() == Month.DECEMBER) {
            startDay = Math.min(21, Math.max(1, now.getDayOfMonth()));
        }

        openCalendar(player, startDay);
        return true;
    }

    public void openCalendar(Player player, int startDay) {
        startDay = Math.max(1, Math.min(21, startDay));
        int endDay = startDay + 3;

        String title = ChatColor.translateAlternateColorCodes('&',
                "&c&lDOBISMP &8&l» &f&lADVENT &8(" + startDay + ".-" + endDay + ".)");
        Inventory inv = Bukkit.createInventory(null, 27, title);

        ItemStack redGlass = createItem(Material.RED_STAINED_GLASS_PANE, " ", null, false);
        ItemStack whiteGlass = createItem(Material.WHITE_STAINED_GLASS_PANE, " ", null, false);

        for (int i = 0; i < 27; i++) {
            inv.setItem(i, (i % 2 == 0) ? redGlass : whiteGlass);
        }

        inv.setItem(0, createItem(Material.SWEET_BERRIES, "&c❄ &fVeselé Vánoce! &c❄", List.of("&7Otevírej každý den jedno okénko."), false));
        inv.setItem(8, createItem(Material.SNOWBALL, "&b❄ &fZimní nálada &b❄", List.of("&7DobiSMP Adventní kalendář"), false));
        inv.setItem(13, createItem(Material.NETHER_STAR, "&e★ &6Adventní kalendář &e★", List.of("&7Zobrazeny dny: &f" + startDay + ". – " + endDay + ". prosince"), false));

        if (startDay > 1) {
            inv.setItem(9, createItem(Material.ARROW, "&e« Posunout zpět &7(" + (startDay - 1) + ". den)", null, false));
        }
        if (startDay < 21) {
            inv.setItem(17, createItem(Material.ARROW, "&ePosunout vpřed » &7(" + (endDay + 1) + ". den)", null, false));
        }

        List<Integer> claimed = dataConfig.getIntegerList(player.getUniqueId() + ".claimed");
        LocalDateTime now = LocalDateTime.now();
        int year = now.getYear();

        for (int i = 0; i < 4; i++) {
            int day = startDay + i;
            int slot = DAY_SLOTS[i];

            LocalDateTime unlockTime = LocalDateTime.of(year, Month.DECEMBER, day, 0, 0);
            boolean isClaimed = claimed.contains(day);
            boolean isUnlocked = !now.isBefore(unlockTime);
            boolean isToday = (now.getMonth() == Month.DECEMBER && now.getDayOfMonth() == day);

            if (isClaimed) {
                ItemStack claimedItem = createItem(
                        Material.EMERALD_BLOCK,
                        "&a&l✔ " + day + ". PROSINCE",
                        List.of("&7Tuto odměnu už máš vyzvednutou!"),
                        false
                );
                inv.setItem(slot, claimedItem);
            } else if (isUnlocked) {
                String itemName = isToday ? "&6&l★ " + day + ". PROSINCE (DNES) ★" : "&e&l🎁 " + day + ". PROSINCE";
                ItemStack gift = createGiftHead(
                        itemName,
                        List.of(
                                "&aKlikni pro vyzvednutí odměny!",
                                "&7Obsahuje speciální loot pro tento den."
                        ),
                        isToday
                );
                inv.setItem(slot, gift);
            } else {
                Duration diff = Duration.between(now, unlockTime);
                long days = diff.toDays();
                long hours = diff.toHoursPart();
                long minutes = diff.toMinutesPart();
                String countdown = String.format("&c⏳ Odemkne se za: &f%dd %dh %dm", days, hours, minutes);

                ItemStack lockedGift = createGiftHead(
                        "&7&l🔒 " + day + ". PROSINCE",
                        List.of(countdown),
                        false
                );
                inv.setItem(slot, lockedGift);
            }
        }

        player.openInventory(inv);
    }

    private void openLootEditor(Player player, int day) {
        editingDay.put(player.getUniqueId(), day);
        Inventory editor = Bukkit.createInventory(null, 27, ChatColor.DARK_GRAY + "Editace lootu: Den " + day);

        List<?> savedItems = getConfig().getList("rewards." + day + ".items");
        if (savedItems != null) {
            for (int i = 0; i < savedItems.size() && i < 27; i++) {
                if (savedItems.get(i) instanceof ItemStack item) {
                    editor.setItem(i, item);
                }
            }
        }
        player.openInventory(editor);
        player.sendMessage(ChatColor.YELLOW + "Vloz itemy do truhly a zavri ji pro ulozeni odmeny pro Den " + day + ".");
    }

    @EventHandler
    public void onInventoryClose(InventoryCloseEvent event) {
        Player player = (Player) event.getPlayer();
        if (editingDay.containsKey(player.getUniqueId())) {
            int day = editingDay.remove(player.getUniqueId());
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack item : event.getInventory().getContents()) {
                if (item != null && item.getType() != Material.AIR) {
                    items.add(item);
                }
            }
            getConfig().set("rewards." + day + ".items", items);
            saveConfig();
            player.sendMessage(ChatColor.GREEN + "Loot pro Den " + day + " byl uspesne ulozen! (" + items.size() + " polozek)");
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        String title = event.getView().getTitle();
        String strippedTitle = ChatColor.stripColor(title);

        if (!strippedTitle.startsWith("DOBISMP » ADVENT")) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)) return;
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR) return;

        int startDay = Integer.parseInt(strippedTitle.substring(strippedTitle.indexOf('(') + 1, strippedTitle.indexOf('.')));

        if (event.getSlot() == 9 && startDay > 1) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            openCalendar(player, startDay - 1);
            return;
        }
        if (event.getSlot() == 17 && startDay < 21) {
            player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1f);
            openCalendar(player, startDay + 1);
            return;
        }

        int dayIndex = -1;
        for (int i = 0; i < DAY_SLOTS.length; i++) {
          if (event.getSlot() == DAY_SLOTS[i]) {
dayIndex = i;
break;
}
}
if (dayIndex != -1 && clicked.getType() == Material.PLAYER_HEAD) {
int day = startDay + dayIndex;
if (day > 24) return;
LocalDateTime now = LocalDateTime.now();
LocalDateTime unlockTime = LocalDateTime.of(now.getYear(), Month.DECEMBER, day, 0, 0);
if (now.isBefore(unlockTime)) {
player.sendMessage(ChatColor.RED + "Tento darek jeste nelze otevrit!");
player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
return;
}
List<Integer> claimed = dataConfig.getIntegerList(player.getUniqueId() + ".claimed");
if (claimed.contains(day)) return;
claimed.add(day);
dataConfig.set(player.getUniqueId() + ".claimed", claimed);
saveData();
List<?> rewards = getConfig().getList("rewards." + day + ".items");
if (rewards != null) {
for (Object obj : rewards) {
if (obj instanceof ItemStack item) {
HashMap<Integer, ItemStack> left = player.getInventory().addItem(item.clone());
left.values().forEach(drop -> player.getWorld().dropItemNaturally(player.getLocation(), drop));
}
}
}
LList<String> commands = getConfig().getStringList("rewards." + day + ".commands");
for (String cmd : commands) {
Bukkit.dispatchCommand(Bukkit.getConsoleSender(), cmd.replace("%player%", player.getName()));
}
player.sendMessage(ChatColor.GOLD + "DobiSMP » " + ChatColor.GREEN + "Vyzvedl sis odmenu za " + day + ". den!");
player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.2f);
openCalendar(player, startDay);
}
}
private ItemStack createItem(Material mat, String name, List <String> lore, boolean glow) {
ItemStack item = new ItemStack(mat);
ItemMeta meta = item.getItemMeta();
meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
if (lore != null) {
	List<String> coloredLore = new ArrayList<>();

for (String line : lore) {
coloredLore.add(ChatColor.translateAlternateColorCodes('&', line));
}
meta.setLore(coloredLore);
}
if (glow) {
meta.addEnchant(Enchantment.DURABILITY, 1, true);
meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
}
item.setItemMeta(meta);
return item;
}
	private ItemStack createGiftHead(String name, List<String> lore, boolean glow) {

ItemStack head = new ItemStack(Material.PLAYER_HEAD);
SkullMeta meta = (SkullMeta) head.getItemMeta();
meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
if (lore != null) {
	List<String> coloredLore = new ArrayList<>();

for (String line : lore) {
coloredLore.add(ChatColor.translateAlternateColorCodes('&', line));
}
meta.setLore(coloredLore);
}
if (glow) {
meta.addEnchant(Enchantment.DURABILITY, 1, true);
meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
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
