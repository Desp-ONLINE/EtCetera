package org.swlab.etcetera.Util;

import net.Indyuce.mmoitems.MMOItems;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Map;

/**
 * 직업무기 MMOItems ID 파싱/생성 유틸.
 * ID 형식 : 직업무기_<차수 1자리><직업이름><강화등급 숫자>  (Type = SWORD)
 * 예) 직업무기_2크루세이더0 → 2차 크루세이더 +0
 */
public final class JobWeaponUtil {

    public static final String WEAPON_TYPE = "SWORD";
    public static final String ID_PREFIX = "직업무기_";

    public static final List<String> JOB_NAMES = List.of(
            "드레드노트", "크루세이더", "파우스트", "오베론", "인페르노",
            "제피르", "루인드", "판", "페이탈", "퀘이사", "베르세르크"
    );

    // ===== 전직 퀘스트 번호 =====
    // 단계: 0 2차, 1 3차, 2 4차, 3 각성, 4~7 초월 [1]~[4], 8~9 2차 초월 [1]~[2]
    // 처음 열 직업은 90000 + 단계 * 10 + 직업 순번 (90000~90099). 각성(단계 3)만 직업 순서가 다르다.
    // 그 뒤에 추가된 직업은 90100 + 추가 순번 * 10 + 단계 (베르세르크 90100~90109, 다음 직업 90110~).

    /** 90000 번대 전직 퀘스트의 직업 순서 (각성 제외) */
    public static final List<String> QUEST_JOB_ORDER = List.of(
            "드레드노트", "크루세이더", "파우스트", "오베론", "인페르노",
            "제피르", "루인드", "판", "페이탈", "퀘이사"
    );

    /** 90030 번대 각성 퀘스트의 직업 순서 */
    public static final List<String> AWAKEN_QUEST_JOB_ORDER = List.of(
            "드레드노트", "크루세이더", "파우스트", "루인드", "제피르",
            "오베론", "인페르노", "판", "페이탈", "퀘이사"
    );

    /** 90100 번부터 직업마다 10개씩 쓰는, 나중에 추가된 직업. 새 직업은 끝에 붙인다. */
    public static final List<String> EXTRA_QUEST_JOBS = List.of("베르세르크");

    public static final int STAGE_2ND = 0;
    public static final int STAGE_3RD = 1;
    public static final int STAGE_4TH = 2;
    public static final int STAGE_AWAKEN = 3;
    public static final int STAGE_ASCEND_4 = 7;

    /**
     * 직업의 전직 퀘스트 번호. 모르는 직업이거나 단계가 0~9 밖이면 null.
     */
    public static Integer jobQuestId(String job, int stage) {
        if (job == null || stage < 0 || stage > 9) {
            return null;
        }
        int extra = EXTRA_QUEST_JOBS.indexOf(job);
        if (extra >= 0) {
            return 90100 + extra * 10 + stage;
        }
        List<String> order = stage == STAGE_AWAKEN ? AWAKEN_QUEST_JOB_ORDER : QUEST_JOB_ORDER;
        int index = order.indexOf(job);
        return index < 0 ? null : 90000 + stage * 10 + index;
    }

    /**
     * 전직 퀘스트 번호의 단계 (0~9). 전직 퀘스트가 아니면 -1.
     */
    public static int jobQuestStage(int questId) {
        if (questId >= 90000 && questId < 90100) {
            return (questId - 90000) / 10;
        }
        if (questId >= 90100 && questId < 90100 + EXTRA_QUEST_JOBS.size() * 10) {
            return (questId - 90100) % 10;
        }
        return -1;
    }

    /** 6차 이상 무기 변환에 필요한 직업별 6차 전직(초월 [4]) 퀘스트 ID */
    public static final Map<String, Integer> TIER6_QUEST_IDS = buildTier6QuestIds();

    private static Map<String, Integer> buildTier6QuestIds() {
        Map<String, Integer> map = new java.util.HashMap<>();
        for (String job : JOB_NAMES) {
            Integer id = jobQuestId(job, STAGE_ASCEND_4);
            if (id != null) {
                map.put(job, id);
            }
        }
        return Map.copyOf(map);
    }

    private static final char QUEST_REQUIRED_TIER = '6';

    private JobWeaponUtil() {
    }

    public record JobWeapon(char tier, String job, String enhance) {
    }

    /**
     * 아이템이 직업무기라면 차수/직업/강화 등급을 파싱해 반환하고, 아니면 null 을 반환한다.
     */
    public static JobWeapon parse(ItemStack item) {
        String id = MMOItems.getID(item);
        if (id == null || !id.startsWith(ID_PREFIX)) {
            return null;
        }
        String typeName = MMOItems.getTypeName(item);
        if (typeName == null || !typeName.equals(WEAPON_TYPE)) {
            return null;
        }

        String rest = id.substring(ID_PREFIX.length());
        if (rest.length() < 2 || !Character.isDigit(rest.charAt(0))) {
            return null;
        }
        char tier = rest.charAt(0);

        // 뒤에서부터 이어지는 숫자가 강화 등급, 그 사이가 직업 이름
        int jobEnd = rest.length();
        while (jobEnd > 1 && Character.isDigit(rest.charAt(jobEnd - 1))) {
            jobEnd--;
        }
        String job = rest.substring(1, jobEnd);
        String enhance = rest.substring(jobEnd);
        if (enhance.isEmpty() || !JOB_NAMES.contains(job)) {
            return null;
        }
        return new JobWeapon(tier, job, enhance);
    }

    public static String buildId(char tier, String job, String enhance) {
        return ID_PREFIX + tier + job + enhance;
    }

    /**
     * 해당 차수의 무기 변환에 6차 전직 퀘스트 클리어가 필요한지 여부.
     */
    public static boolean requiresTier6Quest(char tier) {
        return tier >= QUEST_REQUIRED_TIER;
    }

    /**
     * 플레이어가 해당 직업의 6차 전직 퀘스트를 클리어했는지 확인한다.
     */
    public static boolean hasFinishedTier6Quest(Player player, String job) {
        Integer questId = TIER6_QUEST_IDS.get(job);
        if (questId == null) {
            return false;
        }
        return QuestCompat.hasFinished(player, questId);
    }
}
