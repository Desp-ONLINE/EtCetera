package org.swlab.etcetera.Commands;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.Convinience.RaidChallengeGui;

/**
 * /레챌 : 내 레이드 챌린지 클리어 현황 GUI를 연다.
 * /레챌 <닉네임> : (OP) 다른 플레이어의 현황을 연다.
 */
public class RaidChallengeViewCommand implements CommandExecutor {

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c 게임 안에서만 사용하실 수 있습니다.");
            return true;
        }

        if (args.length == 0 || !player.isOp()) {
            RaidChallengeGui.open(player, player.getUniqueId(), player.getName());
            return true;
        }

        Player online = Bukkit.getPlayerExact(args[0]);
        if (online != null) {
            RaidChallengeGui.open(player, online.getUniqueId(), online.getName());
            return true;
        }
        OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(args[0]);
        if (offline == null) {
            player.sendMessage("§c " + args[0] + " 님의 접속 기록을 찾을 수 없습니다.");
            return true;
        }
        RaidChallengeGui.open(player, offline.getUniqueId(), offline.getName() == null ? args[0] : offline.getName());
        return true;
    }
}
