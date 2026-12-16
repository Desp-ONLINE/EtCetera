package org.swlab.etcetera.Commands;

import net.Indyuce.mmocore.api.MMOCoreAPI;
import net.Indyuce.mmocore.api.player.profess.PlayerClass;
import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Util.JobWeaponUtil;
import org.swlab.etcetera.Util.QuestCompat;

public class BasicWeaponCommand implements CommandExecutor {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String s, @NotNull String[] strings) {
        Player player = (Player) sender;
        // 전직 퀘스트 번호는 JobWeaponUtil.jobQuestId 한 곳에서 계산한다 (2026-11-28 베르세르크 추가로 90100 번대가 생김)

        if (strings.length == 0) {
            player.sendMessage("§e [기본템] §f/기본템 <1/2/3/4/각성> - §7지급 받으실 기본템의 전직 등급을 함께 작성해주세요.");
            player.sendMessage("§7                 ㄴ> 예) /기본템 4 - 본인 현재 직업의 4차 직업 기본템을 지급 받습니다.");
            return false;
        }

        MMOCoreAPI mmoCoreAPI = new MMOCoreAPI(EtCetera.getInstance());
        PlayerClass playerClass = mmoCoreAPI.getPlayerData(player).getProfess();


        switch (strings[0]) {
            case "2":
                if (checkisFinished(player, JobWeaponUtil.jobQuestId(playerClass.getName(), JobWeaponUtil.STAGE_2ND), mmoCoreAPI.getPlayerData(player).getLevel(), 20)) {
                    ItemStack jobItem = MMOItems.plugin.getItem("JOB_EQUIPMENT", "긍지_" + playerClass.getName() + "2");
                    player.getInventory().addItem(jobItem);
                    ItemStack basicWeapon = MMOItems.plugin.getItem("SWORD", "직업무기_2" + playerClass.getName() + "0");
                    player.getInventory().addItem(basicWeapon);
                    player.sendMessage("");
                    player.sendMessage("§e 기본템 지급이 완료되었습니다. +0 강화 등급으로는 언제든 복구가 가능하나, 강화 이후에는 해당 강화 등급으로 복구가 불가하니 주의해주세요.");
                } else {
                    player.sendMessage("§c 20레벨 미만이거나, 전직 퀘스트를 클리어 하지 않았습니다. 2차 전직 퀘스트는 엘븐하임의 전직관으로부터 수행할 수 있습니다.");
                    return false;
                }
                break;
            case "3":
                if (checkisFinished(player, JobWeaponUtil.jobQuestId(playerClass.getName(), JobWeaponUtil.STAGE_3RD), mmoCoreAPI.getPlayerData(player).getLevel(), 45)) {
                    ItemStack jobItem = MMOItems.plugin.getItem("JOB_EQUIPMENT", "긍지_" + playerClass.getName() + "3");
                    player.getInventory().addItem(jobItem);
                    ItemStack basicWeapon = MMOItems.plugin.getItem("SWORD", "직업무기_3" + playerClass.getName() + "0");
                    player.getInventory().addItem(basicWeapon);
                    player.sendMessage("");
                    player.sendMessage("§e 기본템 지급이 완료되었습니다. +0 강화 등급으로는 언제든 복구가 가능하나, 강화 이후에는 해당 강화 등급으로 복구가 불가하니 주의해주세요.");
                } else {
                    player.sendMessage("§c 45레벨 미만이거나, 전직 퀘스트를 클리어 하지 않았습니다. 3차 전직 퀘스트는 칼리마의 전직관으로부터 수행할 수 있습니다.");
                    return false;
                }
                break;
            case "4":
                if (checkisFinished(player, JobWeaponUtil.jobQuestId(playerClass.getName(), JobWeaponUtil.STAGE_4TH), mmoCoreAPI.getPlayerData(player).getLevel(), 70)) {
                    ItemStack jobItem = MMOItems.plugin.getItem("JOB_EQUIPMENT", "긍지_" + playerClass.getName() + "4");
                    player.getInventory().addItem(jobItem);
                    ItemStack basicWeapon = MMOItems.plugin.getItem("SWORD", "직업무기_4" + playerClass.getName() + "0");
                    player.getInventory().addItem(basicWeapon);
                    player.sendMessage("");
                    player.sendMessage("§e 기본템 지급이 완료되었습니다. +0 강화 등급으로는 언제든 복구가 가능하나, 강화 이후에는 해당 강화 등급으로 복구가 불가하니 주의해주세요.");
                } else {
                    player.sendMessage("§c 70레벨 미만이거나, 전직 퀘스트를 클리어 하지 않았습니다. 4차 전직 퀘스트는 인페리움의 전직관으로부터 수행할 수 있습니다.");
                    return false;
                }
                break;
            case "각성":
                if (checkisFinished(player, JobWeaponUtil.jobQuestId(playerClass.getName(), JobWeaponUtil.STAGE_AWAKEN), mmoCoreAPI.getPlayerData(player).getLevel(), 100)) {
                    ItemStack jobItem = MMOItems.plugin.getItem("JOB_EQUIPMENT", "긍지_" + playerClass.getName() + "5");
                    player.getInventory().addItem(jobItem);
                    ItemStack basicWeapon = MMOItems.plugin.getItem("SWORD", "직업무기_5" + playerClass.getName() + "0");
                    player.getInventory().addItem(basicWeapon);
                    player.sendMessage("§e 기본템 지급이 완료되었습니다. +0 강화 등급으로는 언제든 복구가 가능하나, 강화 이후에는 해당 강화 등급으로 복구가 불가하니 주의해주세요.");
                } else {
                    player.sendMessage("§c 100레벨 미만이거나, 전직 퀘스트를 클리어 하지 않았습니다. 각성 전직 퀘스트는 아르크티카의 전직관으로부터 수행할 수 있습니다.");
                    return false;
                }
                break;
            case "1":
                ItemStack jobItem = MMOItems.plugin.getItem("JOB_EQUIPMENT", "긍지_" + playerClass.getName() + "1");
                player.getInventory().addItem(jobItem);
                ItemStack basicWeapon = MMOItems.plugin.getItem("SWORD", "직업무기_1" + playerClass.getName() + "0");
                player.getInventory().addItem(basicWeapon);
                player.sendMessage("§e 기본템 지급이 완료되었습니다. +0 강화 등급으로는 언제든 복구가 가능하나, 강화 이후에는 해당 강화 등급으로 복구가 불가하니 주의해주세요.");
                break;
            default:
                player.sendMessage("§e [기본템] §f/기본템 <1/2/3/4/각성> - §7지급 받으실 기본템의 전직 등급을 함께 작성해주세요.");
                player.sendMessage("§7                 ㄴ> 예) /기본템 4 - 본인 현재 직업의 4차 직업 기본템을 지급 받습니다.");
                return false;
        }

        ItemStack basicArmor = MMOItems.plugin.getItem("ARMOR", "방어구_모험가0");
        player.getInventory().addItem(basicArmor);
        mmoCoreAPI.getPlayerData(player).setClassPoints(999);
        return true;
    }

    /** questID 가 null 이면(전직 퀘스트 번호가 없는 직업) 완료하지 않은 것으로 본다. */
    public static boolean checkisFinished(Player player, Integer questID, int level, int levelCondition) {
        return questID != null && QuestCompat.hasFinished(player, questID) && level >= levelCondition;
    }
}
