package org.swlab.etcetera.Commands;

import io.lumine.mythic.bukkit.MythicBukkit;
import io.lumine.mythic.core.spawning.spawners.MythicSpawner;
import io.lumine.mythic.core.spawning.spawners.SpawnerManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.jetbrains.annotations.NotNull;

import java.util.Collection;
import java.util.List;

public class SpawnerSettingCommand implements TabExecutor {
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String s, @NotNull String[] args) {
        if (!sender.isOp() && !sender.hasPermission("staff")) {
            return false;
        }
        if (args.length < 2 || !args[0].equalsIgnoreCase("leashrange")) {
            sender.sendMessage("§c사용법: /스포너설정 leashrange <수치>");
            return true;
        }
        double range;
        try {
            range = Double.parseDouble(args[1]);
        } catch (NumberFormatException e) {
            sender.sendMessage("§c수치는 숫자로 입력해주세요.");
            return true;
        }
        if (range < 0) {
            sender.sendMessage("§c수치는 0 이상이어야 합니다.");
            return true;
        }

        SpawnerManager spawnerManager = MythicBukkit.inst().getSpawnerManager();
        Collection<MythicSpawner> spawners = spawnerManager.getSpawners();
        for (MythicSpawner spawner : spawners) {
            spawner.setLeashRange(range);
        }
        spawnerManager.saveSpawners();
        sender.sendMessage("§a스포너 " + spawners.size() + "개의 leashrange를 " + range + "(으)로 변경했습니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String s, @NotNull String[] args) {
        if (args.length == 1) {
            return List.of("leashrange");
        }
        return List.of();
    }
}
