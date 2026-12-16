package org.swlab.etcetera.Commands;

import org.bson.Document;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Repositories.WeeklyRaidLimitRepository;

/**
 * /주간레이드횟수설정 <닉네임> <횟수>
 * /주간레이드횟수설정 전체 <+N/-N>  이번 주 기록이 있는 모든 플레이어의 횟수를 더하거나 뺀다. (DB와 현재 채널 메모리 모두)
 * /주간레이드횟수설정 새로고침      현재 채널 메모리를 DB 값으로 다시 맞춘다. (다른 채널에서 전체 조정한 뒤 사용)
 * 대상의 이번 주 레이드 클리어 횟수를 지정한 값으로 바꾼다. (OP 전용)
 * 다른 채널에 있거나 접속 중이 아닌 대상은 DB 에 저장된 닉네임으로 찾는다.
 */
public class WeeklyRaidCountSetCommand implements CommandExecutor {
    private static final String PREFIX = "§6[주간 레이드] ";

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String s, @NotNull String[] args) {
        if (!sender.isOp()) {
            return true;
        }

        if (args.length == 1 && args[0].equals("새로고침")) {
            Bukkit.getScheduler().runTaskAsynchronously(EtCetera.getInstance(), () -> {
                int reloaded = WeeklyRaidLimitRepository.getInstance().reloadCachedClearCounts();
                sender.sendMessage(PREFIX + "§a이 채널 접속자의 횟수가 DB 기준으로 새로고침되었습니다. §7(" + reloaded + "명)");
            });
            return true;
        }

        if (args.length != 2) {
            sender.sendMessage("§f/주간레이드횟수설정 <닉네임> <횟수> §7이번 주 클리어 횟수를 변경합니다.");
            sender.sendMessage("§f/주간레이드횟수설정 전체 <+N/-N> §7모든 플레이어의 횟수를 더하거나 뺍니다.");
            sender.sendMessage("§f/주간레이드횟수설정 새로고침 §7이 채널 접속자의 횟수를 DB 기준으로 다시 불러옵니다.");
            return true;
        }

        if (args[0].equals("전체")) {
            int delta;
            try {
                delta = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                sender.sendMessage(PREFIX + "§c변경할 횟수는 -3, +2처럼 숫자로 입력하셔야 합니다.");
                return true;
            }
            if (delta == 0) {
                sender.sendMessage(PREFIX + "§c0은 변경할 내용이 없어서 입력하실 수 없습니다.");
                return true;
            }
            Bukkit.getScheduler().runTaskAsynchronously(EtCetera.getInstance(), () -> {
                int changed = WeeklyRaidLimitRepository.getInstance().adjustAllClearCount(delta);
                String sign = delta > 0 ? "+" : "";
                sender.sendMessage(PREFIX + "§a모든 플레이어의 이번 주 클리어 횟수가 조정되었습니다. §7(" + sign + delta + ", " + changed + "명 변경)");
            });
            return true;
        }

        int maxClear = WeeklyRaidLimitRepository.MAX_WEEKLY_CLEAR;
        int clearCount;
        try {
            clearCount = Integer.parseInt(args[1]);
        } catch (NumberFormatException e) {
            clearCount = -1;
        }
        if (clearCount < 0 || clearCount > maxClear) {
            sender.sendMessage(PREFIX + "§c횟수는 0부터 " + maxClear + "까지 입력하실 수 있습니다.");
            return true;
        }

        WeeklyRaidLimitRepository repository = WeeklyRaidLimitRepository.getInstance();
        String uuid;
        String nickname;
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target != null) {
            uuid = target.getUniqueId().toString();
            nickname = target.getName();
        } else {
            Document document = repository.findByNickname(args[0]);
            if (document == null) {
                sender.sendMessage(PREFIX + "§c주간 레이드 기록이 없는 플레이어입니다. §7(" + args[0] + ")");
                return true;
            }
            uuid = document.getString("uuid");
            nickname = document.getString("nickname");
        }

        repository.setClearCount(uuid, nickname, clearCount);
        sender.sendMessage(PREFIX + "§a이번 주 클리어 횟수가 변경되었습니다. §7(" + nickname + " " + clearCount + "/" + maxClear + ")");
        return true;
    }
}
