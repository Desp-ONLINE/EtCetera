package org.swlab.etcetera.Util;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmomail.MMOMail;
import com.binggre.mmomail.objects.Mail;
import com.binggre.mmomail.objects.PlayerMail;
import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.swlab.etcetera.EtCetera;
import org.swlab.etcetera.Repositories.SpecialWeaponTicketRepository;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;

/**
 * 지정한 유저의 메일함에 실물로 들어 있는 +0 특수무기를 꺼내 특수무기 보관함 획득권으로 바꾼다.
 * 보물상자 보상이 한 메일에 수십 개씩 묶여 와서 인벤토리 칸이 모자라 받을 수 없게 된 메일을 정리하는 용도다.
 *
 * MMOMail 코드는 바꾸지 않고, 서버에 올라가 있는 MMOMail 의 우편함 수정 기능(PlayerRepository.editAnywhere)과
 * 닉네임 조회 기능(MailUtil.resolveUUID)을 그대로 불러 쓴다. EtCetera 의 MMOMail libs jar 는 예전 버전이라
 * 이 두 메서드가 없으므로 리플렉션으로 호출한다.
 * 유저가 /특수무기 회수 로 직접 꺼낸 메일(보낸이 "특수무기 보관함")은 건드리지 않는다.
 */
public final class SpecialWeaponMailConverter {

    private static final String PREFIX = PastelColor.PREFIX_SPECIAL_WEAPON;
    private static final String WITHDRAW_SENDER = "특수무기 보관함";

    private SpecialWeaponMailConverter() {
    }

    public static void run(CommandSender sender, String nickname) {
        sender.sendMessage(ColorManager.format(PREFIX + "§f" + nickname + " 님의 메일함을 확인하고 있습니다."));
        Bukkit.getScheduler().runTaskAsynchronously(EtCetera.getInstance(), () -> {
            try {
                UUID targetId = resolveUUID(nickname);
                if (targetId == null) {
                    tell(sender, PREFIX + PastelColor.ERROR + "존재하지 않는 플레이어입니다. §7(" + nickname + ")");
                    return;
                }
                Object repository = MMOMail.getInstance().getPlayerRepository();
                Method editAnywhere = repository.getClass().getMethod("editAnywhere", UUID.class, String.class, Predicate.class);

                // 수정은 충돌하면 다시 시도되므로, 마지막으로 반영된 시도의 결과만 남긴다.
                AtomicReference<Map<String, Integer>> converted = new AtomicReference<>(new LinkedHashMap<>());
                Predicate<PlayerMail> editor = playerMail -> {
                    Map<String, Integer> found = new LinkedHashMap<>();
                    boolean changed = convert(playerMail, found);
                    converted.set(found);
                    return changed;
                };

                @SuppressWarnings("unchecked")
                CompletableFuture<Boolean> future = (CompletableFuture<Boolean>) editAnywhere.invoke(repository, targetId, null, editor);
                future.whenComplete((changed, error) -> {
                    if (error != null) {
                        fail(sender, error);
                        return;
                    }
                    if (changed == null || !changed) {
                        tell(sender, PREFIX + PastelColor.ERROR + nickname + " 님의 메일함에는 바꿀 특수무기가 없습니다.");
                        return;
                    }
                    grant(sender, nickname, targetId, converted.get());
                });
            } catch (Throwable t) {
                fail(sender, t);
            }
        });
    }

    /** 메일에서 +0 특수무기를 빼고 found 에 "무기 이름 -> 개수"로 담는다. 아이템과 골드가 모두 없어진 메일은 지운다. */
    private static boolean convert(PlayerMail playerMail, Map<String, Integer> found) {
        boolean changed = false;
        Iterator<Mail> mails = playerMail.getMails().iterator();
        while (mails.hasNext()) {
            Mail mail = mails.next();
            if (WITHDRAW_SENDER.equals(mail.getSender())) continue;
            List<byte[]> items = serializedItems(mail);
            if (items == null || items.isEmpty()) continue;

            boolean mailChanged = false;
            Iterator<byte[]> iterator = items.iterator();
            while (iterator.hasNext()) {
                ItemStack item = ItemStack.deserializeBytes(iterator.next());
                String name = weaponName(item);
                if (name == null) continue;
                found.merge(name, item.getAmount(), Integer::sum);
                iterator.remove();
                mailChanged = true;
            }
            if (!mailChanged) continue;
            changed = true;
            if (items.isEmpty() && mail.getMoney() <= 0) {
                mails.remove();
            }
        }
        return changed;
    }

    private static void grant(CommandSender sender, String nickname, UUID targetId, Map<String, Integer> tickets) {
        String uuid = targetId.toString();
        // 지급 도중 문제가 생겨도 복구할 수 있도록 지급 전에 내용을 콘솔에 남긴다.
        EtCetera.getInstance().getLogger().info("[특수무기 메일전환] " + nickname + " (" + uuid + ") " + tickets);
        SpecialWeaponTicketRepository repository = SpecialWeaponTicketRepository.getInstance();
        tickets.forEach((name, amount) -> repository.add(uuid, nickname, name, amount));
        int total = tickets.values().stream().mapToInt(Integer::intValue).sum();

        Bukkit.getScheduler().runTask(EtCetera.getInstance(), () -> {
            sender.sendMessage(ColorManager.format(PREFIX + PastelColor.OK + nickname + " 님의 메일함에 있던 특수무기 " + total
                    + "개가 획득권으로 보관함에 보관되었습니다."));
            for (Map.Entry<String, Integer> entry : tickets.entrySet()) {
                sender.sendMessage(ColorManager.format("§7 ㄴ> §f" + SpecialWeaponTable.weaponDisplayName(entry.getKey()) + " §7x" + entry.getValue()));
            }
            Player target = Bukkit.getPlayer(targetId);
            if (target != null) {
                target.sendMessage(ColorManager.format(PREFIX + PastelColor.OK + "메일함에 있던 특수무기가 획득권으로 보관함에 보관되었습니다. §7(/특수무기)"));
            }
            updateMailGUI(nickname);
        });
    }

    /** "특수무기_<이름>0" 형식의 +0 특수무기면 보관함 무기 이름을, 아니면 null 을 돌려준다. */
    private static String weaponName(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        String id = MMOItems.getID(item);
        if (id == null || !id.startsWith(SpecialWeaponTable.WEAPON_PREFIX) || !id.endsWith("0")) return null;
        String name = id.substring(SpecialWeaponTable.WEAPON_PREFIX.length(), id.length() - 1);
        return SpecialWeaponTable.WEAPONS.containsKey(name) ? name : null;
    }

    @SuppressWarnings("unchecked")
    private static List<byte[]> serializedItems(Mail mail) {
        try {
            Field field = Mail.class.getDeclaredField("serializedItemStacks");
            field.setAccessible(true);
            Object value = field.get(mail);
            if (value == null) return null;
            if (!(value instanceof ArrayList)) {
                // 지울 수 없는 목록이면 바꿀 수 있는 목록으로 갈아 끼운다.
                List<byte[]> copy = new ArrayList<>((List<byte[]>) value);
                field.set(mail, copy);
                return copy;
            }
            return (List<byte[]>) value;
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("메일 아이템 목록을 읽을 수 없습니다.", e);
        }
    }

    private static UUID resolveUUID(String nickname) throws ReflectiveOperationException {
        Player online = Bukkit.getPlayerExact(nickname);
        if (online != null) return online.getUniqueId();
        Class<?> mailUtil = Class.forName("com.binggre.mmomail.util.MailUtil");
        return (UUID) mailUtil.getMethod("resolveUUID", String.class).invoke(null, nickname);
    }

    private static void updateMailGUI(String nickname) {
        try {
            Object api = MMOMail.getInstance().getMailAPI();
            api.getClass().getMethod("updateMailGUI", String.class).invoke(api, nickname);
        } catch (ReflectiveOperationException ignored) {
            // 우편함 화면 갱신은 부가 기능이라 실패해도 넘어간다.
        }
    }

    private static void fail(CommandSender sender, Throwable t) {
        EtCetera.getInstance().getLogger().severe("[특수무기 메일전환] 오류: " + t);
        t.printStackTrace();
        Throwable cause = t.getCause() != null ? t.getCause() : t;
        tell(sender, PREFIX + PastelColor.ERROR + "처리 중 오류가 발생했습니다. §7(" + cause.getClass().getSimpleName() + ": " + cause.getMessage() + ")");
    }

    private static void tell(CommandSender sender, String message) {
        Bukkit.getScheduler().runTask(EtCetera.getInstance(), () -> sender.sendMessage(ColorManager.format(message)));
    }
}
