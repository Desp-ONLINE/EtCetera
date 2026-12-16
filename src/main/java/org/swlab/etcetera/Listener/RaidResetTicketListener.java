package org.swlab.etcetera.Listener;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmodungeon.api.MMODungeonAPI;
import com.binggre.mmodungeon.objects.PlayerDungeon;
import com.binggre.mmodungeon.objects.base.Dungeon;
import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.swlab.etcetera.Convinience.RaidResetTicketGui;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Repositories.WeeklyRaidLimitRepository;
import org.swlab.etcetera.Util.DataSyncCompat;

import java.util.ArrayList;
import java.util.List;

/**
 * 선택 레이드 초기화권 (선택권_레이드초기화N).
 * ID 끝의 숫자 N만큼 레이드를 골라 재입장할 수 있게 하고, 주간 레이드 클리어 횟수를 N회 줄인다.
 * 초기화할 수 있는 레이드가 N개보다 적으면 사용할 수 없다.
 */
public class RaidResetTicketListener implements Listener {

    private static final String TICKET_ID_PREFIX = "선택권_레이드초기화";
    private static final String HEADER = "#FFF285  [ 레이드 초기화 ] §f";
    private static final String ERROR = "#FF8888 ";

    // 숫자가 없으면 1개, 숫자가 아닌 접미사면 초기화권이 아니다
    private static int parseSelectCount(String id) {
        if (id == null || !id.startsWith(TICKET_ID_PREFIX)) {
            return -1;
        }
        String suffix = id.substring(TICKET_ID_PREFIX.length());
        if (suffix.isEmpty()) {
            return 1;
        }
        try {
            int count = Integer.parseInt(suffix);
            return count > 0 ? count : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static void sendError(Player player, String message) {
        player.sendMessage(ColorManager.format(ERROR + message));
    }

    @EventHandler
    public void onUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        Player player = e.getPlayer();
        String id = MMOItems.getID(player.getInventory().getItemInMainHand());
        int selectCount = parseSelectCount(id);
        if (selectCount <= 0) {
            return;
        }
        e.setCancelled(true);

        // 레이드 입장 기록은 채널마다 캐시되므로 황금 하프처럼 로비에서만 쓰게 한다
        if (!"lobby".equals(EtCetera.getChannelType())) {
            sendError(player, "로비에서만 사용하실 수 있습니다.");
            return;
        }
        if (DataSyncCompat.isDataLoading(player) || !WeeklyRaidLimitRepository.getInstance().isLoaded(player)) {
            sendError(player, "데이터를 불러오는 중입니다.");
            return;
        }
        PlayerDungeon playerDungeon = MMODungeonAPI.getPlayerRepository().get(player.getUniqueId());
        if (playerDungeon == null) {
            sendError(player, "레이드 기록을 불러오지 못했습니다.");
            return;
        }

        RaidResetTicketGui gui = new RaidResetTicketGui(id, selectCount, playerDungeon);
        if (gui.lockedCount() < selectCount) {
            sendError(player, "초기화 가능한 레이드가 " + selectCount + "개 이상일 때만 사용하실 수 있습니다. #9E9E9E (현재 " + gui.lockedCount() + "개)");
            return;
        }
        player.openInventory(gui.getInventory());
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof RaidResetTicketGui gui)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(e.getInventory())) {
            return;
        }
        if (!gui.tryClick() || gui.isUsed()) {
            return;
        }
        int slot = e.getRawSlot();
        if (slot == RaidResetTicketGui.PREV_SLOT) {
            gui.prevPage();
            return;
        }
        if (slot == RaidResetTicketGui.NEXT_SLOT) {
            gui.nextPage();
            return;
        }
        if (slot == RaidResetTicketGui.CONFIRM_SLOT) {
            confirm(player, gui);
            return;
        }
        RaidResetTicketGui.RaidEntry entry = gui.getEntryAt(slot);
        if (entry == null || !entry.locked()) {
            return;
        }
        if (!gui.toggle(entry)) {
            sendError(player, "최대 " + gui.getSelectCount() + "개까지 선택하실 수 있습니다.");
        }
    }

    private void confirm(Player player, RaidResetTicketGui gui) {
        if (gui.getSelected().size() < gui.getSelectCount()) {
            sendError(player, "레이드를 " + gui.getSelectCount() + "개 선택해 주세요.");
            return;
        }

        // 창을 연 뒤 손에 든 아이템이 바뀌었을 수 있으니 사용 직전에 다시 확인한다
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!gui.getTicketId().equals(MMOItems.getID(hand)) || hand.getAmount() <= 0) {
            player.closeInventory();
            sendError(player, "초기화권을 손에 들고 있지 않습니다.");
            return;
        }
        PlayerDungeon playerDungeon = MMODungeonAPI.getPlayerRepository().get(player.getUniqueId());
        if (playerDungeon == null) {
            player.closeInventory();
            sendError(player, "레이드 기록을 불러오지 못했습니다.");
            return;
        }

        // 고른 레이드가 모두 아직 초기화 가능한 상태여야 사용된다
        List<Dungeon> targets = new ArrayList<>();
        for (Integer dungeonId : gui.getSelected()) {
            Dungeon dungeon = MMODungeonAPI.getDungeonRepository().get(dungeonId);
            if (dungeon == null || !RaidResetTicketGui.isLocked(playerDungeon, dungeon)) {
                player.closeInventory();
                sendError(player, "이미 입장 가능한 레이드가 포함되어 있습니다.");
                return;
            }
            targets.add(dungeon);
        }

        gui.markUsed();
        hand.setAmount(hand.getAmount() - 1);

        List<String> resetNames = new ArrayList<>();
        for (Dungeon dungeon : targets) {
            playerDungeon.getClearLog(dungeon.getId()).reset();
            resetNames.add(dungeon.getName());
        }
        MMODungeonAPI.getPlayerRepository().save(playerDungeon);

        int clearCount = WeeklyRaidLimitRepository.getInstance().decreaseClearCount(player, gui.getSelectCount());

        player.closeInventory();
        player.playSound(player, "minecraft:entity.player.levelup", 1, 1);
        player.sendMessage(ColorManager.format(HEADER + "레이드가 초기화되었습니다."));
        for (String name : resetNames) {
            player.sendMessage(ColorManager.format("#A5D8FF    - #EDEDED " + name));
        }
        player.sendMessage(ColorManager.format("#EDEDED    주간 클리어 횟수 : #FDFFB6 " + clearCount + " #9E9E9E / " + WeeklyRaidLimitRepository.MAX_WEEKLY_CLEAR));
        System.out.println("[레이드초기화권] " + player.getName() + " (" + player.getUniqueId() + ") " + gui.getTicketId()
                + " 사용, 초기화 레이드: " + resetNames + ", 주간 클리어 횟수: " + clearCount + "/" + WeeklyRaidLimitRepository.MAX_WEEKLY_CLEAR);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof RaidResetTicketGui) {
            e.setCancelled(true);
        }
    }
}
