package org.swlab.etcetera.Commands;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmomail.MMOMail;
import com.binggre.mmomail.objects.Mail;
import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.Util.PastelColor;
import org.swlab.etcetera.Repositories.SpecialWeaponTicketRepository;
import org.swlab.etcetera.Util.DataSyncCompat;
import org.swlab.etcetera.Util.SpecialWeaponMailConverter;
import org.swlab.etcetera.Util.SpecialWeaponTable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * /특수무기                        : 보관 중인 특수무기 획득권 목록
 * /특수무기 회수 <무기이름> (개수)   : +0 특수무기를 메일로 회수 (개수 생략 시 전부)
 * /특수무기 분해 <무기이름> (개수)   : 획득권을 분해해 세계의 핵 지급 (개수 생략 시 전부)
 * /특수무기 전체분해               : 분해 가능한 획득권을 모두 분해
 * /특수무기 메일전환 <닉네임>        : (OP) 그 유저 메일함의 +0 특수무기를 획득권으로 바꿔 보관함에 넣는다
 * 획득권은 손에 들고 우클릭하면 보관된다. (SpecialWeaponListener)
 */
public class SpecialWeaponCommand implements TabExecutor {

    private static final String PREFIX = PastelColor.PREFIX_SPECIAL_WEAPON;
    /** 메일 1통에 담는 무기 개수 */
    private static final int MAIL_CHUNK = 9;

    private final Set<UUID> processing = new HashSet<>();

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        // 관리자 전용. 지정한 유저의 메일함에 실물로 들어 있는 +0 특수무기를 획득권으로 바꿔 보관함에 넣는다.
        if (args.length >= 1 && args[0].equals("메일전환") && sender.isOp()) {
            if (args.length < 2) {
                sender.sendMessage(ColorManager.format(PREFIX + PastelColor.ERROR + "/특수무기 메일전환 [닉네임]"));
                return true;
            }
            SpecialWeaponMailConverter.run(sender, args[1]);
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있는 명령어입니다.");
            return true;
        }
        if (DataSyncCompat.isDataLoading(player)) {
            error(player, "데이터를 불러오는 중입니다. 잠시 후 다시 시도해 주세요.");
            return true;
        }
        if (args.length == 0 || (!args[0].equals("회수") && !args[0].equals("분해") && !args[0].equals("전체분해"))) {
            showList(player);
            return true;
        }
        if (!processing.add(player.getUniqueId())) return true;
        try {
            if (args[0].equals("전체분해")) {
                disassembleAll(player);
                return true;
            }
            if (args.length < 2) {
                error(player, "/특수무기 " + args[0] + " [무기이름] (개수)");
                return true;
            }
            String name = resolveName(args[1]);
            if (name == null) {
                error(player, "존재하지 않는 무기입니다.");
                return true;
            }
            Integer amount = null;
            if (args.length >= 3) {
                try {
                    amount = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    amount = -1;
                }
                if (amount <= 0) {
                    error(player, "숫자를 입력해 주세요.");
                    return true;
                }
            }
            if (args[0].equals("회수")) {
                withdraw(player, name, amount);
            } else {
                disassemble(player, name, amount);
            }
        } finally {
            processing.remove(player.getUniqueId());
        }
        return true;
    }

    // ───────────────────────── 목록 ─────────────────────────

    private void showList(Player player) {
        Map<String, Integer> tickets = SpecialWeaponTicketRepository.getInstance().getTickets(player.getUniqueId().toString());
        send(player, "");
        send(player, PREFIX + "§f보관 중인 획득권 목록입니다.");
        boolean any = false;
        // 등급별로 묶어서 표시한다. 보관 중인 무기가 있는 등급만 머리줄을 띄운다.
        for (SpecialWeaponTable.Grade grade : SpecialWeaponTable.Grade.values()) {
            boolean header = false;
            for (Map.Entry<String, SpecialWeaponTable.Grade> entry : SpecialWeaponTable.WEAPONS.entrySet()) {
                if (entry.getValue() != grade) continue;
                int count = tickets.getOrDefault(entry.getKey(), 0);
                if (count <= 0) continue;
                if (!header) {
                    send(player, " " + grade.display + " 등급");
                    header = true;
                }
                any = true;
                send(player, "§7 ㄴ> §f" + displayName(entry.getKey()) + " §7x" + count);
            }
        }
        if (!any) {
            send(player, "§7 보관 중인 획득권이 없습니다. 획득권을 손에 들고 우클릭하면 보관됩니다.");
        }
        send(player, "");
        send(player, "  " + PastelColor.COMMAND + "/특수무기 회수 [무기이름] (개수) §f: §7무기를 메일함에서 수령합니다.");
        send(player, "  " + PastelColor.COMMAND + "/특수무기 분해 [무기이름] (개수) §f: §7세계의 핵으로 분해합니다.");
        send(player, "  " + PastelColor.COMMAND + "/특수무기 전체분해 §f: §7레전더리 미만 획득권을 모두 분해합니다.");
        send(player, "");
    }

    // ───────────────────────── 회수 ─────────────────────────

    private void withdraw(Player player, String name, Integer requested) {
        String uuid = player.getUniqueId().toString();
        SpecialWeaponTicketRepository repository = SpecialWeaponTicketRepository.getInstance();
        int owned = repository.getCount(uuid, name);
        if (owned <= 0) {
            error(player, "보관 중인 획득권이 없습니다.");
            return;
        }
        int amount = requested == null ? owned : requested;
        if (amount > owned) {
            error(player, "보관 중인 개수가 부족합니다. §7(" + owned + "/" + amount + ")");
            return;
        }
        if (SpecialWeaponTable.createWeapon(name) == null) {
            error(player, "무기 정보를 찾을 수 없습니다. 관리자에게 문의해 주세요.");
            return;
        }
        if (!repository.consume(uuid, name, amount)) {
            error(player, "다시 시도해 주세요.");
            return;
        }
        List<ItemStack> weapons = new ArrayList<>();
        for (int i = 0; i < amount; i++) {
            ItemStack weapon = SpecialWeaponTable.createWeapon(name);
            weapon.setAmount(1);
            weapons.add(weapon);
        }
        for (int i = 0; i < weapons.size(); i += MAIL_CHUNK) {
            List<ItemStack> chunk = new ArrayList<>(weapons.subList(i, Math.min(i + MAIL_CHUNK, weapons.size())));
            Mail mail = MMOMail.getInstance().getMailAPI().createMail("특수무기 보관함", "특수무기 회수 보상입니다.", 0, chunk);
            MMOMail.getInstance().getMailAPI().sendMail(player.getName(), mail);
        }
        player.playSound(player, "uisounds:purchase1", 1, 1);
        send(player, PREFIX + PastelColor.OK + "메일함에서 수령하실 수 있습니다. §f" + displayName(name) + " §7x" + amount);
    }

    // ───────────────────────── 분해 ─────────────────────────

    private void disassemble(Player player, String name, Integer requested) {
        int coreEach = SpecialWeaponTable.coreValue(name);
        if (coreEach <= 0) {
            error(player, "레전더리 등급은 분해할 수 없습니다.");
            return;
        }
        String uuid = player.getUniqueId().toString();
        SpecialWeaponTicketRepository repository = SpecialWeaponTicketRepository.getInstance();
        int owned = repository.getCount(uuid, name);
        if (owned <= 0) {
            error(player, "보관 중인 획득권이 없습니다.");
            return;
        }
        int amount = requested == null ? owned : requested;
        if (amount > owned) {
            error(player, "보관 중인 개수가 부족합니다. §7(" + owned + "/" + amount + ")");
            return;
        }
        if (!repository.consume(uuid, name, amount)) {
            error(player, "다시 시도해 주세요.");
            return;
        }
        sendCoreReward(player, amount * coreEach);
    }

    private void disassembleAll(Player player) {
        String uuid = player.getUniqueId().toString();
        SpecialWeaponTicketRepository repository = SpecialWeaponTicketRepository.getInstance();
        int core = 0;
        int count = 0;
        for (Map.Entry<String, Integer> entry : repository.getTickets(uuid).entrySet()) {
            int coreEach = SpecialWeaponTable.coreValue(entry.getKey());
            if (coreEach <= 0) continue;
            if (repository.consume(uuid, entry.getKey(), entry.getValue())) {
                core += entry.getValue() * coreEach;
                count += entry.getValue();
            }
        }
        if (count == 0) {
            error(player, "분해할 수 있는 획득권이 없습니다.");
            return;
        }
        sendCoreReward(player, core);
    }

    private void sendCoreReward(Player player, int core) {
        int primordial = core / SpecialWeaponTable.CORE_PER_PRIMORDIAL;
        int rest = core % SpecialWeaponTable.CORE_PER_PRIMORDIAL;
        Mail mail = MMOMail.getInstance().getMailAPI().createMail("특수무기 보관함", "특수무기 분해 보상입니다.", 0,
                SpecialWeaponTable.buildCoreRewards(core));
        MMOMail.getInstance().getMailAPI().sendMail(player.getName(), mail);
        player.playSound(player, "uisounds:purchase1", 1, 1);
        send(player, PREFIX + PastelColor.OK + "분해 보상은 메일함에서 수령하실 수 있습니다. §7(원초의핵 x" + primordial + ", 세계의 핵 x" + rest + ")");
    }

    // ───────────────────────── 유틸 ─────────────────────────

    /** "헤카테 화염", "헤카테_화염", "헤카테화염" 모두 허용한다. */
    private static String resolveName(String input) {
        String normalized = input.replace("_", "").replace(" ", "");
        for (String name : SpecialWeaponTable.WEAPONS.keySet()) {
            if (name.replace("_", "").equals(normalized)) return name;
        }
        return null;
    }

    private static String displayName(String name) {
        return SpecialWeaponTable.weaponDisplayName(name);
    }

    private static void error(Player player, String message) {
        send(player, PREFIX + PastelColor.ERROR + message);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        List<String> result = new ArrayList<>();
        if (args.length == 1) {
            for (String sub : List.of("회수", "분해", "전체분해")) {
                if (sub.startsWith(args[0])) result.add(sub);
            }
            if (sender.isOp() && "메일전환".startsWith(args[0])) result.add("메일전환");
        } else if (args.length == 2 && args[0].equals("메일전환") && sender.isOp()) {
            for (Player online : org.bukkit.Bukkit.getOnlinePlayers()) {
                if (online.getName().startsWith(args[1])) result.add(online.getName());
            }
        } else if (args.length == 2 && (args[0].equals("회수") || args[0].equals("분해"))) {
            if (sender instanceof Player player) {
                Map<String, Integer> tickets = SpecialWeaponTicketRepository.getInstance().getTickets(player.getUniqueId().toString());
                for (String name : tickets.keySet()) {
                    if (!SpecialWeaponTable.WEAPONS.containsKey(name)) continue;
                    if (args[0].equals("분해") && SpecialWeaponTable.coreValue(name) <= 0) continue;
                    if (name.startsWith(args[1])) result.add(name);
                }
            }
        }
        return result;
    }

    private static void send(Player player, String message) {
        player.sendMessage(ColorManager.format(message));
    }
}
