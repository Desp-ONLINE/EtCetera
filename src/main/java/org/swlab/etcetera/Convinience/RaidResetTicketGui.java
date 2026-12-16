package org.swlab.etcetera.Convinience;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmodungeon.api.MMODungeonAPI;
import com.binggre.mmodungeon.objects.PlayerClearLog;
import com.binggre.mmodungeon.objects.PlayerDungeon;
import com.binggre.mmodungeon.objects.base.Dungeon;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.Repositories.WeeklyRaidLimitRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 선택 레이드 초기화권 GUI.
 * 초기화권 숫자만큼 이미 클리어한 주간 레이드를 고르고, 사용 버튼을 누르면 고른 레이드를 초기화한다.
 * 1줄: 정보(4), 2줄: 레이드 목록(9~17), 3줄: 이전(18)/사용(22)/다음(26).
 */
public class RaidResetTicketGui implements InventoryHolder {

    public static final int INFO_SLOT = 4;
    public static final int RAID_START_SLOT = 9;
    public static final int PER_PAGE = 9;
    public static final int PREV_SLOT = 18;
    public static final int CONFIRM_SLOT = 22;
    public static final int NEXT_SLOT = 26;
    private static final int SIZE = 27;

    // 파스텔톤 팔레트
    private static final String PASTEL_YELLOW = "#FDFFB6";
    private static final String PASTEL_RED = "#FFADAD";
    private static final String PASTEL_PEACH = "#FFD6A5";
    private static final String PASTEL_BLUE = "#A5D8FF";
    private static final String SOFT_WHITE = "#EDEDED";
    private static final String SOFT_GRAY = "#C9C9C9";
    private static final String DIM_GRAY = "#9E9E9E";

    public record RaidEntry(int dungeonId, String name, boolean locked) {
    }

    private final String ticketId;
    private final int selectCount;
    private final List<RaidEntry> raids;
    private final Set<Integer> selected = new LinkedHashSet<>();
    private Inventory inventory;
    private int page;
    private long lastClick;
    private boolean used;

    public RaidResetTicketGui(String ticketId, int selectCount, PlayerDungeon playerDungeon) {
        this.ticketId = ticketId;
        this.selectCount = selectCount;
        this.raids = collectRaids(playerDungeon);
    }

    // 활성화된 주간 레이드 목록. 재입장 대기 중(이미 클리어)인 레이드만 고를 수 있다.
    private static List<RaidEntry> collectRaids(PlayerDungeon playerDungeon) {
        List<RaidEntry> result = new ArrayList<>();
        MMODungeonAPI.getDungeonRepository().values().stream()
                .filter(Dungeon::isEnable)
                .filter(dungeon -> WeeklyRaidLimitRepository.isWeeklyRaidId(dungeon.getId()))
                .sorted(Comparator.comparing(Dungeon::getId))
                .forEach(dungeon -> result.add(new RaidEntry(dungeon.getId(), dungeon.getName(),
                        isLocked(playerDungeon, dungeon))));
        return result;
    }

    public static boolean isLocked(PlayerDungeon playerDungeon, Dungeon dungeon) {
        PlayerClearLog clearLog = playerDungeon.getClearLog(dungeon.getId());
        if (clearLog.isJoinableDate()) {
            return false;
        }
        return clearLog.getCount() >= Math.max(1, dungeon.getMaxJoin());
    }

    public String getTicketId() {
        return ticketId;
    }

    public int getSelectCount() {
        return selectCount;
    }

    public Set<Integer> getSelected() {
        return selected;
    }

    public boolean isUsed() {
        return used;
    }

    public void markUsed() {
        used = true;
    }

    public long lockedCount() {
        return raids.stream().filter(RaidEntry::locked).count();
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

    public RaidEntry getEntryAt(int slot) {
        int col = slot - RAID_START_SLOT;
        if (col < 0 || col >= PER_PAGE) {
            return null;
        }
        int index = page * PER_PAGE + col;
        return index < raids.size() ? raids.get(index) : null;
    }

    /** 레이드를 고르거나 해제한다. 상태가 바뀌면 true. */
    public boolean toggle(RaidEntry entry) {
        if (!entry.locked()) {
            return false;
        }
        if (selected.remove(entry.dungeonId())) {
            render();
            return true;
        }
        if (selected.size() >= selectCount) {
            return false;
        }
        selected.add(entry.dungeonId());
        render();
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
            inventory = Bukkit.createInventory(this, SIZE, "§8[ 레이드 초기화 ]");
            render();
        }
        return inventory;
    }

    private void render() {
        ItemStack filler = createItem(Material.GRAY_STAINED_GLASS_PANE, " ", List.of());
        for (int slot = 0; slot < SIZE; slot++) {
            inventory.setItem(slot, filler);
        }
        for (int slot = RAID_START_SLOT; slot < RAID_START_SLOT + PER_PAGE; slot++) {
            RaidEntry entry = getEntryAt(slot);
            if (entry != null) {
                inventory.setItem(slot, createRaidItem(entry));
            }
        }
        String pageInfo = DIM_GRAY + "   (" + (page + 1) + " / " + (maxPage() + 1) + ")";
        if (page > 0) {
            inventory.setItem(PREV_SLOT, createItem(Material.ARROW, ColorManager.format(PASTEL_BLUE + " 이전 페이지"),
                    List.of("", ColorManager.format(pageInfo))));
        }
        if (page < maxPage()) {
            inventory.setItem(NEXT_SLOT, createItem(Material.ARROW, ColorManager.format(PASTEL_BLUE + " 다음 페이지"),
                    List.of("", ColorManager.format(pageInfo))));
        }
        inventory.setItem(INFO_SLOT, createInfoItem());
        inventory.setItem(CONFIRM_SLOT, createConfirmItem());
    }

    private ItemStack createInfoItem() {
        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.add(ColorManager.format(SOFT_WHITE + "   선택한 레이드 : " + PASTEL_YELLOW + " " + selected.size() + " " + DIM_GRAY + " / " + selectCount));
        lore.add(ColorManager.format(SOFT_WHITE + "   주간 클리어 감소 : " + PASTEL_YELLOW + " " + selectCount + "회"));
        lore.add("");
        lore.add(ColorManager.format(SOFT_GRAY + "   - 이미 클리어한 레이드를 선택하면 다시 입장하실 수 있습니다."));
        return createItem(Material.PAPER, ColorManager.format(PASTEL_YELLOW + " 선택 레이드 초기화권"), lore);
    }

    private ItemStack createRaidItem(RaidEntry entry) {
        List<String> lore = new ArrayList<>();
        lore.add("");
        if (!entry.locked()) {
            lore.add(ColorManager.format(DIM_GRAY + "   - 아직 클리어하지 않은 레이드입니다."));
            return createItem(Material.WHITE_STAINED_GLASS_PANE, ColorManager.format(SOFT_GRAY + " " + entry.name()), lore);
        }
        if (selected.contains(entry.dungeonId())) {
            lore.add(ColorManager.format(SOFT_GRAY + "   - 선택된 레이드입니다."));
            lore.add("");
            lore.add(ColorManager.format(PASTEL_YELLOW + "   클릭 " + DIM_GRAY + " - 선택 해제"));
            return createItem(Material.LIME_STAINED_GLASS_PANE, ColorManager.format(PASTEL_BLUE + " " + entry.name()), lore);
        }
        lore.add(ColorManager.format(SOFT_GRAY + "   - 이미 클리어한 레이드입니다."));
        lore.add("");
        lore.add(ColorManager.format(PASTEL_YELLOW + "   클릭 " + DIM_GRAY + " - 레이드 선택"));
        return createItem(Material.RED_STAINED_GLASS_PANE, ColorManager.format(PASTEL_RED + " " + entry.name()), lore);
    }

    private ItemStack createConfirmItem() {
        int required = selectCount;
        List<String> lore = new ArrayList<>();
        lore.add("");
        lore.add(ColorManager.format(SOFT_WHITE + "   선택한 레이드 : " + PASTEL_YELLOW + " " + selected.size() + " " + DIM_GRAY + " / " + required));
        lore.add("");
        if (required > 0 && selected.size() >= required) {
            lore.add(ColorManager.format(PASTEL_YELLOW + "   클릭 " + DIM_GRAY + " - 초기화권 사용"));
            return createItem(Material.LIME_CONCRETE, ColorManager.format(PASTEL_PEACH + " 초기화권 사용"), lore);
        }
        lore.add(ColorManager.format(DIM_GRAY + "   - 레이드를 모두 선택하면 사용하실 수 있습니다."));
        return createItem(Material.GRAY_CONCRETE, ColorManager.format(DIM_GRAY + " 초기화권 사용"), lore);
    }

    private static ItemStack createItem(Material material, String displayName, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(displayName);
            meta.setLore(lore);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
            item.setItemMeta(meta);
        }
        return item;
    }
}
