package org.swlab.etcetera.Listener;

import com.binggre.binggreapi.utils.ColorManager;
import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.swlab.etcetera.Repositories.SpecialWeaponTicketRepository;
import org.swlab.etcetera.Util.DataSyncCompat;
import org.swlab.etcetera.Util.PastelColor;
import org.swlab.etcetera.Util.SpecialWeaponTable;

/**
 * 특수무기 획득권을 손에 들고 우클릭하면 묶음 전체를 보관함(DB)에 저장한다. 조회와 회수는 /특수무기.
 */
public class SpecialWeaponListener implements Listener {

    private static final String PREFIX = PastelColor.PREFIX_SPECIAL_WEAPON;

    @EventHandler(priority = EventPriority.LOWEST)
    public void onUseTicket(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        if (!event.getAction().isRightClick()) return;

        Player player = event.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) return;
        String name = SpecialWeaponTable.nameFromTicketId(MMOItems.getID(hand));
        if (name == null) return;

        event.setCancelled(true);
        if (DataSyncCompat.isDataLoading(player)) {
            send(player, PREFIX + PastelColor.ERROR + "데이터를 불러오는 중입니다. 잠시 후 다시 시도해 주세요.");
            return;
        }
        int amount = hand.getAmount();
        player.getInventory().setItemInMainHand(null);
        player.updateInventory();
        SpecialWeaponTicketRepository.getInstance().add(player.getUniqueId().toString(), player.getName(), name, amount);
        player.playSound(player, "uisounds:purchase1", 1, 1);
        send(player, PREFIX + PastelColor.OK + "획득권이 보관함에 보관되었습니다. §f" + SpecialWeaponTable.weaponDisplayName(name) + " §7x" + amount);
    }

    private static void send(Player player, String message) {
        player.sendMessage(ColorManager.format(message));
    }
}
