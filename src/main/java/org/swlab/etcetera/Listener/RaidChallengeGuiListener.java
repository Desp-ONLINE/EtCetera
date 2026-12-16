package org.swlab.etcetera.Listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.swlab.etcetera.Convinience.RaidChallengeGui;
import org.swlab.etcetera.Util.CommandUtil;

/**
 * 레이드 챌린지 GUI 클릭 처리. 보기 전용이라 이전 페이지 버튼 말고는 모두 막는다.
 */
public class RaidChallengeGuiListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof RaidChallengeGui gui)) {
            return;
        }
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player player)) {
            return;
        }
        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(e.getInventory())) {
            return;
        }
        int slot = e.getRawSlot();
        if (slot != RaidChallengeGui.BACK_SLOT && slot != RaidChallengeGui.PREV_SLOT && slot != RaidChallengeGui.NEXT_SLOT) {
            return;
        }
        if (!gui.tryClick()) {
            return;
        }
        if (slot == RaidChallengeGui.PREV_SLOT) {
            gui.prevPage();
        } else if (slot == RaidChallengeGui.NEXT_SLOT) {
            gui.nextPage();
        } else {
            player.closeInventory();
            CommandUtil.runCommandAsOP(player, "레이드오픈 메뉴");
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof RaidChallengeGui) {
            e.setCancelled(true);
        }
    }
}
