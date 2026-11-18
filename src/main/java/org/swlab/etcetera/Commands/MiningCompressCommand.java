package org.swlab.etcetera.Commands;

import com.binggre.binggreapi.utils.ColorManager;
import com.binggre.mmomail.MMOMail;
import com.binggre.mmomail.objects.Mail;
import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.Type;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.NotNull;
import org.swlab.etcetera.Util.PastelColor;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 채광 재료 압축/분해 명령어. (교환 데이터 id 13 "채광 압축" 기준, 원재료 50개 = 응집 1개)
 * <p>
 * /압축 &lt;개수&gt; : 손에 든 원재료 종류를 인벤토리에서 모아 응집 재료 &lt;개수&gt;개로 압축한다.
 * /압축 전체      : 인벤토리의 모든 원재료를 압축 가능한 만큼 압축한다.
 * /분해 &lt;개수&gt; : 손에 든 응집 재료를 &lt;개수&gt;개 소모하고 원재료를 메일함으로 보낸다.
 */
public class MiningCompressCommand implements CommandExecutor {

    public enum Mode { COMPRESS, DISASSEMBLE }

    private static final String TYPE = "MISCELLANEOUS";
    private static final int RATIO = 50;
    /** /분해 한 번에 분해할 수 있는 최대 개수 */
    private static final int MAX_DISASSEMBLE = 40;

    /** 원재료 ID 와 응집 재료 ID */
    private static final Map<String, String> RAW_TO_COMPRESSED = new LinkedHashMap<>();
    private static final Map<String, String> COMPRESSED_TO_RAW = new LinkedHashMap<>();

    static {
        RAW_TO_COMPRESSED.put("채광_퓨전스틸", "채광_응집된퓨전스틸");
        RAW_TO_COMPRESSED.put("채광_네더라이트", "채광_네더라이트_응집");
        RAW_TO_COMPRESSED.put("채광_래디언트스톤_일반", "채광_래디언트스톤_일반_응집");
        RAW_TO_COMPRESSED.put("채광_래디언트스톤_레어", "채광_래디언트스톤_레어_응집");
        RAW_TO_COMPRESSED.put("채광_래디언트스톤_에픽", "채광_래디언트스톤_에픽_응집");
        RAW_TO_COMPRESSED.put("채광_래디언트스톤_유니크", "채광_래디언트스톤_유니크_응집");
        RAW_TO_COMPRESSED.put("채광_래디언트스톤_레전더리", "채광_래디언트스톤_레전더리_응집");
        RAW_TO_COMPRESSED.put("채광_명월석", "채광_명월석_응집");
        RAW_TO_COMPRESSED.forEach((raw, compressed) -> COMPRESSED_TO_RAW.put(compressed, raw));
    }

    private final Mode mode;

    private final String prefix;

    public MiningCompressCommand(Mode mode) {
        this.mode = mode;
        this.prefix = mode == Mode.COMPRESS ? PastelColor.PREFIX_COMPRESS : PastelColor.PREFIX_DISASSEMBLE;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있는 명령어입니다.");
            return true;
        }
        if (args.length != 1) {
            sendUsage(player);
            return true;
        }
        if (mode == Mode.COMPRESS) {
            if (args[0].equals("전체")) {
                compressAll(player);
            } else {
                Integer count = parseCount(player, args[0]);
                if (count != null) compressHeld(player, count);
            }
        } else {
            Integer count = parseCount(player, args[0]);
            if (count != null) disassembleHeld(player, count);
        }
        return true;
    }

    // ───────────────────────── 압축 ─────────────────────────

    private void compressHeld(Player player, int count) {
        String heldId = getMiscId(player.getInventory().getItemInMainHand());
        String compressedId = heldId == null ? null : RAW_TO_COMPRESSED.get(heldId);
        if (compressedId == null) {
            send(player, prefix + PastelColor.ERROR + "압축할 수 있는 광물을 손에 들어 주세요.");
            return;
        }
        ItemStack sample = MMOItems.plugin.getItem(TYPE, compressedId);
        if (sample == null) {
            send(player, prefix + PastelColor.ERROR + "아이템 정보를 찾을 수 없습니다. 관리자에게 문의해 주세요.");
            return;
        }
        long need = (long) count * RATIO;
        int owned = countInInventory(player.getInventory(), heldId);
        if (owned < need) {
            send(player, prefix + PastelColor.ERROR + "재료가 부족합니다. §7(" + owned + "/" + need + ")");
            return;
        }
        removeFromInventory(player.getInventory(), heldId, (int) need);
        giveItems(player, compressedId, count);
        send(player, prefix + PastelColor.OK + "압축이 완료되었습니다! §f" + displayName(compressedId) + " §7x" + count);
    }

    private void compressAll(Player player) {
        PlayerInventory inv = player.getInventory();
        List<String> results = new ArrayList<>();
        for (Map.Entry<String, String> entry : RAW_TO_COMPRESSED.entrySet()) {
            String rawId = entry.getKey();
            String compressedId = entry.getValue();
            int owned = countInInventory(inv, rawId);
            int count = owned / RATIO;
            if (count <= 0) continue;
            if (MMOItems.plugin.getItem(TYPE, compressedId) == null) continue;
            removeFromInventory(inv, rawId, count * RATIO);
            giveItems(player, compressedId, count);
            results.add("§7 ㄴ> §f" + displayName(compressedId) + " §7x" + count);
        }
        if (results.isEmpty()) {
            send(player, prefix + PastelColor.ERROR + "압축할 수 있는 광물이 없습니다.");
            return;
        }
        send(player, prefix + PastelColor.OK + "모든 광물이 압축되었습니다!");
        results.forEach(line -> send(player, line));
    }

    // ───────────────────────── 분해 ─────────────────────────

    private void disassembleHeld(Player player, int count) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        String heldId = getMiscId(hand);
        String rawId = heldId == null ? null : COMPRESSED_TO_RAW.get(heldId);
        if (rawId == null) {
            send(player, prefix + PastelColor.ERROR + "분해할 수 있는 응집 광물을 손에 들어 주세요.");
            return;
        }
        if (count > MAX_DISASSEMBLE) {
            send(player, prefix + PastelColor.ERROR + "한 번에 최대 " + MAX_DISASSEMBLE + "개까지 분해할 수 있습니다.");
            return;
        }
        if (hand.getAmount() < count) {
            send(player, prefix + PastelColor.ERROR + "손에 든 개수가 부족합니다. §7(" + hand.getAmount() + "/" + count + ")");
            return;
        }
        ItemStack sample = MMOItems.plugin.getItem(TYPE, rawId);
        if (sample == null) {
            send(player, prefix + PastelColor.ERROR + "아이템 정보를 찾을 수 없습니다. 관리자에게 문의해 주세요.");
            return;
        }
        hand.setAmount(hand.getAmount() - count);
        player.getInventory().setItemInMainHand(hand.getAmount() <= 0 ? null : hand);

        int total = count * RATIO;
        Mail mail = MMOMail.getInstance().getMailAPI().createMail("시스템", "분해 보상입니다.", 0, buildStacks(rawId, total));
        MMOMail.getInstance().getMailAPI().sendMail(player.getName(), mail);
        send(player, prefix + PastelColor.OK + "분해 보상은 메일함에서 수령하실 수 있습니다. §f" + displayName(rawId) + " §7x" + total);
    }

    // ───────────────────────── 유틸 ─────────────────────────

    private Integer parseCount(Player player, String arg) {
        try {
            int value = Integer.parseInt(arg);
            if (value <= 0) throw new NumberFormatException();
            if ((long) value * RATIO > Integer.MAX_VALUE) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            send(player, prefix + PastelColor.ERROR + "숫자를 입력해 주세요.");
            return null;
        }
    }

    private static String getMiscId(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return null;
        Type type = MMOItems.getType(item);
        if (type == null || !TYPE.equals(type.getId())) return null;
        return MMOItems.getID(item);
    }

    private static int countInInventory(PlayerInventory inv, String id) {
        int total = 0;
        for (ItemStack item : inv.getStorageContents()) {
            if (id.equals(getMiscId(item))) total += item.getAmount();
        }
        return total;
    }

    private static void removeFromInventory(PlayerInventory inv, String id, int amount) {
        ItemStack[] contents = inv.getStorageContents();
        for (int slot = 0; slot < contents.length && amount > 0; slot++) {
            ItemStack item = contents[slot];
            if (!id.equals(getMiscId(item))) continue;
            int take = Math.min(item.getAmount(), amount);
            amount -= take;
            if (take >= item.getAmount()) {
                inv.setItem(slot, null);
            } else {
                item.setAmount(item.getAmount() - take);
                inv.setItem(slot, item);
            }
        }
    }

    private static List<ItemStack> buildStacks(String id, int amount) {
        List<ItemStack> stacks = new ArrayList<>();
        while (amount > 0) {
            ItemStack item = MMOItems.plugin.getItem(TYPE, id);
            if (item == null) break;
            int stack = Math.min(amount, item.getMaxStackSize());
            item.setAmount(stack);
            stacks.add(item);
            amount -= stack;
        }
        return stacks;
    }

    /** 인벤토리에 넣고, 자리가 없어 남은 아이템은 메일함으로 보낸다. */
    private static void giveItems(Player player, String id, int amount) {
        List<ItemStack> stacks = buildStacks(id, amount);
        Collection<ItemStack> leftover = player.getInventory().addItem(stacks.toArray(new ItemStack[0])).values();
        if (leftover.isEmpty()) return;
        Mail mail = MMOMail.getInstance().getMailAPI().createMail("시스템", "압축 보상입니다.", 0, new ArrayList<>(leftover));
        MMOMail.getInstance().getMailAPI().sendMail(player.getName(), mail);
        send(player, PastelColor.PREFIX_COMPRESS + PastelColor.NOTICE + "인벤토리가 가득 차서 나머지는 메일함에서 수령하실 수 있습니다.");
    }

    private static String displayName(String id) {
        ItemStack item = MMOItems.plugin.getItem(TYPE, id);
        if (item != null && item.hasItemMeta() && item.getItemMeta().hasDisplayName()) {
            return item.getItemMeta().getDisplayName();
        }
        return id;
    }

    private void sendUsage(Player player) {
        if (mode == Mode.COMPRESS) {
            send(player, "  " + PastelColor.COMMAND + "/압축 [개수] §f: §7손에 든 광물을 " + RATIO + "개당 1개로 압축합니다.");
            send(player, "  " + PastelColor.COMMAND + "/압축 전체 §f: §7인벤토리의 광물을 모두 압축합니다.");
        } else {
            send(player, "  " + PastelColor.COMMAND + "/분해 [개수] §f: §7손에 든 응집 광물을 분해합니다. 한 번에 최대 " + MAX_DISASSEMBLE + "개까지 가능합니다.");
        }
    }

    private static void send(Player player, String message) {
        player.sendMessage(ColorManager.format(message));
    }
}
