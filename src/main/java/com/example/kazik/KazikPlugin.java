package com.example.kazik;

import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.*;

public class KazikPlugin extends JavaPlugin implements Listener, CommandExecutor {

    private NamespacedKey magicChestKey;
    private NamespacedKey tempWeaponKey;
    private final Random random = new Random();

    @Override
    public void onEnable() {
        magicChestKey = new NamespacedKey(this, "kazik_magic_chest");
        tempWeaponKey = new NamespacedKey(this, "kazik_temp_weapon");
        getServer().getPluginManager().registerEvents(this, this);
        if (getCommand("kazik") != null) {
            getCommand("kazik").setExecutor(this);
        }
        getLogger().info("KazikPlugin для 1.21.1 успешно запущен!");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§cЭту команду может использовать только игрок!");
            return true;
        }

        ItemStack chest = createMagicChest();
        HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(chest);
        if (!leftover.isEmpty()) {
            player.getWorld().dropItemNaturally(player.getLocation(), chest);
        }

        player.sendMessage("§6Вы получили §e«Магический сундук»§6! Выбросьте его (Q), чтобы испытать удачу.");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0f, 1.2f);
        return true;
    }

    private ItemStack createMagicChest() {
        ItemStack chest = new ItemStack(Material.CHEST, 1);
        ItemMeta meta = chest.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§6Магический сундук");
            meta.setLore(Arrays.asList(
                    "§7Выбросьте этот сундук (клавиша Q),",
                    "§7чтобы получить случайное оружие на §e30 секунд§7!",
                    "§8• Меч, Топор, Трезубец или Лук"
            ));
            meta.getPersistentDataContainer().set(magicChestKey, PersistentDataType.BYTE, (byte) 1);
            chest.setItemMeta(meta);
        }
        return chest;
    }

    private boolean isMagicChest(ItemStack item) {
        if (item == null || item.getType() != Material.CHEST || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(magicChestKey, PersistentDataType.BYTE);
    }

    private boolean isTempWeapon(ItemStack item) {
        if (item == null || item.getType() == Material.AIR || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(tempWeaponKey, PersistentDataType.STRING);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChestPlace(BlockPlaceEvent event) {
        if (isMagicChest(event.getItemInHand())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cЭтот сундук нельзя поставить! Выбросьте его клавишей Q.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (isTempWeapon(event.getCurrentItem()) || isTempWeapon(event.getCursor())) {
            if (event.getClickedInventory() != null && !(event.getClickedInventory() instanceof PlayerInventory)) {
                event.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerDrop(PlayerDropItemEvent event) {
        ItemStack droppedItem = event.getItemDrop().getItemStack();

        if (isTempWeapon(droppedItem)) {
            event.setCancelled(true);
            event.getPlayer().sendMessage("§cВременное оружие нельзя выбросить!");
            return;
        }

        if (isMagicChest(droppedItem)) {
            Player player = event.getPlayer();
            PlayerInventory inv = player.getInventory();
            int targetSlot = inv.getHeldItemSlot();

            event.setCancelled(true);
            ItemStack inHand = inv.getItem(targetSlot);
            if (inHand != null && isMagicChest(inHand)) {
                if (inHand.getAmount() > 1) {
                    inHand.setAmount(inHand.getAmount() - 1);
                    int emptySlot = inv.firstEmpty();
                    if (emptySlot == -1) {
                        player.sendMessage("§cОсвободите хотя бы 1 слот в инвентаре!");
                        inHand.setAmount(inHand.getAmount() + 1);
                        return;
                    }
                    targetSlot = emptySlot;
                } else {
                    inv.setItem(targetSlot, null);
                }
            }

            String weaponId = UUID.randomUUID().toString();
            ItemStack weapon = createRandomWeapon(weaponId);

            inv.setItem(targetSlot, weapon);
            player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1.0f, 1.4f);
            player.spawnParticle(Particle.TOTEM_OF_UNDYING, player.getLocation().add(0, 1, 0), 25, 0.4, 0.5, 0.4, 0.1);

            final int returnSlot = targetSlot;

            new BukkitRunnable() {
                int secondsLeft = 30;

                @Override
                public void run() {
                    if (!player.isOnline()) {
                        restoreChest(player, weaponId, returnSlot);
                        cancel();
                        return;
                    }

                    if (secondsLeft <= 5 && secondsLeft > 0) {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.5f);
                    }

                    if (secondsLeft <= 0) {
                        restoreChest(player, weaponId, returnSlot);
                        player.sendMessage("§6Время вышло! Оружие снова превратилось в §e«Магический сундук»§6.");
                        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1.0f, 0.8f);
                        cancel();
                        return;
                    }

                    secondsLeft--;
                }
            }.runTaskTimer(this, 0L, 20L);
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            if (isTempWeapon(contents[i])) {
                inv.setItem(i, createMagicChest());
            }
        }
    }

    private ItemStack createRandomWeapon(String weaponId) {
        int choice = random.nextInt(4);
        ItemStack weapon;
        String weaponName;

        switch (choice) {
            case 0 -> {
                weapon = new ItemStack(Material.DIAMOND_SWORD);
                weapon.addEnchantment(Enchantment.SHARPNESS, 3);
                weaponName = "§bМагический Меч §7(30 сек.)";
            }
            case 1 -> {
                weapon = new ItemStack(Material.DIAMOND_AXE);
                weapon.addEnchantment(Enchantment.SHARPNESS, 3);
                weaponName = "§bМагический Топор §7(30 сек.)";
            }
            case 2 -> {
                weapon = new ItemStack(Material.TRIDENT);
                weapon.addEnchantment(Enchantment.LOYALTY, 2);
                weapon.addEnchantment(Enchantment.IMPALING, 3);
                weaponName = "§3Магический Трезубец §7(30 сек.)";
            }
            default -> {
                weapon = new ItemStack(Material.BOW);
                weapon.addEnchantment(Enchantment.POWER, 3);
                weapon.addEnchantment(Enchantment.INFINITY, 1);
                weaponName = "§eМагический Лук §7(30 сек.)";
            }
        }

        ItemMeta meta = weapon.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(weaponName);
            meta.setLore(Collections.singletonList("§8Исчезнет через 30 секунд и вернется в сундук"));
            meta.getPersistentDataContainer().set(tempWeaponKey, PersistentDataType.STRING, weaponId);
            weapon.setItemMeta(meta);
        }
        return weapon;
    }

    private void restoreChest(Player player, String weaponId, int fallbackSlot) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();

        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (isTempWeapon(item)) {
                ItemMeta meta = item.getItemMeta();
                if (meta != null) {
                    String id = meta.getPersistentDataContainer().get(tempWeaponKey, PersistentDataType.STRING);
                    if (weaponId.equals(id)) {
                        inv.setItem(i, createMagicChest());
                        return;
                    }
                }
            }
        }

        if (inv.getItem(fallbackSlot) == null) {
            inv.setItem(fallbackSlot, createMagicChest());
        } else {
            inv.addItem(createMagicChest());
        }
    }
}

