package com.ozel.crossbow;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class CrossbowPlugin extends JavaPlugin implements Listener {

    private static final double MENZIL = 50;          // blok
    private static final int MAX_ADET = 36;
    private static final int OK_SAYISI = 100;

    private NamespacedKey key;

    @Override
    public void onEnable() {
        key = new NamespacedKey(this, "tek_atis");
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Bu komut sadece oyun icinden kullanilir.");
            return true;
        }
        int adet = 1;
        if (args.length > 0) {
            try {
                adet = Integer.parseInt(args[0]);
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (adet < 1 || adet > MAX_ADET) {
            player.sendMessage(Component.text("Adet 1 ile " + MAX_ADET + " arasinda olmali.", NamedTextColor.RED));
            return true;
        }
        for (int i = 0; i < adet; i++) {
            // Envanter doluysa yere duser
            player.getInventory().addItem(arbalet()).values()
                    .forEach(item -> player.getWorld().dropItem(player.getLocation(), item));
        }
        player.sendMessage(Component.text(adet + " adet arbalet verildi.", NamedTextColor.GREEN));
        return true;
    }

    private ItemStack arbalet() {
        ItemStack item = new ItemStack(Material.CROSSBOW);
        CrossbowMeta meta = (CrossbowMeta) item.getItemMeta();
        meta.displayName(Component.text("Tek Atışlık Arbalet", NamedTextColor.RED)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Baktığın oyuncuya sağ tıkla", NamedTextColor.GRAY)));
        meta.setChargedProjectiles(List.of(new ItemStack(Material.ARROW))); // kurulu gorunsun
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        ItemStack item = event.getItem();
        if (item == null || !item.hasItemMeta()
                || !item.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE)) return;

        event.setCancelled(true); // normal ok atisini engelle

        Player atan = event.getPlayer();
        // Tek tikta iki elden birden ates etmesin
        if (atan.hasCooldown(Material.CROSSBOW)) return;
        atan.setCooldown(Material.CROSSBOW, 10);
        Location goz = atan.getEyeLocation();
        // Duvarlar atisi engeller
        RayTraceResult sonuc = atan.getWorld().rayTrace(goz, goz.getDirection(), MENZIL,
                FluidCollisionMode.NEVER, true, 0.3,
                e -> e instanceof Player p && !p.equals(atan) && atan.canSee(p)
                        && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE));

        if (sonuc == null || !(sonuc.getHitEntity() instanceof Player hedef)) {
            atan.sendActionBar(Component.text("Hedef yok!", NamedTextColor.RED));
            return; // bosa harcanmaz
        }

        item.setAmount(item.getAmount() - 1); // tek kullanimlik

        atan.getWorld().playSound(goz, Sound.ITEM_CROSSBOW_SHOOT, 1f, 1f);
        okYagmuru(atan, hedef);
    }

    private void okYagmuru(Player atan, Player hedef) {
        Location goz = atan.getEyeLocation();
        Vector yon = hedef.getLocation().add(0, 1, 0).toVector().subtract(goz.toVector()).normalize();
        for (int i = 0; i < OK_SAYISI; i++) {
            Arrow ok = atan.getWorld().spawnArrow(goz, yon, 3.0f, 1.0f);
            ok.setShooter(atan);
            ok.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            ok.setPersistent(false);
            ok.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
            getServer().getScheduler().runTaskLater(this, ok::remove, 40L); // 2 saniye sonra sil
        }
    }

    @EventHandler
    public void onHit(ProjectileHitEvent event) {
        if (!event.getEntity().getPersistentDataContainer().has(key, PersistentDataType.BYTE)) return;
        // Hasar bagisikligini sifirla, yoksa 100 okun cogu sayilmaz
        if (event.getHitEntity() instanceof Player vurulan) vurulan.setNoDamageTicks(0);
    }
}
