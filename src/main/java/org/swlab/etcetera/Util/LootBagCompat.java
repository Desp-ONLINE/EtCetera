package org.swlab.etcetera.Util;

import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * EXPManager 의 전리품 가방 브릿지.
 * 호출할 때마다 지금 켜져 있는 EXPManager 를 찾아서 부르므로, EXPManager 가 리로드되어도 예전 가방을 읽지 않는다.
 * EXPManager 클래스를 직접 참조하지 않아서 EXPManager 가 없는 서버에서도 그대로 동작한다.
 */
public final class LootBagCompat {

    private LootBagCompat() {
    }

    /** 가방 내용(전리품 아이디 -> 수량)의 사본. 가방을 쓸 수 없는 상태면 null. */
    @SuppressWarnings("unchecked")
    public static Map<String, Integer> contents(Player player) {
        Object result = call("lootBagContents", new Class<?>[]{Player.class}, player);
        return result instanceof Map<?, ?> map ? (Map<String, Integer>) map : null;
    }

    /** 가방에서 빼고, 실제로 뺀 수를 돌려준다. */
    public static int take(Player player, String itemId, int amount) {
        Object result = call("lootBagTake", new Class<?>[]{Player.class, String.class, int.class}, player, itemId, amount);
        return result instanceof Integer value ? value : 0;
    }

    /** 뺀 내용을 바로 저장한다. */
    public static void save(Player player) {
        call("lootBagSave", new Class<?>[]{Player.class}, player);
    }

    private static Object call(String method, Class<?>[] parameterTypes, Object... args) {
        try {
            Plugin plugin = Bukkit.getPluginManager().getPlugin("EXPManager");
            if (plugin == null || !plugin.isEnabled()) {
                return null;
            }
            return plugin.getClass().getMethod(method, parameterTypes).invoke(plugin, args);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            return null;
        }
    }
}
