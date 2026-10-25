package org.swlab.etcetera.Util;

import io.lumine.mythic.lib.api.player.MMOPlayerData;
import io.lumine.mythic.lib.api.stat.StatMap;
import org.bukkit.entity.Player;

/**
 * 전투력(Combat Power) 계산 유틸.
 *
 * <p>계산 공식 (계수는 아래 상수에서 조정 가능 - 플레이스홀더 값):
 * <pre>
 *   공격력배율   = 1 + (공격력%/100)                          (MythicLib SKILL_DAMAGE 합연산과 동일)
 *   크리배율     = 1 + (min(크리확률,100)/100) × (크리데미지/100)
 *   보공배율     = 1 + (소프트캡(보공)/100)                    (IDEDamageCalculator 소프트캡과 동일)
 *   공격력전투력 = 공격력배율 × 크리배율 × 보공배율 × ATTACK_FACTOR
 *   체력전투력   = 체력 / HEALTH_UNIT × HEALTH_VALUE
 *   마나전투력   = 마나 / MANA_UNIT  × MANA_VALUE
 *   전투력       = 공격력전투력 + 체력전투력 + 마나전투력
 * </pre>
 * 공격력전투력은 실제 보스 대상 기대 데미지 배율에 정비례한다.
 */
public class CombatPowerUtil {

    /* ===== 계수 (플레이스홀더 값 - 밸런싱 시 여기만 수정) ===== */

    /** 공격 배율(공격력×크리×보공) 1.0 당 전투력. 공격력100%/크리50·150/보공70 기준 구공식과 같은 값(297,500)이 나오도록 맞춤 */
    public static final double ATTACK_FACTOR = 50000.0;

    /** 보공 소프트캡 (IDEDamageSystem IDEDamageCalculator 와 반드시 동일하게 유지) */
    private static final double BOSS_DAMAGE_SOFT_CAP = 70.0;
    private static final double BOSS_DAMAGE_LIMIT = 80.0;

    /** 체력 기준 단위 (이 수치 당 HEALTH_VALUE 전투력) */
    public static final double HEALTH_UNIT = 10000.0;
    /** 체력 HEALTH_UNIT 당 전투력 */
    public static final double HEALTH_VALUE = 2500.0;

    /** 마나 기준 단위 (이 수치 당 MANA_VALUE 전투력) */
    public static final double MANA_UNIT = 10.0;
    /** 마나 MANA_UNIT 당 전투력 */
    public static final double MANA_VALUE = 10000.0;

    /* ===== MMOCore 스탯 키 ===== */

    private static final String STAT_ATTACK = "SKILL_DAMAGE";
    private static final String STAT_CRIT_CHANCE = "SKILL_CRITICAL_STRIKE_CHANCE";
    private static final String STAT_CRIT_POWER = "SKILL_CRITICAL_STRIKE_POWER";
    private static final String STAT_BOSS_DAMAGE = "CUSTOM_BOSSDAMAGE";
    private static final String STAT_HEALTH = "MAX_HEALTH";
    private static final String STAT_MANA = "MAX_MANA";

    private CombatPowerUtil() {
    }

    /**
     * 플레이어의 전투력을 반올림한 정수로 반환한다.
     */
    public static long calculate(Player player) {
        return Math.round(calculateRaw(player));
    }

    /**
     * 반올림 전 원시 전투력 값.
     */
    public static double calculateRaw(Player player) {
        StatMap statMap = MMOPlayerData.get(player).getStatMap();

        double attackPercent = statMap.getStat(STAT_ATTACK);
        double critChance = statMap.getStat(STAT_CRIT_CHANCE);
        double critPower = statMap.getStat(STAT_CRIT_POWER);
        double bossDamage = statMap.getStat(STAT_BOSS_DAMAGE);
        double health = statMap.getStat(STAT_HEALTH);
        double mana = statMap.getStat(STAT_MANA);

        // SKILL_DAMAGE 는 MythicLib 에서 1 + 공격력%/100 으로 합연산된다
        double attackMultiplier = 1.0 + (attackPercent / 100.0);
        // 크리 기대값. 100% 초과 확률은 실제로 의미가 없으므로 자른다
        double critMultiplier = 1.0 + (Math.min(critChance, 100.0) / 100.0) * (critPower / 100.0);
        // 보공은 실제 데미지와 같은 소프트캡 적용
        double bossMultiplier = 1.0 + (applyBossDamageSoftCap(bossDamage) / 100.0);

        double attackPower = attackMultiplier * critMultiplier * bossMultiplier * ATTACK_FACTOR;
        double healthPower = health / HEALTH_UNIT * HEALTH_VALUE;
        double manaPower = mana / MANA_UNIT * MANA_VALUE;

        return attackPower + healthPower + manaPower;
    }

    /**
     * IDEDamageCalculator.applyBossDamageSoftCap 과 동일: 70까지는 그대로, 초과분은 80에 점근.
     */
    private static double applyBossDamageSoftCap(double stat) {
        if (stat <= BOSS_DAMAGE_SOFT_CAP) {
            return stat;
        }
        double range = BOSS_DAMAGE_LIMIT - BOSS_DAMAGE_SOFT_CAP;
        double excess = stat - BOSS_DAMAGE_SOFT_CAP;
        return BOSS_DAMAGE_SOFT_CAP + range * (1 - Math.exp(-excess / range));
    }

    private static final long EOK = 100_000_000L; // 억
    private static final long MAN = 10_000L;       // 만

    /**
     * 숫자를 억/만 단위 한글 표기로 변환한다.
     * 예: 123456789 -> "1억 2345만 6789", 50000 -> "5만", 9999 -> "9999", 0 -> "0"
     */
    public static String toKoreanUnit(long value) {
        if (value == 0) {
            return "0";
        }

        StringBuilder sb = new StringBuilder();
        if (value < 0) {
            sb.append("-");
            value = -value;
        }

        long eok = value / EOK;
        long man = (value % EOK) / MAN;
        long rest = value % MAN;

        if (eok > 0) {
            sb.append(eok).append("억 ");
        }
        if (man > 0) {
            sb.append(man).append("만 ");
        }
        if (rest > 0) {
            sb.append(rest);
        }

        return sb.toString().trim();
    }

    /**
     * 플레이어의 전투력을 억/만 단위 한글 표기로 반환한다.
     */
    public static String calculateKorean(Player player) {
        return toKoreanUnit(calculate(player));
    }
}
