package org.swlab.etcetera.Commands;

import io.lumine.mythic.lib.api.player.MMOPlayerData;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * /쿨초기화
 * 본인의 모든 쿨타임을 초기화한다. (staff 권한)
 * /쿨초기화 <능력ID> [플레이어]
 * 대상의 해당 능력 쿨타임만 초기화한다. 콘솔/스킬 실행 시 대상 플레이어 지정 필요.
 */
public class CoolResetCommand implements CommandExecutor {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String s, @NotNull String[] args) {
        if (sender instanceof Player player && !player.hasPermission("staff")) {
            return false;
        }

        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c콘솔에서는 능력과 플레이어를 지정해야 합니다: /쿨초기화 <능력ID> <플레이어>");
                return true;
            }
            MMOPlayerData.get(player.getUniqueId()).getCooldownMap().clearAllCooldowns();
            return true;
        }

        Player target;
        if (args.length >= 2) {
            target = Bukkit.getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage("§c접속 중인 플레이어가 아닙니다: " + args[1]);
                return true;
            }
        } else {
            if (!(sender instanceof Player)) {
                sender.sendMessage("§c콘솔에서는 플레이어를 지정해야 합니다: /쿨초기화 <능력ID> <플레이어>");
                return true;
            }
            target = (Player) sender;
        }

        // 스킬 시전 시 MythicLib 이 사용하는 키(skill_<handlerId>)
        MMOPlayerData.get(target.getUniqueId()).getCooldownMap().resetCooldown("skill_" + args[0]);
        return true;
    }
}
