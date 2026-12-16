package com.ozel.crossbow;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class CrossbowPlugin extends JavaPlugin implements Listener {

    private static final double MENZIL = 50;          // blok
    private static final int MAX_ADET = 36;
    private static final int OK_SAYISI = 100;

    private NamespacedKey key;
    private final Map<UUID, Long> sonVurus = new HashMap<>();   // okun son vurdugu an
    private final Map<UUID, Long> totemKorumasi = new HashMap<>(); // korumanin bitecegi an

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
        meta.lore(List.of(Component.text("Baktığın yere sağ tıkla", NamedTextColor.GRAY)));
        meta.setChargedProjectiles(List.of(new ItemStack(Material.ARROW))); // kurulu gorunsun
        meta.setEnchantmentGlintOverride(true);
        ((Damageable) meta).setDamage(Material.CROSSBOW.getMaxDurability() - 1); // 1 can kalsin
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
        // Canliya bakiyorsan canliya, degilse baktigin bloga/noktaya
        RayTraceResult sonuc = atan.getWorld().rayTrace(goz, goz.getDirection(), MENZIL,
                FluidCollisionMode.NEVER, true, 0.3,
                e -> e instanceof LivingEntity && !e.equals(atan));

        Vector yon = goz.getDirection();
        if (sonuc != null && sonuc.getHitEntity() != null) {
            var kutu = sonuc.getHitEntity().getBoundingBox();
            yon = kutu.getCenter().subtract(goz.toVector()).normalize();
        }

        item.setAmount(item.getAmount() - 1); // tek canlik: atinca kirilir

        atan.getWorld().playSound(goz, Sound.ITEM_CROSSBOW_SHOOT, 1f, 1f);
        atan.getWorld().playSound(goz, Sound.ENTITY_ITEM_BREAK, 1f, 1f);
        okYagmuru(atan, yon);
    }

    private void okYagmuru(Player atan, Vector yon) {
        Location goz = atan.getEyeLocation();
        for (int i = 0; i < OK_SAYISI; i++) {
            Arrow ok = atan.getWorld().spawnArrow(goz, yon, 3.0f, 1.0f);
            ok.setShooter(atan);
            ok.setGravity(false); // tam baktigin yere gitsin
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
        if (event.getHitEntity() instanceof LivingEntity vurulan) {
            if (korumada(vurulan.getUniqueId())) {
                event.setCancelled(true); // totem patladi, kalan oklar yok olsun
                event.getEntity().remove();
                return;
            }
            vurulan.setNoDamageTicks(0);
        }
    }

    private boolean korumada(UUID id) {
        return totemKorumasi.getOrDefault(id, 0L) > System.currentTimeMillis();
    }

    // Arbalet oku vurdugunda zamani not et
    @EventHandler(priority = EventPriority.LOWEST)
    public void onOkHasari(EntityDamageByEntityEvent event) {
        if (!event.getDamager().getPersistentDataContainer().has(key, PersistentDataType.BYTE)) return;
        sonVurus.put(event.getEntity().getUniqueId(), System.currentTimeMillis());
    }

    // Totem patladiktan sonra 3 saniye HICBIR hasar islemesin
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHasar(EntityDamageEvent event) {
        if (korumada(event.getEntity().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTotem(EntityResurrectEvent event) {
        UUID id = event.getEntity().getUniqueId();
        long simdi = System.currentTimeMillis();
        if (simdi - sonVurus.getOrDefault(id, 0L) > 3000) return; // arbaletle alakasiz totem
        totemKorumasi.put(id, simdi + 3000);
        event.getEntity().sendActionBar(Component.text("Totem seni kurtardı!", NamedTextColor.GOLD));
    }
}
