package org.swlab.etcetera.Util;

import net.Indyuce.mmoitems.MMOItems;
import net.Indyuce.mmoitems.api.Type;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 특수무기 획득권 목록과 분해 보상(세계의 핵) 표.
 * 획득권 ID 는 "기타_특수무기획득권_<이름>", 지급 무기 ID 는 "특수무기_<이름>0" (+0 강화).
 * 분해 보상이 0 인 무기(레전더리 등)는 분해할 수 없다.
 */
public final class SpecialWeaponTable {

    public static final String TICKET_TYPE = "MISCELLANEOUS";
    public static final String TICKET_PREFIX = "기타_특수무기획득권_";
    public static final String WEAPON_PREFIX = "특수무기_";

    public static final String CORE_TYPE = "MISCELLANEOUS";
    public static final String CORE_ID = "기타_세계의핵";
    public static final String PRIMORDIAL_ID = "기타_원초의핵";
    /** 세계의 핵 이 개수마다 원초의핵 1개로 바꿔서 지급한다. */
    public static final int CORE_PER_PRIMORDIAL = 50;

    public enum Grade {
        COMMON("§f일반", 5),
        RARE("#90FF78레어", 7),
        EPIC("#F0A9FF에픽", 10),
        UNIQUE("#A9FFFC유니크", 15),
        LEGENDARY("#FFD86B레전더리", 0);

        public final String display;
        public final int core;

        Grade(String display, int core) {
            this.display = display;
            this.core = core;
        }
    }

    /** 이름(획득권 접미사) 과 등급. 표시 순서 그대로. */
    public static final Map<String, Grade> WEAPONS = new LinkedHashMap<>();

    static {
        WEAPONS.put("폭파광", Grade.COMMON);
        WEAPONS.put("무한의포션", Grade.COMMON);
        WEAPONS.put("바람의검", Grade.COMMON);
        WEAPONS.put("호루스의눈", Grade.COMMON);
        WEAPONS.put("라이트소드", Grade.RARE);
        WEAPONS.put("라이트스피어", Grade.RARE);
        WEAPONS.put("배틀댄서", Grade.RARE);
        WEAPONS.put("사이안스피어", Grade.RARE);
        WEAPONS.put("아이언헬버드", Grade.RARE);
        WEAPONS.put("윈드시클", Grade.RARE);
        WEAPONS.put("허리케인보우", Grade.RARE);
        WEAPONS.put("마나보우", Grade.EPIC);
        WEAPONS.put("익스플로즈", Grade.EPIC);
        WEAPONS.put("적수정검", Grade.EPIC);
        WEAPONS.put("트릭오어트릿", Grade.EPIC);
        WEAPONS.put("하드글래스스피어", Grade.EPIC);
        WEAPONS.put("헤카테_화염", Grade.EPIC);
        WEAPONS.put("래피드보우", Grade.UNIQUE);
        WEAPONS.put("레드나이프", Grade.UNIQUE);
        WEAPONS.put("스톰사이드", Grade.UNIQUE);
        WEAPONS.put("에너지소드", Grade.UNIQUE);
        WEAPONS.put("헤븐리해머", Grade.UNIQUE);
        // 아래는 기존 일괄분해에서도 분해 대상이 아니었던 무기들
        WEAPONS.put("헤카테_얼음", Grade.LEGENDARY);
        WEAPONS.put("게브", Grade.LEGENDARY);
        WEAPONS.put("미트라", Grade.LEGENDARY);
        WEAPONS.put("발두르", Grade.LEGENDARY);
        WEAPONS.put("보이드사이드", Grade.LEGENDARY);
        WEAPONS.put("아이언피스트", Grade.LEGENDARY);
        WEAPONS.put("아이온", Grade.LEGENDARY);
        WEAPONS.put("프로스트소드", Grade.LEGENDARY);
    }

    private static final Map<String, Type> WEAPON_TYPE_CACHE = new HashMap<>();
    private static final Map<String, String> WEAPON_NAME_CACHE = new HashMap<>();

    private SpecialWeaponTable() {
    }

    /** 획득권 MMOItems ID 면 무기 이름, 아니면 null. */
    public static String nameFromTicketId(String mmoId) {
        if (mmoId == null || !mmoId.startsWith(TICKET_PREFIX)) return null;
        String name = mmoId.substring(TICKET_PREFIX.length());
        return WEAPONS.containsKey(name) ? name : null;
    }

    public static ItemStack createTicket(String name) {
        return MMOItems.plugin.getItem(TICKET_TYPE, TICKET_PREFIX + name);
    }

    /** +0 특수무기. 무기 타입은 이름마다 달라서 전체 타입에서 찾는다. */
    public static ItemStack createWeapon(String name) {
        String weaponId = WEAPON_PREFIX + name + "0";
        Type cached = WEAPON_TYPE_CACHE.get(weaponId);
        if (cached != null) {
            return MMOItems.plugin.getItem(cached, weaponId);
        }
        for (Type type : MMOItems.plugin.getTypes().getAll()) {
            ItemStack item = MMOItems.plugin.getItem(type, weaponId);
            if (item != null) {
                WEAPON_TYPE_CACHE.put(weaponId, type);
                return item;
            }
        }
        return null;
    }

    /** 실제 +0 특수무기 아이템의 표시 이름. 아이템을 못 찾으면 무기 이름 그대로. */
    public static String weaponDisplayName(String name) {
        String cached = WEAPON_NAME_CACHE.get(name);
        if (cached != null) return cached;
        ItemStack weapon = createWeapon(name);
        if (weapon != null && weapon.getItemMeta() != null && weapon.getItemMeta().hasDisplayName()) {
            String display = weapon.getItemMeta().getDisplayName();
            WEAPON_NAME_CACHE.put(name, display);
            return display;
        }
        return name.replace("_", " ");
    }

    public static int coreValue(String name) {
        Grade grade = WEAPONS.get(name);
        return grade == null ? 0 : grade.core;
    }

    /** 세계의 핵 총량을 원초의핵(50개 단위)과 나머지 세계의 핵 아이템 묶음으로 만든다. */
    public static List<ItemStack> buildCoreRewards(int coreAmount) {
        List<ItemStack> items = new ArrayList<>();
        addStacks(items, PRIMORDIAL_ID, coreAmount / CORE_PER_PRIMORDIAL);
        addStacks(items, CORE_ID, coreAmount % CORE_PER_PRIMORDIAL);
        return items;
    }

    private static void addStacks(List<ItemStack> items, String id, int amount) {
        while (amount > 0) {
            ItemStack item = MMOItems.plugin.getItem(CORE_TYPE, id);
            if (item == null) return;
            int stack = Math.min(amount, item.getMaxStackSize());
            item.setAmount(stack);
            items.add(item);
            amount -= stack;
        }
    }
}
