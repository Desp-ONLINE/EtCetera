package org.swlab.etcetera.Listener;

import com.binggre.binggreapi.utils.EconomyManager;
import io.lumine.mythic.api.mobs.MythicMob;
import io.lumine.mythic.bukkit.events.MythicMobDeathEvent;
import io.lumine.mythic.bukkit.events.MythicReloadedEvent;
import io.lumine.mythic.lib.api.player.MMOPlayerData;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.Indyuce.mmoitems.MMOItems;
import net.brcdev.shopgui.ShopGuiPlusApi;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;

/**
 * 몬스터 처치 시 해당 몬스터의 전리품(MythicMobs Drops 의 mmoitems id=전리품_*) 판매가만큼 골드를 즉시 지급한다.
 * 전리품 아이템 드롭은 그대로 유지된다.
 */
public class LootGoldListener implements Listener {

    private static final double GOLD_RATE = 1.0;
    // 골드 추가 획득 비율 스탯 (10이면 10% 추가)
    private static final String ADDITIONAL_GOLD_STAT = "CUSTOM_ADDITIONAL_GOLD";
    // 이 날짜 하루 동안만 골드 추가 획득 비율 +100% (CUSTOM_ADDITIONAL_GOLD 와 합연산)
    private static final LocalDate DOUBLE_GOLD_DATE = LocalDate.of(2026, 11, 15);
    private static final Pattern MMOITEMS_DROP = Pattern.compile(
            "^mmoitems\\{([^}]*)}\\s*(\\S+)?");

    // 몹 내부이름 -> 처치 1회당 지급 골드 (MythicMobs 리로드 시 초기화)
    private final Map<String, Double> goldCache = new ConcurrentHashMap<>();

    @EventHandler
    public void onMobDeath(MythicMobDeathEvent e) {
        if (!(e.getKiller() instanceof Player player)) {
            return;
        }
        MythicMob mobType = e.getMobType();
        double gold = goldCache.computeIfAbsent(mobType.getInternalName(), k -> calculateGold(mobType));
        if (gold <= 0) {
            return;
        }

        double bonusRate = MMOPlayerData.get(player).getStatMap().getStat(ADDITIONAL_GOLD_STAT);
        if (LocalDate.now().equals(DOUBLE_GOLD_DATE)) {
            bonusRate += 100;
        }
        if (bonusRate > 0) {
            gold = Math.floor(gold * (1 + bonusRate / 100.0));
        }

        EconomyManager.addMoney(player, gold);
    }

    @EventHandler
    public void onMythicReload(MythicReloadedEvent e) {
        goldCache.clear();
    }

    private double calculateGold(MythicMob mobType) {
        List<String> drops = mobType.getConfig().getStringList("Drops");
        double total = 0.0;
        for (String drop : drops) {
            Matcher matcher = MMOITEMS_DROP.matcher(drop.trim());
            if (!matcher.find()) {
                continue;
            }
            String type = null;
            String id = null;
            for (String option : matcher.group(1).split(";")) {
                String[] kv = option.split("=", 2);
                if (kv.length != 2) {
                    continue;
                }
                if (kv[0].trim().equalsIgnoreCase("type")) {
                    type = kv[1].trim();
                } else if (kv[0].trim().equalsIgnoreCase("id")) {
                    id = kv[1].trim();
                }
            }
            if (type == null || id == null || !id.contains("전리품")) {
                continue;
            }

            ItemStack item = MMOItems.plugin.getItem(type, id);
            if (item == null) {
                continue;
            }
            item.setAmount(1);
            double price = ShopGuiPlusApi.getItemStackPriceSell(item);
            if (price <= 0) {
                continue;
            }
            total += price * parseAmount(matcher.group(2));
        }
        return Math.floor(total * GOLD_RATE);
    }

    // "1" 또는 "1-3" 형식, 범위는 평균값
    private double parseAmount(String amount) {
        if (amount == null) {
            return 1;
        }
        try {
            String[] range = amount.split("-");
            if (range.length == 2) {
                return (Double.parseDouble(range[0]) + Double.parseDouble(range[1])) / 2.0;
            }
            return Double.parseDouble(amount);
        } catch (NumberFormatException ex) {
            return 1;
        }
    }
}
