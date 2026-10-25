package org.swlab.etcetera.Listener;

import com.binggre.binggreapi.utils.ColorManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.dople.mMOEquipment.event.EquipmentEquipEvent;
import org.dople.mMOEquipment.event.EquipmentStatsAppliedEvent;
import org.dople.mMOEquipment.event.EquipmentUnequipEvent;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Util.CombatPowerUtil;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * MMO-Equipment 장비 장착/탈착 시 전투력 변화량 출력 (세트효과 포함).
 *
 * <p>MMO-Equipment 는 장비창에서 장/탈착할 때 슬롯 데이터만 바꾸고, 스탯·세트효과는 장비창을 닫을 때
 * applyStats 로 한 번에 적용한 뒤 EquipmentStatsAppliedEvent 를 호출한다.
 * 그래서 장비창을 연 뒤 첫 장/탈착 시점 전투력을 "이전"으로 잡고, StatsApplied 시점 값과 비교해 한 번만 출력한다.
 * 장/탈착 없이 적용되는 경우(접속, 전직, 리로드)는 "이전" 값이 없으므로 출력하지 않는다.
 */
public class CombatPowerChangeListener implements Listener {

    /** 테스트용 콘솔 로그. 동작 확인 후 false */
    private static final boolean DEBUG = true;

    private final Map<UUID, Long> pendingBefore = new HashMap<>();

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEquip(EquipmentEquipEvent e) {
        markBefore(e.getPlayer(), "장착 " + e.getSlotId());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onUnequip(EquipmentUnequipEvent e) {
        markBefore(e.getPlayer(), "탈착 " + e.getSlotId());
    }

    @EventHandler
    public void onStatsApplied(EquipmentStatsAppliedEvent e) {
        Player player = e.getPlayer();
        Long before = pendingBefore.remove(player.getUniqueId());
        if (before == null || !player.isOnline()) {
            return;
        }
        long after = CombatPowerUtil.calculate(player);
        long diff = after - before;
        debug(player.getName() + " 결과: 이전=" + before + " 이후=" + after + " 차이=" + diff);
        if (diff == 0) {
            return;
        }
        String change = diff > 0
                ? "#7CFC00▲ " + CombatPowerUtil.toKoreanUnit(diff)
                : "#FF5555▼ " + CombatPowerUtil.toKoreanUnit(-diff);
        player.sendMessage(ColorManager.format("§f ϗ #FFD700전투력 §f" + CombatPowerUtil.toKoreanUnit(after)
                + " §7(" + change + "§7)"));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        pendingBefore.remove(e.getPlayer().getUniqueId());
    }

    private void markBefore(Player player, String source) {
        if (player == null || pendingBefore.containsKey(player.getUniqueId())) {
            return;
        }
        // 장비창을 닫기 전까지 스탯이 바뀌지 않으므로 현재 값이 변경 전 전투력
        long before = CombatPowerUtil.calculate(player);
        pendingBefore.put(player.getUniqueId(), before);
        debug(player.getName() + " 트리거: " + source + " 이전=" + before);
    }

    private static void debug(String message) {
        if (DEBUG) {
            EtCetera.getInstance().getLogger().info("[전투력변화] " + message);
        }
    }
}
