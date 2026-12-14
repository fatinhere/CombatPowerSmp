package com.powersmp;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.*;
import org.bukkit.scheduler.BukkitRunnable;

public final class CombatPowerSMP extends JavaPlugin implements Listener {
    private final Random random = new Random();
    private final Map<UUID, Power> owned = new HashMap<>();
    private final Map<UUID, UUID> pendingTrades = new HashMap<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, List<Power>> choices = new HashMap<>();
    private final Map<UUID, Long> spinCooldown = new HashMap<>();
    private FileConfigurationBridge data;

    private enum Power {
        FIRE("Fire", Material.BLAZE_POWDER, PotionEffectType.FIRE_RESISTANCE),
        LIGHTNING("Lightning", Material.LIGHTNING_ROD, PotionEffectType.SPEED),
        ICE("Ice", Material.PACKED_ICE, PotionEffectType.RESISTANCE),
        SHADOW("Shadow", Material.ENDER_PEARL, PotionEffectType.INVISIBILITY),
        WIND("Wind", Material.FEATHER, PotionEffectType.SPEED),
        EARTH("Earth", Material.ROOTED_DIRT, PotionEffectType.RESISTANCE),
        WATER("Water", Material.HEART_OF_THE_SEA, PotionEffectType.WATER_BREATHING),
        VOID("Void", Material.CRYING_OBSIDIAN, PotionEffectType.SLOW_FALLING);
        final String title; final Material icon; final PotionEffectType passive;
        Power(String title, Material icon, PotionEffectType passive) { this.title=title; this.icon=icon; this.passive=passive; }
    }

    @Override public void onEnable() {
        data = new FileConfigurationBridge(this);
        owned.putAll(data.load());
        getServer().getPluginManager().registerEvents(this, this);
        Objects.requireNonNull(getCommand("spin")).setExecutor(this);
        for (String c : List.of("mypower", "tradepower", "accepttrade", "rejecttrade", "ultimate"))
            Objects.requireNonNull(getCommand(c)).setExecutor(this);
        new BukkitRunnable() { public void run() { for (Player p : Bukkit.getOnlinePlayers()) applyPassive(p); } }.runTaskTimer(this, 20L, 20L*20);
        getLogger().info("CombatPowerSMP enabled. Eight powers loaded: " + owned.size() + " owned.");
    }

    @Override public void onDisable() { data.save(owned); }

    @Override public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) { sender.sendMessage("Players only."); return true; }
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "spin" -> { openChoices(p); return true; }
            case "mypower" -> { Power pow=owned.get(p.getUniqueId()); p.sendMessage(pow==null?"§cYou have no power. Use /spin.":"§6Your power: §e"+pow.title); return true; }
            case "tradepower" -> {
                if(args.length!=1){p.sendMessage("§c/tradepower <player>");return true;}
                Player target=Bukkit.getPlayerExact(args[0]);
                if(target==null||target.equals(p)){p.sendMessage("§cThat player is unavailable.");return true;}
                if(!owned.containsKey(p.getUniqueId())||!owned.containsKey(target.getUniqueId())){p.sendMessage("§cBoth players must own a power.");return true;}
                pendingTrades.put(target.getUniqueId(),p.getUniqueId());
                p.sendMessage("§aTrade request sent to "+target.getName()+"."); target.sendMessage("§e"+p.getName()+" wants to trade powers. Use /accepttrade or /rejecttrade."); return true;
            }
            case "accepttrade" -> {
                UUID from=pendingTrades.remove(p.getUniqueId());
                if(from==null||!owned.containsKey(from)||!owned.containsKey(p.getUniqueId())){p.sendMessage("§cNo valid trade request.");return true;}
                Power a=owned.get(from), b=owned.get(p.getUniqueId()); owned.put(from,b); owned.put(p.getUniqueId(),a); data.save(owned);
                Player other=Bukkit.getPlayer(from); if(other!=null){other.sendMessage("§aTrade completed. Your power is now "+b.title+".");applyPassive(other);}
                p.sendMessage("§aTrade completed. Your power is now "+a.title+".");applyPassive(p); return true;
            }
            case "rejecttrade" -> { UUID from=pendingTrades.remove(p.getUniqueId()); p.sendMessage(from==null?"§cNo pending trade.":"§eTrade rejected."); if(from!=null){Player other=Bukkit.getPlayer(from);if(other!=null)other.sendMessage("§cYour trade was rejected.");} return true; }
            case "ultimate" -> { useUltimate(p); return true; }
        }
        return false;
    }

    private void openChoices(Player p) {
        if(owned.containsKey(p.getUniqueId())){p.sendMessage("§cYou already own a power. Use /mypower.");return;}
        long now=System.currentTimeMillis(); if(spinCooldown.getOrDefault(p.getUniqueId(),0L)>now){p.sendMessage("§cPlease wait before spinning again.");return;}
        List<Power> available=new ArrayList<>(); for(Power power:Power.values()) if(!owned.containsValue(power)) available.add(power);
        if(available.isEmpty()){p.sendMessage("§cAll eight powers already have owners.");return;}
        Collections.shuffle(available,random); List<Power> selected=new ArrayList<>(available.subList(0,Math.min(3,available.size()))); choices.put(p.getUniqueId(),selected);
        Inventory inv=Bukkit.createInventory(null,27,"§8Choose your power");
        for(int i=0;i<selected.size();i++){Power power=selected.get(i); ItemStack item=new ItemStack(power.icon);ItemMeta meta=item.getItemMeta();meta.setDisplayName("§6§l"+power.title);meta.setLore(List.of("§7Click to claim this power","§8One owner per power"));item.setItemMeta(meta);inv.setItem(11+i*2,item);}
        p.openInventory(inv); spinCooldown.put(p.getUniqueId(),now+5000);
    }

    @EventHandler public void onChoice(InventoryClickEvent e) {
        if(!e.getView().getTitle().equals("§8Choose your power"))return; e.setCancelled(true);
        if(!(e.getWhoClicked() instanceof Player p))return;
        List<Power> list=choices.get(p.getUniqueId()); if(list==null)return;
        int slot=e.getRawSlot(); int index=(slot-11)/2; if(slot<11||slot>15||slot%2==0||index<0||index>=list.size())return;
        Power picked=list.get(index);
        if(owned.containsValue(picked)){p.sendMessage("§cThat power was just claimed. Spin again.");choices.remove(p.getUniqueId());p.closeInventory();return;}
        owned.put(p.getUniqueId(),picked);data.save(owned);choices.remove(p.getUniqueId());p.closeInventory();
        p.sendTitle("§6"+picked.title,"§eYour power has awakened!",10,60,20);p.sendMessage("§aYou claimed §e"+picked.title+"§a!");applyPassive(p);
    }

    @EventHandler public void onJoin(PlayerJoinEvent e){Bukkit.getScheduler().runTaskLater(this,()->applyPassive(e.getPlayer()),20L);}
    private void applyPassive(Player p){Power power=owned.get(p.getUniqueId());if(power==null)return;p.addPotionEffect(new PotionEffect(power.passive,20*45,0,true,false,true));}

    @EventHandler public void onInteract(PlayerInteractEvent e){Player p=e.getPlayer();if(!p.isSneaking())return;Power power=owned.get(p.getUniqueId());if(power==null)return;
        Action a=e.getAction(); if(a==Action.LEFT_CLICK_AIR||a==Action.LEFT_CLICK_BLOCK){e.setCancelled(true);useActive1(p,power);} else if(a==Action.RIGHT_CLICK_AIR||a==Action.RIGHT_CLICK_BLOCK){e.setCancelled(true);useActive2(p,power);}}

    private boolean ready(Player p,String key,int seconds){long now=System.currentTimeMillis(),end=cooldowns.getOrDefault(p.getUniqueId()+":"+key,0L);if(end>now){p.sendMessage("§cCooldown: "+((end-now+999)/1000)+"s");return false;}cooldowns.put(p.getUniqueId()+":"+key,now+seconds*1000L);return true;}
    private void useActive1(Player p,Power w){if(!ready(p,"a1",8))return;LivingEntity target=target(p,12);switch(w){
        case FIRE -> {if(target!=null){target.setFireTicks(100);target.damage(5,p);}p.sendMessage("§6Firebolt!");}
        case LIGHTNING -> {if(target!=null){target.getWorld().strikeLightningEffect(target.getLocation());target.damage(6,p);}else p.sendMessage("§eAim at a target.");}
        case ICE -> {if(target!=null){target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,80,3));target.damage(3,p);}}
        case SHADOW -> {if(target!=null){target.damage(5,p);target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,50,0));}}
        case WIND -> {p.setVelocity(p.getLocation().getDirection().multiply(1.7).setY(0.45));}
        case EARTH -> {if(target!=null){target.damage(5,p);target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,60,1));}}
        case WATER -> {if(target!=null){target.damage(3,p);target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,60,1));}p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,60,1));}
        case VOID -> {if(target!=null){target.damage(5,p);target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,80,0));}}
    }}
    private void useActive2(Player p,Power w){if(!ready(p,"a2",18))return;Location center=p.getLocation();p.getWorld().spawnParticle(Particle.CLOUD,center,35,2,1,2,.05);for(Entity entity:p.getNearbyEntities(5,3,5))if(entity instanceof LivingEntity t&&entity!=p){switch(w){case FIRE->t.setFireTicks(80);case LIGHTNING->t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,50,1));case ICE->t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,100,2));case SHADOW->t.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS,60,0));case WIND->t.setVelocity(t.getLocation().toVector().subtract(center.toVector()).normalize().multiply(1.2).setY(.45));case EARTH->t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,80,2));case WATER->t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,80,1));case VOID->t.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS,100,0));}}p.sendMessage("§b"+w.title+" area ability activated!");}
    private void useUltimate(Player p){Power w=owned.get(p.getUniqueId());if(w==null){p.sendMessage("§cYou need a power first.");return;}if(!ready(p,"ult",90))return;switch(w){case FIRE-> {p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,100,1));p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE,100,0));p.getWorld().spawnParticle(Particle.FLAME,p.getLocation(),80,2,1,2,.08);}case LIGHTNING->{p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,100,2));p.getWorld().spawnParticle(Particle.ELECTRIC_SPARK,p.getLocation(),80,2,1,2,.1);}case ICE->{p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,120,2));p.getWorld().spawnParticle(Particle.SNOWFLAKE,p.getLocation(),80,2,1,2,.05);}case SHADOW->{p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY,100,0));p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,100,2));}case WIND->{p.setVelocity(p.getLocation().getDirection().multiply(2.5).setY(1));}case EARTH->{p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE,140,3));}case WATER->{p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION,120,2));p.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE,120,1));}case VOID->{p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED,100,2));p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING,100,0));}}p.sendTitle("§5ULTIMATE!","§d"+w.title,5,35,10);}
    private LivingEntity target(Player p,int range){for(Entity e:p.getNearbyEntities(range,range,range))if(e instanceof LivingEntity l&&e!=p&&p.hasLineOfSight(e))return l;return null;}

    private static final class FileConfigurationBridge {
        private final CombatPowerSMP plugin; private final org.bukkit.configuration.file.YamlConfiguration yaml=new org.bukkit.configuration.file.YamlConfiguration(); private final java.io.File file;
        FileConfigurationBridge(CombatPowerSMP plugin){this.plugin=plugin;this.file=new java.io.File(plugin.getDataFolder(),"powers.yml");if(file.exists())try{yaml.load(file);}catch(Exception ex){plugin.getLogger().warning("Could not load powers.yml: "+ex.getMessage());}}
        Map<UUID,Power> load(){Map<UUID,Power> result=new HashMap<>();if(yaml.isConfigurationSection("owners"))for(String key:yaml.getConfigurationSection("owners").getKeys(false))try{result.put(UUID.fromString(key),Power.valueOf(yaml.getString("owners."+key)));}catch(Exception ignored){}return result;}
        void save(Map<UUID,Power> map){yaml.set("owners",null);for(var entry:map.entrySet())yaml.set("owners."+entry.getKey(),entry.getValue().name());try{plugin.getDataFolder().mkdirs();yaml.save(file);}catch(Exception ex){plugin.getLogger().severe("Could not save powers: "+ex.getMessage());}}
    }
}
