package org.swlab.etcetera.Listener;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmodungeon.api.DungeonClearEvent;
import com.binggre.mmodungeon.api.DungeonFailedEvent;
import com.binggre.mmodungeon.api.DungeonJoinEvent;
import com.binggre.mmodungeon.api.DungeonRewardRoomEnterEvent;
import com.binggre.mmodungeon.api.DungeonQuitEvent;
import com.binggre.mmodungeon.objects.PlayerClearLog;
import com.binggre.mmodungeon.objects.PlayerDungeon;
import com.binggre.mmodungeon.objects.enums.RaidDifficulty;
import com.binggre.velocitysocketclient.VelocityClient;
import com.binggre.velocitysocketclient.listener.BroadcastStringVelocityListener;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.UpdateOptions;
import com.mongodb.client.model.Updates;
import io.lumine.mythic.api.MythicPlugin;
import io.lumine.mythic.api.MythicProvider;
import io.lumine.mythic.api.adapters.AbstractEntity;
import io.lumine.mythic.api.mobs.MobManager;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.bukkit.events.MythicDamageEvent;
import io.lumine.mythic.core.mobs.ActiveMob;
import io.lumine.mythic.core.skills.auras.AuraRegistry;
import io.lumine.mythic.lib.api.player.MMOPlayerData;
import org.bson.Document;
import org.example.dople.iDEParty.object.PartyMember;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.swlab.etcetera.Database.DatabaseRegister;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Repositories.RaidCoinRepository;
import org.swlab.etcetera.Repositories.StarEnergyRepository;
import org.swlab.etcetera.Repositories.WeeklyRaidLimitRepository;
import org.swlab.etcetera.Util.CommandUtil;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


public class DungeonListener implements Listener {

    // 이벤트 종료: false 이면 알림과 재입장 쿨타임이 꺼진다
    private static final boolean FIRST_CLEAR_EVENT_ENABLED = false;
    private static final int FIRST_CLEAR_EVENT_RAID_ID = 118;
    private static final long FIRST_CLEAR_REJOIN_COOLDOWN_MILLIS = Duration.ofMinutes(5).toMillis();
    // 레이드를 열 수 있는 채널이 여러 개라 채널 이동으로 우회하지 못하도록 Mongo 에 저장한다
    private static final String FIRST_CLEAR_COOLDOWN_COLLECTION = "FirstClearEventCooldown";

    private List<Integer> jinRegionCommandersDungeonID = new ArrayList<Integer>(Arrays.asList(13, 14, 15));

    private static final int WEEKLY_LIMIT_MIN_DUNGEON_ID = 100;
    private static final int WEEKLY_LIMIT_MAX_DUNGEON_ID = 300;
    private static final List<Integer> WEEKLY_LIMIT_EXCLUDED_DUNGEON_IDS = Arrays.asList();

    // 퍼스트 클리어 이벤트의 알림과 재입장 쿨타임은 노멀 난이도에만 적용한다
    private boolean isFirstClearEventRaid(int dungeonID, RaidDifficulty difficulty) {
        return FIRST_CLEAR_EVENT_ENABLED && dungeonID == FIRST_CLEAR_EVENT_RAID_ID && difficulty == RaidDifficulty.NORMAL;
    }

    private boolean isWeeklyLimitedRaid(int dungeonID, RaidDifficulty difficulty) {
        if (WEEKLY_LIMIT_EXCLUDED_DUNGEON_IDS.contains(dungeonID)) {
            return false;
        }
        return dungeonID >= WEEKLY_LIMIT_MIN_DUNGEON_ID && dungeonID <= WEEKLY_LIMIT_MAX_DUNGEON_ID;
    }

    private HashMap<Player, LocalDateTime> firstClearCooldown = new HashMap<>();


//    @EventHandler
//    public void onDungeonCooldown(DungeonJoinEvent e) {
//
//        if (e.getDungeon().getId() == 117) {
//            LocalDateTime localDateTime = LocalDateTime.now();
//
//            for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
//                Player player = playerDungeon.toPlayer();
//
//                if (firstClearCooldown.get(player) == null) {
//                    firstClearCooldown.put(player, localDateTime);
//                } else {
//                    LocalDateTime joinedTime = firstClearCooldown.get(player);
//
//                    long minutes = Duration.between(joinedTime, localDateTime).toMinutes();
//
//                    if (minutes < 5) {
//                        player.sendMessage("§c 퍼스트 클리어 이벤트에 의한 쿨타임(5분) 이 존재합니다. 남은 시간: 약 §f" + (5 - minutes) + "§c분");
//                        e.setCancelled(true);
//                    }
//                }
//            }
//
//
//        }
//
//
//    }

    // 스킬 쿨타임 초기화는 실패로 끝난 레이드에서도 동작해야 하므로 던전 종료 이벤트 기준을 유지한다
    @EventHandler
    public void onDungeonClear(DungeonClearEvent e) {
        for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
            Player player = playerDungeon.toPlayer();
            if (player == null) {
                continue;
            }
            MMOPlayerData mmoPlayerData = MMOPlayerData.get(player.getUniqueId());
            mmoPlayerData.getCooldownMap().clearAllCooldowns();
        }
    }

    // 레이드 코인 보상은 보상방 진입 이벤트 기준으로 지급한다 (상자 미수령/확률 보상 없음 케이스 포함)
    @EventHandler
    public void onRaidCoinReward(DungeonRewardRoomEnterEvent e) {
        // 챌린지 모드 클리어는 레이드 챌린지 판정용으로만 이벤트가 온다 (보상·집계 대상 아님)
        if (e.isChallenge()) {
            return;
        }
        // 이지 난이도는 레이드 코인 미지급 (노멀 이상만)
        if (!e.isNormalOrAbove()) {
            return;
        }
        List<PlayerDungeon> playerDungeons = e.getPlayerDungeons();
        if (playerDungeons.size() > 1) {
            return;
        }
        String raidName = e.getDungeonRoom().getParent().getName();
        for (PlayerDungeon playerDungeon : playerDungeons) {
            Player player = playerDungeon.toPlayer();
            if (player == null) {
                continue;
            }
            boolean a = RaidCoinRepository.getInstance().giveNormalReward(player, raidName);
            boolean b = RaidCoinRepository.getInstance().giveSpecialReward(player, raidName);
            boolean c = RaidCoinRepository.getInstance().givePremiumReward(player, raidName);
            if (a || b || c) {
                RaidCoinRepository.getInstance().updateUserRaidData(player, raidName);
            }
        }
    }

    // 별의 기운: 레이드별 설정 수치를 보상방에 진입한 파티원 수로 나누어 지급한다.
    // 클리어 직후 접속 종료한 인원도 받아야 하므로 Player 객체 없이 DB에 바로 적립한다.
    @EventHandler
    public void onStarEnergyReward(DungeonRewardRoomEnterEvent e) {
        // 챌린지 모드 클리어는 레이드 챌린지 판정용으로만 이벤트가 온다 (보상·집계 대상 아님)
        if (e.isChallenge()) {
            return;
        }
        if (!StarEnergyRepository.isEarnable()) {
            return;
        }
        // 난이도별 배율 적용 (이지 0%, 노멀 80%, 하드 130%)
        List<PlayerDungeon> playerDungeons = new ArrayList<>(e.getPlayerDungeons());
        int share = StarEnergyRepository.getInstance().getShareAmount(e.getDungeonRoom().getParent().getId(), e.getDifficulty(), playerDungeons.size());
        if (share <= 0) {
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(EtCetera.getInstance(), () -> {
            for (PlayerDungeon playerDungeon : playerDungeons) {
                String uuid = playerDungeon.getId().toString();
                int added = StarEnergyRepository.getInstance().addAmount(uuid, playerDungeon.getNickname(), share);
                int total = StarEnergyRepository.getInstance().getAmount(uuid);
                Bukkit.getScheduler().runTask(EtCetera.getInstance(), () -> {
                    Player player = Bukkit.getPlayer(playerDungeon.getId());
                    if (player == null) {
                        return;
                    }
                    if (added <= 0) {
                        player.sendMessage("§b    [ 별의 기운 ]§c 최대 보유량(" + StarEnergyRepository.MAX_AMOUNT + ")에 도달하여 별의 기운을 획득하지 못했습니다.");
                    } else if (added < share) {
                        player.sendMessage("§b    [ 별의 기운 ]§f 별의 기운 §b" + added + "§f 획득 §7(최대 보유량 초과로 " + (share - added) + " 소멸) §f보유: §b" + total + "§f/" + StarEnergyRepository.MAX_AMOUNT);
                    } else {
                        player.sendMessage("§b    [ 별의 기운 ]§f 별의 기운 §b" + added + "§f 획득 §7(" + e.getDifficulty().getName() + ", " + playerDungeons.size() + "인 분배) §f보유: §b" + total + "§f/" + StarEnergyRepository.MAX_AMOUNT);
                    }
                });
            }
        });
    }

    // 주간 클리어 횟수는 난이도(이지 포함)와 무관하게 집계한다.
    // 보상방 진입 이벤트 기준으로 집계한다. DungeonClearEvent 는 stop() 시점에 발생해서
    // 상자 보상을 안 받고 먼저 나간 인원이 목록에서 빠지므로 카운트가 누락된다.
    @EventHandler
    public void onWeeklyRaidClear(DungeonRewardRoomEnterEvent e) {
        // 챌린지 모드 클리어는 레이드 챌린지 판정용으로만 이벤트가 온다 (보상·집계 대상 아님)
        if (e.isChallenge()) {
            return;
        }
        if (!isWeeklyLimitedRaid(e.getDungeonRoom().getParent().getId(), e.getDifficulty())) {
            return;
        }
        for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
            Player player = playerDungeon.toPlayer();
            if (player == null) {
                // 클리어 직후 접속 종료한 인원도 카운트는 누락되면 안 됨
                int clearCount = WeeklyRaidLimitRepository.getInstance().incrementClearCount(playerDungeon.getId().toString(), playerDungeon.getNickname());
                System.out.println("[주간레이드] 오프라인 카운트: " + playerDungeon.getNickname() + " -> " + clearCount + "회");
                continue;
            }
            int clearCount = WeeklyRaidLimitRepository.getInstance().incrementClearCount(player);
            player.sendMessage("§e    [ 주간 레이드 ]§f 금주 레이드 클리어 횟수: §6" + clearCount + "§f/" + WeeklyRaidLimitRepository.MAX_WEEKLY_CLEAR + " §7(매주 월요일 자정 초기화)");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDungeonEnter(DungeonJoinEvent e) {
        Integer dungeonID = e.getDungeon().getId();
        boolean joinable = true;
        // 챌린지 모드(보상 없음)는 입장 횟수/주간 제한 없이 입장할 수 있다
        boolean challenge = e.isChallenge();

        if (!challenge && isWeeklyLimitedRaid(dungeonID, e.getDifficulty())) {
            List<String> loadingPlayers = new ArrayList<>();
            List<String> limitedPlayers = new ArrayList<>();
            for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
                Player player = playerDungeon.toPlayer();
                if (!WeeklyRaidLimitRepository.getInstance().isLoaded(player)) {
                    loadingPlayers.add(player.getName());
                } else if (!WeeklyRaidLimitRepository.getInstance().canEnter(player)) {
                    limitedPlayers.add(player.getName());
                }
            }
            if (!loadingPlayers.isEmpty()) {
                e.setCancelMessage("§c 주간 레이드 데이터를 로드중입니다. 잠시 후 다시 시도해주세요: §f" + String.join(", ", loadingPlayers));
                e.setCancelled(true);
                return;
            }
            if (!limitedPlayers.isEmpty()) {
                e.setCancelMessage("§c 금주 레이드 클리어 횟수(주 " + WeeklyRaidLimitRepository.MAX_WEEKLY_CLEAR + "회)를 모두 소진한 인원이 있습니다: §f" + String.join(", ", limitedPlayers) + " §7(매주 월요일 자정 초기화)");
                e.setCancelled(true);
                return;
            }
        }

//        if(dungeonID == 114 || dungeonID == 109){
//            for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
//                PlayerClearLog exKanaloaClearLog = playerDungeon.getClearLog(114);
//                PlayerClearLog kanaloaClearLog = playerDungeon.getClearLog(109);
//
//                if(!exKanaloaClearLog.isJoinableDate()){
//                    joinable = false;
//                }
//                if(!kanaloaClearLog.isJoinableDate()){
//                    joinable = false;
//                }
//            }
//            if (!joinable) {
//                e.setCancelMessage("§c 이미 금주에 카날로아 레이드를 완료하셨습니다.");
//                e.setCancelled(true);
//                return;
//            }
//        }
        if (!challenge && (dungeonID == 800 || dungeonID == 801)) {
            for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
                PlayerClearLog exKanaloaClearLog = playerDungeon.getClearLog(800);
                PlayerClearLog kanaloaClearLog = playerDungeon.getClearLog(801);

                if (!exKanaloaClearLog.isJoinableDate()) {
                    joinable = false;
                }
                if (!kanaloaClearLog.isJoinableDate()) {
                    joinable = false;
                }
            }
            if (!joinable) {
                e.setCancelMessage("§c 이미 금주에 그랜드 워든 레이드를 완료하셨습니다.");
                e.setCancelled(true);
                return;
            }
        }

        if (!challenge && jinRegionCommandersDungeonID.contains(dungeonID)) {
            for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
                for (Integer i : jinRegionCommandersDungeonID) {
                    PlayerClearLog clearLog = playerDungeon.getClearLog(i);
                    if (!clearLog.isJoinableDate()) {
                        joinable = false;
                    }
                }
            }
            if (!joinable) {
                e.setCancelMessage("§c 이미 진 레기온의 군단장 레이드를 오늘 플레이 하셨습니다.");
                e.setCancelled(true);
                return;
            }
        }


        // 다른 입장 조건을 모두 통과한 뒤에 검사해야 입장하지 못한 파티에 쿨타임이 걸리지 않는다
        if (!e.isCancelled() && isFirstClearEventRaid(dungeonID, e.getDifficulty())) {
            String cooldownMessage = findFirstClearCooldownMessage(e);
            if (cooldownMessage != null) {
                e.setCancelMessage(cooldownMessage);
                e.setCancelled(true);
                return;
            }
            recordFirstClearCooldown(e);
        }

        if (!e.isCancelled()) {
            for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
                Player player = playerDungeon.toPlayer();
                sendEnterMessage(dungeonID, player);
            }
        }


        // 메시지 출력부


    }

    private MongoCollection<Document> getFirstClearCooldownCollection() {
        return DatabaseRegister.getInstance().getMongoDatabase().getCollection(FIRST_CLEAR_COOLDOWN_COLLECTION);
    }

    private String findFirstClearCooldownMessage(DungeonJoinEvent e) {
        List<String> uuids = new ArrayList<>();
        for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
            uuids.add(playerDungeon.getId().toString());
        }
        Map<String, Long> joinedAtByUuid = new HashMap<>();
        for (Document document : getFirstClearCooldownCollection().find(Filters.in("_id", uuids))) {
            joinedAtByUuid.put(document.getString("_id"), document.getLong("joinedAt"));
        }

        long now = System.currentTimeMillis();
        List<String> waitingPlayers = new ArrayList<>();
        for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
            Long joinedAt = joinedAtByUuid.get(playerDungeon.getId().toString());
            if (joinedAt == null) {
                continue;
            }
            long remainingMillis = FIRST_CLEAR_REJOIN_COOLDOWN_MILLIS - (now - joinedAt);
            if (remainingMillis > 0) {
                long remainingSeconds = (remainingMillis + 999) / 1000;
                waitingPlayers.add(playerDungeon.getNickname() + " " + (remainingSeconds / 60) + "분 " + (remainingSeconds % 60) + "초");
            }
        }
        if (waitingPlayers.isEmpty()) {
            return null;
        }
        return "§6[퍼스트 클리어] §c입장 후 5분이 지나야 다시 입장하실 수 있습니다. §7(" + String.join(", ", waitingPlayers) + ")";
    }

    private void recordFirstClearCooldown(DungeonJoinEvent e) {
        MongoCollection<Document> collection = getFirstClearCooldownCollection();
        long now = System.currentTimeMillis();
        for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
            collection.updateOne(Filters.eq("_id", playerDungeon.getId().toString()),
                    Updates.set("joinedAt", now), new UpdateOptions().upsert(true));
        }
    }

    // 야누스(118) 퍼스트 클리어 이벤트: 노멀 난이도 클리어만 인정하고 보상 없는 챌린지 모드는 인정하지 않는다.
    // 보상방 진입 시점의 명단을 써야 상자를 받지 않고 먼저 나간 파티원도 빠지지 않는다.
    @EventHandler
    public void onFirstClearEventRaidClear(DungeonRewardRoomEnterEvent e) {
        if (e.isChallenge() || !isFirstClearEventRaid(e.getDungeonRoom().getParent().getId(), e.getDifficulty())) {
            return;
        }
        List<String> nicknames = new ArrayList<>();
        for (PlayerDungeon playerDungeon : e.getPlayerDungeons()) {
            nicknames.add(playerDungeon.getNickname());
            Player player = playerDungeon.toPlayer();
            if (player != null) {
                player.sendMessage("§6[퍼스트 클리어] §f파티원 중 대표자 한 분께서 고객센터를 통해 문의하셔야 정상 처리 됩니다.");
            }
        }

        String line = "§3§n                                                                                 §r";
        List<String> messages = List.of(line, "",
                "§6[퍼스트 클리어] §f낮과 밤의 균형을 맞춘 파티가 등장했습니다.",
                "§7 클리어 파티: " + String.join(", ", nicknames),
                line);
        for (String message : messages) {
            Bukkit.broadcastMessage(message);
            VelocityClient.getInstance().getConnectClient().send(BroadcastStringVelocityListener.class, message);
        }
    }

    public void sendEnterMessage(Integer dungeonID, Player player) {
        switch (dungeonID) {
            case 1:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#929292    오염된 땅의 주인, 티쿠스의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 티쿠스의 회전 공격은 강력합니다. 회전 공격을 조심하세요."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 티쿠스는 그의 수하들을 소환합니다. 그의 수하들을 처치하면서 티쿠스를 처치하세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#FF7070  ~  오염된 땅  ~"), ColorManager.format("§7§o 쥐의 왕, 티쿠스"));
                break;
            case 2:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#99F7FF    푸른 정화된 땅, 운디네의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 운디네의 광선 공격은 최대 체력의 고정 데미지를 받습니다. 조심하세요."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 운디네는 가끔 하늘을 날아오릅니다. 원거리 공격으로 대체하세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#99F7FF  ~  푸른 정화된 땅  ~"), ColorManager.format("§7§o 청정의 용, 운디네"));
                break;
            case 3:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#9AFF99    엘프 반군의 수장, 베로니카의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 베로니카는 남은 체력이 66% 일 때부터 더 강력한 공격을 시전합니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 베로니카는 자연의 힘을 받아 곰으로 변신하기도 합니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#99F7FF  ~  엘프 반군 은거지  ~"), ColorManager.format("§7§o 엘프 반군의 수장, 베로니카"));
                break;
            case 4:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#864B1B    흑심을 가진 주술사, 엘더 샤먼의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 엘더 샤먼은 남은 체력이 60% 일 때 세뇌된 베로니카를 소환합니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 엘더 샤먼은 가끔 토템을 소환합니다. 토템을 파괴하여 공략에 성공하세요!"));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#864B1B  ~  주술사의 동굴  ~"), ColorManager.format("§7§o 흑심을 가진 주술사, 엘더 샤먼"));
                break;
            case 5:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#9B6C3F    사막의 와이번, 질란트의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 질란트의 패턴은 단조롭습니다. 그의 패턴 전 모션을 보고 피해보세요."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 질란트의 내려 찍기 데미지는 매우 강력합니다. 주의하세요!"));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#9B6C3F  ~  와이번의 지하 동굴  ~"), ColorManager.format("§7§o 사막의 와이번, 질란트"));
                break;
            case 6:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#D76B56    반란의 마음으로 만들어진 기계, KRM-100의 개발지로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] KRM-100의 화염을 뿌리는 공격은 데미지가 강력합니다. 주의하세요!"));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] KRM-100의 내려 찍기 데미지는 매우 강력합니다. 주의하세요!"));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#D76B56  ~  아크바르의 개발지  ~"), ColorManager.format("§7§o 거대 기계, KRM-100"));
                break;
            case 7:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#4E2B5A    공허의 존재, 페르세포네의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 페르세포네는 3개의 페이즈로 이루어져 있습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 페르세포네는 변신 중 무적입니다. 데미지를 가할 수 있는 타이밍을 잘 잡아보세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#4E2B5A  ~  공허의 영역  ~"), ColorManager.format("§7§o 공허의 존재, 페르세포네"));
                break;
            case 8:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#3690D9    뇌전의 기사, 페룬의 영역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 페룬은 번개를 이용해 매우 빠른 이동을 하는 스킬을 가지고 있습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 페룬은 도끼를 던진 후 매우 빠른 속도로 이동한 후 여러분을 타격합니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#3690D9  ~  뇌전의 영역  ~"), ColorManager.format("§7§o 뇌전의 기사, 페룬"));
                break;
            case 13:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#FF7070    흑영의 군단장, 칼리드의 성역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 진 칼리드는 즉사 패턴을 가진 레이드 보스입니다. 즉사 패턴 시전 시 무적을 통해 살아남으세요."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 진 칼리드는 매우 빠른 기동력을 가진 레이드 보스입니다. 스턴과 무력화를 이용해 처치해보세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#FF7070  ~  군단장의 성역  ~"), ColorManager.format("§7§o 흑영의 군단장, 진 칼리드"));
                break;
            case 14:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#57995B    녹풍의 군단장, 알타이르의 성역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 진 알타이르는 원거리에서 계속해서 화살을 발사하는 레이드 보스입니다. 기동력을 활용해 그의 화살을 피해 처치하세요."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 진 알타이르는 공격 시 마다 구르기를 통해 여러분의 스킬을 회피합니다. 스턴과 무력화를 이용해 처치해보세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#57995B  ~  군단장의 성역  ~"), ColorManager.format("§7§o 녹풍의 군단장, 진 알타이르"));
                break;
            case 15:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#661529    적염의 군단장, 카인의 성역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 진 카인은 대부분의 공격이 근접 공격입니다. 원거리에서 주로 전투하는 경우가 좋습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 진 카인의 스킬은 한 방 한 방이 강력합니다. 스킬 회피에 집중하세요!"));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#661529  ~  군단장의 성역  ~"), ColorManager.format("§7§o 적염의 군단장, 진 카인"));
                break;
            case 109:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#7C4557    공허의 대제, 카날로아의 성역으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 카날로아는 특정 체력에 도달할 때 마다 중앙으로 이동한 후 맵에 공허의 구를 발사합니다. 이 때, 카날로아는 무적입니다. 피하는데에 집중하세요."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 카날로아는 그의 본체의 정육면체의 구체와 함께 합니다. 정육면체의 공격은 매우 강력하니 주의하세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#7C4557  ~  공허의 중심  ~"), ColorManager.format("§7§o 공허의 대제, 카날로아"));
                break;
            case 110:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#20314F    까마귀의 기사, 레이븐의 전장으로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 레이븐은 특정 체력에 도달했을 때, 그의 용, 파프니르를 소환합니다. 함께 처치해야 합니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 파프니르의 화염 공격은 매우 강력하지만 시전하는 데에 시간이 꽤나 소요됩니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#20314F  ~  흑기사의 전장  ~"), ColorManager.format("§7§o 까마귀의 기사, 레이븐"));
                break;
            case 111:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#20314F    레기온의 군단장들이 등장했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 레기온의 군단장들이 각 성역을 벗어났기에 비교적 약해져 있습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 카인을 처치해야 다른 군단장들을 타격할 수 있습니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#20314F  ~  죽음의 전장  ~"), ColorManager.format("§7§o 레기온의 군단장들"));
                break;
            case 112:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#AC4141    화염 동굴의 거대 괴수, 바실리스크의 동굴로 진입했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 바실리스크는 여러분을 공격하다 지칩니다. 이 때만 데미지를 받습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 용암에 빠지면 최대 체력의 10% 고정 데미지를 받습니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#AC4141  ~  화염의 동굴  ~"), ColorManager.format("§7§o 거대 괴수, 바실리스크"));
                break;
            case 113:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#20314F    탑의 대제, 레기온이 등장했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 레기온의 총 군단장을 먼저 처치해야 그를 처치할 수 있습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 레기온은 가끔 맵에 레이저를 발사합니다. 이 레이저는 고정 데미지를 가하니 주의하세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#20314F  ~  레기온의 성역  ~"), ColorManager.format("§7§o 탑의 대제, 레기온"));
                break;
            case 114:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#7C4557    더 강해진 공허의 대제, 익스트림 카날로아가 등장했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 이전의 카날로아보다 많은 페이즈가 존재합니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 카날로아의 구체가 발사하는 투사체는 매우 강력하니, 조심하세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#7C4557  ~  공허의 더 깊은 곳  ~"), ColorManager.format("§7§o 공허의 대제, 익스트림 카날로아"));
                break;
            case 115:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#80A1B1    영겁의 시간 속에 갇힌 마법사, 크로나크가 등장했습니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 크로나크의 공격에 맞으면 영겁 수치가 오르며, 150에 도달하면 실패처리 됩니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 크로나크는 정오/황혼/자정 3페이즈가 존재하며, 자정에는 강력한 패턴인 큐브가 소환됩니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#80A1B1  ~  무한한 영겁의 시간 속  ~"), ColorManager.format("§7§o 영겁에 봉인된 마법사, 크로나크"));
                break;
            case 116:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#D26B39    최종 병기, KRM-EX가 등장합니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] KRM-716을 처치한 후에, KRM-EX를 처치할 수 있습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] KRM-716과 EX 합쳐 총 6개의 페이즈가 존재합니다."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#D26B39  ~  병기 제작소  ~"), ColorManager.format("§7§o 최종 병기, KRM-EX"));
                break;
            case 117:
                player.sendMessage("");
                player.sendMessage(ColorManager.format("#FFF678    빛의 선봉장이자 기사단장, 아르카디엘이 등장합니다. "));
                player.sendMessage(ColorManager.format(""));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 1 ] 아르카디엘은 체력 분기조차 없는 단일 페이즈이며, 20%의 데미지 감소 효과를 지니고 있습니다."));
                player.sendMessage(ColorManager.format("§7§o        [ RAID TIP 2 ] 아르카디엘의 석상의 메시지에 맞춰, 박자에 맞게 파훼해보세요."));
                player.sendMessage("");
                player.sendTitle(ColorManager.format("#FFF678  ~  빛의 휴역  ~"), ColorManager.format("§7§o 빛의 기사단장, 아르카디엘"));
                break;
        }
    }


    @EventHandler
    public void onDungeonQuit(DungeonFailedEvent e) {
        List<PlayerDungeon> playerDungeons = e.getPlayerDungeons();
        for (PlayerDungeon playerDungeon : playerDungeons) {
            Player player = playerDungeon.toPlayer();
            CommandUtil.runCommandAsOP(player, "spawn");
            MMOPlayerData mmoPlayerData = MMOPlayerData.get(player.getUniqueId());
            mmoPlayerData.getCooldownMap().clearAllCooldowns();
            e.setCancelledAmount(true);
        }

    }

    // 아르카디엘(117) 클리어 전체 공지 비활성화 (주간 제한 레이드로 전환됨)
    // @EventHandler
    public void onRaidFirstClear(DungeonClearEvent e) {
        if (e.getDungeonRoom().getParent().getId() == 117 && e.isClearCondition()) {
            String emptyMessage = "§3§n                                                                                 §r";

            String message = ColorManager.format("        &#FFFFFF빛&#FFFEF0의 &#FFFCD2기&#FFFBC3사&#FFFAB4단&#FFF9A5장&#FFF896, &#FFF678아&#FFE678르&#FFD778카&#FFC778디&#FFB778엘&#FFA778의 &#FF8878심&#FF7878사&#FF8787를 &#FFA5A5통&#FFB4B4과&#FFC3C3했&#FFD2D2습&#FFE1E1니&#FFF0F0다&#FFFFFF.");
            String parties = "§7 처치 파티: ";
            if(e.getParty() == null){

            } else {
                List<PartyMember> members = e.getParty().getMembers();
                int size = members.size();
                int i = 0;

                for (PartyMember member : members) {
                    i++;
                    if (i != size) {
                        parties += member.getName() + ", ";
                    } else {
                        parties += member.getName();
                    }

                }


            }
            Bukkit.broadcastMessage(emptyMessage);
            Bukkit.broadcastMessage("");
            Bukkit.broadcastMessage(message);
            Bukkit.broadcastMessage(parties);
            Bukkit.broadcastMessage(emptyMessage);


            VelocityClient.getInstance().getConnectClient().send(BroadcastStringVelocityListener.class, emptyMessage);
            VelocityClient.getInstance().getConnectClient().send(BroadcastStringVelocityListener.class, "");
            VelocityClient.getInstance().getConnectClient().send(BroadcastStringVelocityListener.class, message);
            VelocityClient.getInstance().getConnectClient().send(BroadcastStringVelocityListener.class, parties);
            VelocityClient.getInstance().getConnectClient().send(BroadcastStringVelocityListener.class, emptyMessage);



        }
    }

}

