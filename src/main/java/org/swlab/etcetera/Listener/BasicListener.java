package org.swlab.etcetera.Listener;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmotimereset.api.DailyResetEvent;
import com.binggre.mmotimereset.api.WeeklyResetEvent;
import com.binggre.velocitysocketclient.VelocityClient;
import de.kinglol12345.GUIPlus.events.GUIClickEvent;
import fr.nocsy.mcpets.api.MCPetsAPI;
import fr.nocsy.mcpets.data.Pet;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.bukkit.adapters.BukkitPlayer;
import io.lumine.mythic.bukkit.events.MythicProjectileHitEvent;
import io.lumine.mythic.lib.api.event.skill.PlayerCastSkillEvent;
import net.Indyuce.mmocore.api.MMOCoreAPI;
import org.example.dople.iDEParty.api.IDEPartyAPI;
import net.Indyuce.mmocore.api.event.PlayerLevelUpEvent;
import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Repositories.RaidCoinRepository;
import org.swlab.etcetera.Repositories.HiddenExchangeRepository;
import org.swlab.etcetera.Repositories.TutorialRepository;
import org.swlab.etcetera.Repositories.UserSettingRepository;
import org.swlab.etcetera.Util.CommandUtil;
import org.swlab.etcetera.Util.PetUtil;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class BasicListener implements Listener {


    int firstJoinCount = 0;

    private final Set<UUID> blindnessStacking = new HashSet<>();

    // 실명 누적 지속시간 상한 (200tick = 10초). 주기적 재적용에 의한 무한 누적 방지.
    private static final int BLINDNESS_MAX_DURATION = 200;



    @EventHandler
    public void onDamage(EntityDamageEvent e) {
        if(e.getEntity() instanceof  Player){

        }
        if (e.getCause().equals(EntityDamageEvent.DamageCause.WITHER)) {
            e.setCancelled(true);
        }
    }


    @EventHandler
    public void onFishingRodHitPlayer(PlayerFishEvent e) {
        if (e.getCaught() != null) {
            if (e.getCaught() instanceof Player) {
                e.getPlayer().sendMessage("§c 낚싯대로 사람을 낚지 마세요! 인생을 낚으세요!");
                return;
            }
        }
    }


    @EventHandler
    public void cancelPlayerDebuff(MythicProjectileHitEvent e) {
        AbstractEntity entity = e.getProjectile().getData().getCaster().getEntity();
        if(EtCetera.getChannelType().equalsIgnoreCase("pvp")){
            return;
        }
        if (entity.isPlayer()) {
            if (e.getEntity().isPlayer()) {
                // IDEParty 파티 (프록시 전체) 기준 아군 판정
                if (IDEPartyAPI.isInSameParty((Player) e.getProjectile().getData().getCaster().getEntity().asPlayer().getBukkitEntity(), (Player) e.getEntity().asPlayer().getBukkitEntity())) {
                    e.setCancelled(true);
                }
            }
        }

        if (EtCetera.getChannelType().equals("dungeon")) {
            if (e.getProjectile().getData().getCaster().getEntity() instanceof BukkitPlayer) {
                if (e.getEntity().isPlayer()) {
                    e.setCancelled(true);
                }
            }
        }
        if (EtCetera.getChannelType().equals("lobby")) {
            String worldName = "pvp";
            if (!e.getEntity().getWorld().getName().equals(worldName)) {
                if (e.getProjectile().getData().getCaster().getEntity() instanceof BukkitPlayer) {
                    if (e.getEntity().isPlayer()) {
                        e.setCancelled(true);
                    }
                }
            }
            if (e.getEntity().getWorld().getName().equals(worldName)) {
                if (e.getEntity().getLocation().getY() >= 18) {
                    e.setCancelled(true);
                }
            }
        }
    }



    @EventHandler
    public void skillOnVillage(PlayerCastSkillEvent e) {
        if (EtCetera.getInstance().getChannelType().equals("lobby") && (e.getPlayer().getWorld().getName().equals("tuto")||e.getPlayer().getWorld().getName().equals("world") || e.getPlayer().getWorld().getName().equals("fishing") || e.getPlayer().getWorld().getName().equals("jump")) || e.getPlayer().getWorld().getName().equals("pandora")) {
            e.setCancelled(true);
        }
    }
    
    @EventHandler
    public void onDying(PlayerInteractEntityEvent e){
        if(e.getPlayer().isOp()){
            return;
        }
        if(e.getRightClicked() instanceof Wolf wolf){
            e.setCancelled(true);
        }
    }



    @EventHandler
    public void onGuiClick(GUIClickEvent e) {
        InventoryClickEvent inventoryClickEvent = e.getInventoryClickEvent();
        Player player = (Player) inventoryClickEvent.getWhoClicked();
        player.playSound(player, "uisounds:buttonclick2", 1.0F, 1.0F);
    }

    @EventHandler
    public void onSculkBloom(SculkBloomEvent e) {
        e.setCancelled(true);
    }

    @EventHandler
    public void onLevelUp(PlayerLevelUpEvent e) {
        Player player = e.getPlayer();
        player.playSound(player, "uisounds:congratulations", 1.0F, 1.0F);
//        NameTagUtil.setPlayerNameTag(player);
    }



    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();

        // 튜토리얼 잠금이나 부활 대기 중 접속이 끊기면 무적 값이 플레이어 데이터에 남아 몹이 타겟으로 잡지 못한다
        player.setInvulnerable(false);


        e.setJoinMessage("");
        player.setHealthScale(20);
        player.setHealthScaled(true);

        CommandUtil.runCommandAsOP(player, "ml tempstat remove "+player.getName()+" SKILL_CRITICAL_STRIKE_CHANCE Valkyrie");
        CommandUtil.runCommandAsOP(player, "ml tempstat remove "+player.getName()+" SKILL_CRITICAL_STRIKE_POWER Valkyrie");
        CommandUtil.runCommandAsOP(player, "ml tempstat remove "+player.getName()+" SKILL_DAMAGE Valkyrie");
        CommandUtil.runCommandAsOP(player, "ml tempstat remove "+player.getName()+" CUSTOM_BOSSDAMAGE Valkyrie");

        if (TutorialRepository.getInstance().loadTutorialData(player)) {
            broadcastFirstJoin(player);
        }

        Bukkit.getScheduler().runTaskLater(EtCetera.getInstance(), () -> {
            {
                PetUtil.loadPlayerPetData(player);
            }
        }, 40L);


        Bukkit.getScheduler().runTaskLater(EtCetera.getInstance(), new Runnable() {
            @Override
            public void run() {
                player.clearActivePotionEffects();
            }
        }, 20L);
        if (EtCetera.getChannelType().equals("lobby")) {
            CommandUtil.runCommandAsOP(player, "spawn");
        }
        else if (EtCetera.getChannelType().equalsIgnoreCase("pvp")){
            CommandUtil.runCommandAsOP(player, "warp pvp");
        }
        MMOCoreAPI mmoCoreAPI = new MMOCoreAPI(EtCetera.getInstance());
        mmoCoreAPI.getPlayerData(player).setClassPoints(999);

        Bukkit.getScheduler().runTaskLater(EtCetera.getInstance(), new Runnable() {
            @Override
            public void run() {
                player.setNoDamageTicks(0);
                player.setHealth(player.getMaxHealth());
            }
        }, 20L);

        UserSettingRepository.getInstance().loadUserSetting(player);
        RaidCoinRepository.getInstance().loadUserData(player);
        HiddenExchangeRepository.getInstance().loadUserData(player);

    }

    /**
     * 최초 접속(Tutorial 문서가 없던 유저) 시 전체 서버에 환영 공지.
     * 현재 서버는 직접 방송하고, 다른 서버는 FirstJoinVelocityListener 로 전달한다.
     */
    private void broadcastFirstJoin(Player player) {
        String message = ColorManager.format("§e[!] §f" + player.getName() + "#FDFF85님께서 처음 접속하셨습니다! #81CCF2모두 환영해주세요!");
        for (String line : new String[]{"", message, ""}) {
            Bukkit.broadcastMessage(line);
            VelocityClient.getInstance().getConnectClient().send(FirstJoinVelocityListener.class, line);
        }
    }

    @EventHandler
    public void onWeeklyChange(WeeklyResetEvent e){
        RaidCoinRepository.getInstance().resetDatas();
    }

    @EventHandler
    public void onRightClickToBlock(PlayerInteractEvent e) {
        if (e.getAction().equals(Action.RIGHT_CLICK_BLOCK)) {
            Location location = e.getClickedBlock().getLocation();

            if (location.getBlockX() == 1193 && location.getBlockY() == 15 && location.getBlockZ() == 1229) {
                e.getPlayer().teleport(new Location(Bukkit.getWorld("world"), 1146, 6, 1242));
            }
        }


    }

    @EventHandler
    public void onDailyReset(DailyResetEvent e) {
        firstJoinCount = 0;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Player player = e.getPlayer();
        e.setQuitMessage("");
        Pet activePet = MCPetsAPI.getActivePet(player.getUniqueId());
        if (activePet == null) {
            PetUtil.savePlayerPetData(player, "");
        } else {
            String id = activePet.getId();
            PetUtil.savePlayerPetData(player, id);
        }
        UserSettingRepository.getInstance().saveUserSetting(player);
        RaidCoinRepository.getInstance().saveUserData(player);
        HiddenExchangeRepository.getInstance().saveUserData(player);


    }


    @EventHandler(priority = EventPriority.HIGH)
    public void onPotion(EntityPotionEffectEvent e) {

        Entity entity = e.getEntity();

        // 남은 시간이 기존게 더 길고, 레벨도 높으면 안덮어씌우게.
        if (entity instanceof Player player) {
            PotionEffect oldEffect = e.getOldEffect();
            PotionEffect newEffect = e.getNewEffect();
            if (newEffect == null) return;
            if (oldEffect == null) return;
            PotionEffect currentPotionEffect = player.getPotionEffect(oldEffect.getType());
            if (currentPotionEffect != null
                    && currentPotionEffect.getDuration() > newEffect.getDuration()
                    && currentPotionEffect.getAmplifier() > newEffect.getAmplifier()) {
                e.setCancelled(true);
                return;
            }
        }

        // 대상: 소 (다른 엔티티도 원하면 조건 제거)
        if (!(entity instanceof Cow cow)) return;

        PotionEffect newEffect = e.getNewEffect();
        PotionEffect oldEffect = e.getOldEffect();

        /* ---------------- 실명 누적 ---------------- */
        if (newEffect != null && oldEffect != null
                && newEffect.getType() == PotionEffectType.BLINDNESS
                && oldEffect.getType() == PotionEffectType.BLINDNESS) {
            UUID cowId = cow.getUniqueId();
            if (blindnessStacking.contains(cowId)) {
                return;
            }
            PotionEffect current = cow.getPotionEffect(PotionEffectType.BLINDNESS);
            if (current != null) {
                int totalDuration = Math.min(
                        current.getDuration() + newEffect.getDuration(),
                        BLINDNESS_MAX_DURATION);
                int amp = Math.max(current.getAmplifier(), newEffect.getAmplifier());
                e.setCancelled(true);
                Bukkit.getConsoleSender().sendMessage("§7[Debug] 소 실명 누적: "
                        + current.getDuration() + " + " + newEffect.getDuration()
                        + " = " + totalDuration + "tick");
                blindnessStacking.add(cowId);
                Bukkit.getScheduler().runTaskLater(EtCetera.getInstance(), () -> {
                    cow.addPotionEffect(new PotionEffect(
                            PotionEffectType.BLINDNESS, totalDuration, amp,
                            newEffect.isAmbient(), newEffect.hasParticles(), newEffect.hasIcon()));
                    blindnessStacking.remove(cowId);
                }, 1L);
                return;
            }
        }
    }


    @EventHandler
    public void onFireTick(BlockIgniteEvent e) {
        e.setCancelled(true);
    }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) {
        e.setCancelled(true);
    }

    @EventHandler
    public void onPlayerUseNetherPortal(PlayerPortalEvent e) {
        e.setCancelled(true);
    }

    /** 쉬프트+우클릭으로 엔티티에 올라타는 것을 막는다.(어느 플러그인이 태우든 탑승 단계에서 취소) */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void cancelSneakMount(EntityMountEvent e) {
        if (e.getEntity() instanceof Player player && player.isSneaking()) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void cancelThrowItem(PlayerDropItemEvent e) {
        Item itemDrop = e.getItemDrop();
        ItemStack itemStack = itemDrop.getItemStack();
        if (!e.getPlayer().isOp()) {
            e.setCancelled(true);
        }
        // 관리자라도 검(SWORD) 아이템은 Q로 버릴 수 없다.
        if (itemStack.getType().name().endsWith("_SWORD")) {
            e.setCancelled(true);
            return;
        }
        String id = MMOItems.getID(itemStack);
        if (id == null) {
            return;
        }
//        System.out.println("id = " + id);
        if (id.startsWith("직업무기_5")) {
            e.setCancelled(true);

        }
    }

    @EventHandler
    public void cancelInteractItem(PlayerInteractEvent e) {
        if (!e.getPlayer().hasPermission("*")) {
            if (e.getClickedBlock() == null) {
                return;
            }
            if (e.getAction().equals(Action.RIGHT_CLICK_BLOCK) && e.getClickedBlock().getType().isInteractable()) {
                Material type = e.getClickedBlock().getType();
                if (isChestBlock(type)) {
                    if (!e.getPlayer().getWorld().getName().equals("adventures")) {
                        e.setCancelled(true);
                    }
                } else {
                    e.setCancelled(true);
                }
            }
        }
    }

    @EventHandler
    public void cancelChestMinecartInteract(PlayerInteractEntityEvent e) {
        if (!e.getPlayer().hasPermission("*")) {
            Entity entity = e.getRightClicked();
            EntityType type = entity.getType();
            if (type == EntityType.CHEST_MINECART || type == EntityType.HOPPER_MINECART) {
                if (!e.getPlayer().getWorld().getName().equals("adventures")) {
                    e.setCancelled(true);
                }
            }
        }
    }

    private boolean isChestBlock(Material type) {
        return type == Material.CHEST
                || type == Material.TRAPPED_CHEST
                || type == Material.ENDER_CHEST
                || type == Material.BARREL
                || type.name().contains("SHULKER_BOX");
    }

    @EventHandler
    public void onFishing(PlayerFishEvent e) {
        boolean fishing = e.getPlayer().getWorld().getName().equals("fishing");
        if (!fishing) {
            e.getPlayer().sendMessage("§c 이곳에서 낚시 하실 수 없습니다.");
            e.setCancelled(true);

            return;
        }
    }

    @EventHandler
    public void onFishing(PlayerInteractEvent e) {
        if (e.getItem() == null) {
            return;
        }
        if (e.getItem().getType().equals(Material.ENDER_PEARL)) {
            e.getPlayer().sendMessage("§c 엔더진주 사용 불가합니다.");
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void dontStomp(EntityChangeBlockEvent e) {
        Block block = e.getBlock();
        if (block.getType() == Material.FARMLAND && e.getEntity() != null) {
            e.setCancelled(true);
        }
    }


    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        Player player = e.getPlayer();
        e.setKeepInventory(true);
        if(!EtCetera.getChannelType().equalsIgnoreCase("pvp")){
            e.setDeathMessage(null);
        }
        else {
            e.setDeathMessage(ColorManager.format("§c  [ ⚔ PvP ] #FFD700"+e.getPlayer().getKiller().getName()+" #FFFFFF님께서 #FF4C4C"+e.getPlayer().getName()+"#FFFFFF 님을 처치했습니다."));
        }
        if (e.getPlayer().getWorld().getName().equals("raid")) {
            return;
        }
        int delay = 0;
        Note[] notes = {
                Note.natural(0, Note.Tone.D),   // 낮은 파
                Note.natural(0, Note.Tone.C),   // 중간 라
                Note.natural(0, Note.Tone.B),   // 높은 도
                Note.natural(0, Note.Tone.A)    // 높은 파
        };

        String[] messages = {
                "#FFD4D4D   E   A   D", "#FA9C9CD  E  A  D", "#FF5A5AD E A D", "#FF1D1DDEAD"
        };
        for (int i = 0; i < 4; i++) {
            Note note = notes[i].sharped();
            int finalI = i;
            int finalDelay = delay;
            Bukkit.getScheduler().runTaskLater(EtCetera.getInstance(), new Runnable() {
                @Override
                public void run() {
                    player.sendTitle(ColorManager.format(messages[finalI]), "§f사망하여 로비에서 부활합니다.", 0, 10, 0);
                    player.playNote(player.getLocation(), Instrument.PIANO, note);
                    player.addPotionEffect(PotionEffectType.BLINDNESS.createEffect(finalDelay, 20));

                }
            }, delay);

            delay += 5;
        }

    }

    @EventHandler
    public void cancelCraftItem(CraftItemEvent e) {
        e.setCancelled(true);
    }

    @EventHandler
    public void cancelHungerChange(FoodLevelChangeEvent e) {
        e.setCancelled(true);
    }

    @EventHandler
    public void cancelBlockPlace(BlockPlaceEvent e) {
        if (!e.getPlayer().isOp()) {
            e.setCancelled(true);
        }
    }


    @EventHandler
    public void cancelItemConsume(PlayerItemConsumeEvent e) {
        if (!e.getPlayer().isOp()) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onBlockBreak(BlockBreakEvent e) {
        if (!e.getPlayer().isOp()) {
            e.setCancelled(true);
        }
    }


}
