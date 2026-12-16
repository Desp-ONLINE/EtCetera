package org.swlab.etcetera.Convinience;

import com.binggre.mmodungeon.api.MMODungeonAPI;
import com.binggre.mmodungeon.objects.base.Dungeon;
import net.Indyuce.mmoitems.MMOItems;
import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Listener.FirstClearListener;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 레이드 챌린지 현황 GUI (/레챌). 레이드 패스처럼 3줄로 구성한다.
 * 1줄: 레이드 (클리어 여부), 2줄: 바로 아래에 이어지는 챌린지 보상, 3줄: 페이지 이동과 안내.
 * RaidReward 컬렉션에 등록된 레이드를 모두 보여 주고, RaidPlayer.cleared 기준으로 클리어 여부를 표시한다.
 */
public class RaidChallengeGui implements InventoryHolder {

    public static final int PREV_SLOT = 18;
    public static final int BACK_SLOT = 21;
    public static final int INFO_SLOT = 22;
    public static final int NEXT_SLOT = 26;

    private static final int SIZE = 27;
    private static final int PER_PAGE = 9;
    private static final int RAID_ROW = 0;
    private static final int REWARD_ROW = 9;

    private final String targetName;
    private final List<RaidEntry> raids;
    private final Set<String> cleared;
    private final int clearedCount;
    private Inventory inventory;
    private int page;
    private long lastClick;

    private record RaidEntry(String name, int dungeonId, List<String> rewards) {
    }

    private RaidChallengeGui(String targetName, List<RaidEntry> raids, Set<String> cleared) {
        this.targetName = targetName;
        this.raids = raids;
        this.cleared = cleared;
        this.clearedCount = (int) raids.stream().filter(r -> cleared.contains(r.name())).count();
    }

    /**
     * DB 조회는 비동기로 하고, 창은 메인 스레드에서 연다.
     *
     * @param viewer     창을 볼 플레이어
     * @param targetUuid 클리어 여부를 확인할 플레이어 UUID
     * @param targetName 안내에 표시할 닉네임
     */
    public static void open(Player viewer, UUID targetUuid, String targetName) {
        Bukkit.getScheduler().runTaskAsynchronously(EtCetera.getInstance(), () -> {
            List<RaidEntry> raids = new ArrayList<>();
            Set<String> cleared = new HashSet<>();
            try {
                Map<String, Integer> dungeonIds = new HashMap<>();
                for (Dungeon dungeon : MMODungeonAPI.getDungeonRepository().values()) {
                    dungeonIds.putIfAbsent(dungeon.getName(), dungeon.getId());
                }
                for (Document doc : FirstClearListener.raidFirstClearReward.find()) {
                    String name = doc.getString("id");
                    if (name == null) {
                        continue;
                    }
                    List<String> rewards = doc.getList("rewards", String.class);
                    raids.add(new RaidEntry(name, dungeonIds.getOrDefault(name, Integer.MAX_VALUE),
                            rewards == null ? List.of() : rewards));
                }
                raids.sort(Comparator.comparingInt(RaidEntry::dungeonId).thenComparing(RaidEntry::name));

                Document playerDoc = FirstClearListener.raidPlayerDocument
                        .find(new Document("uuid", targetUuid.toString())).first();
                if (playerDoc != null) {
                    List<String> list = playerDoc.getList("cleared", String.class);
                    if (list != null) {
                        cleared.addAll(list);
                    }
                }
            } catch (Exception ex) {
                System.out.println("[RaidChallenge] GUI 데이터 조회 실패 (" + targetName + ")");
                ex.printStackTrace();
                Bukkit.getScheduler().runTask(EtCetera.getInstance(),
                        () -> viewer.sendMessage("§c 레이드 챌린지 정보를 불러오지 못했습니다. 잠시 후 다시 시도해 주세요."));
                return;
            }

            Bukkit.getScheduler().runTask(EtCetera.getInstance(), () -> {
                if (viewer.isOnline()) {
                    viewer.openInventory(new RaidChallengeGui(targetName, raids, cleared).getInventory());
                }
            });
        });
    }

    /** 연타 방지 (300ms). 클릭을 처리해도 되면 true. */
    public boolean tryClick() {
        long now = System.currentTimeMillis();
        if (now - lastClick < 300) {
            return false;
        }
        lastClick = now;
        return true;
    }

    private int maxPage() {
        return Math.max(0, (raids.size() - 1) / PER_PAGE);
    }

    public void prevPage() {
        if (page > 0) {
            page--;
            render();
        }
    }

    public void nextPage() {
        if (page < maxPage()) {
            page++;
            render();
        }
    }

    @Override
    public @NotNull Inventory getInventory() {
        if (inventory == null) {
            inventory = Bukkit.createInventory(this, SIZE,
                    "레이드 챌린지 (" + clearedCount + "/" + raids.size() + ")");
            render();
        }
        return inventory;
    }

    private void render() {
        inventory.clear();
        ItemStack empty = filler(Material.GRAY_STAINED_GLASS_PANE);
        ItemStack bottom = filler(Material.BLACK_STAINED_GLASS_PANE);

        for (int col = 0; col < PER_PAGE; col++) {
            int index = page * PER_PAGE + col;
            if (index < raids.size()) {
                RaidEntry raid = raids.get(index);
                inventory.setItem(RAID_ROW + col, buildRaidItem(raid));
                inventory.setItem(REWARD_ROW + col, buildRewardItem(raid));
            } else {
                inventory.setItem(RAID_ROW + col, empty);
                inventory.setItem(REWARD_ROW + col, empty);
            }
        }

        for (int slot = 18; slot < SIZE; slot++) {
            inventory.setItem(slot, bottom);
        }
        if (page > 0) {
            inventory.setItem(PREV_SLOT, buildNamed(Material.ARROW, "§f 이전 레이드 보기 §7(" + page + "/" + (maxPage() + 1) + ")"));
        }
        if (page < maxPage()) {
            inventory.setItem(NEXT_SLOT, buildNamed(Material.ARROW, "§f 다음 레이드 보기 §7(" + (page + 2) + "/" + (maxPage() + 1) + ")"));
        }
        inventory.setItem(BACK_SLOT, buildNamed(Material.BARRIER, "§c 이전 페이지"));
        inventory.setItem(INFO_SLOT, buildInfoItem());
    }

    // 1줄: 레이드 아이콘. 클리어하면 초록, 아니면 빨강 유리판.
    private ItemStack buildRaidItem(RaidEntry raid) {
        boolean done = cleared.contains(raid.name());
        ItemStack item = new ItemStack(done ? Material.LIME_STAINED_GLASS_PANE : Material.RED_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        meta.setDisplayName((done ? "§a " : "§c ") + raid.name());
        meta.setLore(List.of(
                "",
                done ? "§a 이 레이드의 챌린지를 클리어하셨습니다." : "§c 아직 이 레이드의 챌린지를 클리어하지 않으셨습니다.",
                "",
                done ? "§7§o 아래 챌린지 보상을 이미 받으셨습니다."
                        : "§7§o 혼자 입장해 한 번도 쓰러지지 않고 클리어하면 아래 보상을 받으실 수 있습니다."
        ));
        item.setItemMeta(meta);
        return item;
    }

    // 2줄: 레이드 바로 아래에 이어지는 보상. 첫 번째 보상 아이템을 그대로 보여 주고, 보상이 여러 개면 로어에 모두 적는다.
    private ItemStack buildRewardItem(RaidEntry raid) {
        boolean done = cleared.contains(raid.name());
        ItemStack item = null;
        if (!raid.rewards().isEmpty()) {
            item = rewardItem(raid.rewards().get(0));
        }
        if (item == null) {
            item = new ItemStack(Material.CHEST);
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.add("§7 > " + raid.name() + " 챌린지 보상");
        if (raid.rewards().isEmpty()) {
            lore.add("§7 ㄴ> 등록된 보상이 없습니다.");
        }
        for (String reward : raid.rewards()) {
            lore.add("§7 ㄴ> §f" + rewardText(reward));
        }
        lore.add("");
        lore.add(done ? "§a 이미 받으신 보상입니다." : "§c 아직 받지 않으신 보상입니다.");
        meta.setDisplayName(done ? "§a 챌린지 보상" : "§e 챌린지 보상");
        meta.setLore(lore);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        item.setItemMeta(meta);
        return item;
    }

    private static ItemStack rewardItem(String reward) {
        String[] split = reward.split(":");
        if (split.length < 3) {
            return null;
        }
        try {
            ItemStack item = MMOItems.plugin.getItem(split[0], split[1]);
            if (item != null) {
                item.setAmount(Math.max(1, Math.min(64, Integer.parseInt(split[2]))));
            }
            return item;
        } catch (Exception ignored) {
            return null;
        }
    }

    // "TYPE:ID:개수" 를 "아이템 이름 x개수" 로 바꾼다. 아이템을 찾지 못하면 ID 를 그대로 쓴다.
    private static String rewardText(String reward) {
        String[] split = reward.split(":");
        if (split.length < 3) {
            return reward;
        }
        String name = split[1];
        try {
            ItemStack item = MMOItems.plugin.getItem(split[0], split[1]);
            if (item != null && item.getItemMeta() != null && item.getItemMeta().hasDisplayName()) {
                name = item.getItemMeta().getDisplayName();
            }
        } catch (Exception ignored) {
        }
        return name + " §fx" + split[2];
    }

    private ItemStack buildInfoItem() {
        ItemStack item = new ItemStack(Material.OAK_SIGN);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName("§c 레이드 챌린지란?");
            meta.setLore(List.of(
                    "",
                    "§f - 노멀 이상 난이도의 주간 레이드에 §c혼자 입장§f해서 한 번도 쓰러지지 않고 §a클리어§f하면 추가 보상을 받으실 수 있습니다.",
                    "§f - 레이드마다 한 번씩만 받으실 수 있습니다.",
                    "",
                    "§f " + targetName + " §7님의 진행도는 §a" + clearedCount + "§7/§f" + raids.size() + " §7입니다."
            ));
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack buildNamed(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack filler(Material material) {
        ItemStack filler = new ItemStack(material);
        ItemMeta meta = filler.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(" ");
            filler.setItemMeta(meta);
        }
        return filler;
    }
}
