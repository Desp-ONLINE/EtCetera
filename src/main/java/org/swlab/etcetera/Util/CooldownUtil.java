package org.swlab.etcetera.Util;

import io.lumine.mythic.lib.api.player.MMOPlayerData;
import io.lumine.mythic.lib.player.cooldown.CooldownMap;
import net.Indyuce.mmocore.api.MMOCoreAPI;
import net.Indyuce.mmocore.api.player.PlayerData;
import net.Indyuce.mmocore.manager.SkillManager;
import net.Indyuce.mmocore.skill.RegisteredSkill;
import org.bukkit.entity.Player;
import org.swlab.etcetera.EtCetera;

public class CooldownUtil {

    public static void resetAllSkillCooldown(Player player) {
        MMOCoreAPI mmoCoreAPI = new MMOCoreAPI(EtCetera.getInstance());
        CooldownMap cooldownMap = mmoCoreAPI.getPlayerData(player).getCooldownMap();
        SkillManager skillManager = new SkillManager();
        for (RegisteredSkill registeredSkill : skillManager.getAll()) {
            String name = registeredSkill.getName();
//            System.out.println("name = " + name);
            cooldownMap.resetCooldown(name);

        }
    }

    /**
     * 컨텐츠(레이드, 바벨탑, 훈련장) 종료 시 호출한다.
     * 모든 쿨타임을 초기화하고 체력과 마나를 최대치로 회복시킨다.
     */
    public static void refreshAfterContent(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        MMOPlayerData.get(player.getUniqueId()).getCooldownMap().clearAllCooldowns();

        if (!player.isDead() && player.getHealth() > 0) {
            player.setHealth(player.getMaxHealth());
        }

        if (PlayerData.has(player)) {
            PlayerData playerData = PlayerData.get(player);
            playerData.setMana(playerData.getStats().getStat("MAX_MANA"));
        }
    }
}
