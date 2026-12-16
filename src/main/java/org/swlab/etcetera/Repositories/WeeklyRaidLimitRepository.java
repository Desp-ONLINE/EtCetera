package org.swlab.etcetera.Repositories;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.ReplaceOptions;
import org.bson.Document;
import org.bukkit.entity.Player;
import org.swlab.etcetera.Database.DatabaseRegister;
import org.swlab.etcetera.Dto.WeeklyRaidClearDTO;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.concurrent.ConcurrentHashMap;

public class WeeklyRaidLimitRepository {

    public static final int MAX_WEEKLY_CLEAR = 6;
    // 주간 횟수 제한 대상 레이드의 MMODungeon ID 범위
    public static final int WEEKLY_RAID_MIN_DUNGEON_ID = 100;
    public static final int WEEKLY_RAID_MAX_DUNGEON_ID = 500;

    public static boolean isWeeklyRaidId(int dungeonId) {
        return dungeonId >= WEEKLY_RAID_MIN_DUNGEON_ID && dungeonId <= WEEKLY_RAID_MAX_DUNGEON_ID;
    }

    public static WeeklyRaidLimitRepository instance;
    // 접속 3초 후 비동기 로드되는 조회 전용 스냅샷. 누적/초기화는 캐싱 없이 DB에 즉시 기록한다.
    public ConcurrentHashMap<String, WeeklyRaidClearDTO> weeklyRaidClearCache = new ConcurrentHashMap<>();

    public WeeklyRaidLimitRepository() {
        instance = this;
    }

    public static WeeklyRaidLimitRepository getInstance() {
        if (instance == null) {
            instance = new WeeklyRaidLimitRepository();
        }
        return instance;
    }

    public static final MongoCollection<Document> weeklyRaidClearCollection = DatabaseRegister.getInstance().getMongoDatabase().getCollection("WeeklyRaidClearPlayer");

    // 이번 주 월요일 날짜를 주차 키로 사용. 저장된 키와 다르면 주가 바뀐 것이므로 카운트를 초기화한다.
    // 별도 스케줄러 없이 월요일 자정 초기화가 보장되고, 서버 재시작/멀티 채널에서도 안전하다.
    public String getCurrentWeekStart() {
        return LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString();
    }

    public boolean isLoaded(Player player) {
        return weeklyRaidClearCache.containsKey(player.getUniqueId().toString());
    }

    // 로드 전이면 null 반환. 호출부에서 isLoaded 로 먼저 확인해야 한다.
    public Integer getClearCount(Player player) {
        WeeklyRaidClearDTO dto = weeklyRaidClearCache.get(player.getUniqueId().toString());
        if (dto == null) {
            return null;
        }
        String currentWeekStart = getCurrentWeekStart();
        if (!currentWeekStart.equals(dto.getWeekStart())) {
            dto.setWeekStart(currentWeekStart);
            dto.setClearCount(0);
            writeToDatabase(player, 0, currentWeekStart);
        }
        return dto.getClearCount();
    }

    public boolean canEnter(Player player) {
        Integer clearCount = getClearCount(player);
        return clearCount != null && clearCount < MAX_WEEKLY_CLEAR;
    }

    public void resetClearCount(Player player) {
        String currentWeekStart = getCurrentWeekStart();
        WeeklyRaidClearDTO dto = weeklyRaidClearCache.get(player.getUniqueId().toString());
        if (dto != null) {
            dto.setWeekStart(currentWeekStart);
            dto.setClearCount(0);
        }
        writeToDatabase(player, 0, currentWeekStart);
    }

    // DB 기준으로 누적하여 즉시 기록. 스냅샷은 표시/입장 체크용으로만 갱신한다.
    public int incrementClearCount(Player player) {
        return incrementClearCount(player.getUniqueId().toString(), player.getName());
    }

    // 클리어 직후 접속 종료한 인원도 카운트해야 하므로 Player 객체 없이도 누적 가능해야 한다.
    public int incrementClearCount(String uuid, String nickname) {
        String currentWeekStart = getCurrentWeekStart();
        Document document = weeklyRaidClearCollection.find(new Document("uuid", uuid)).first();

        int clearCount = 0;
        if (document != null && currentWeekStart.equals(document.getString("weekStart"))) {
            clearCount = document.getInteger("clearCount", 0);
        }
        int newClearCount = clearCount + 1;
        writeToDatabase(uuid, nickname, newClearCount, currentWeekStart);

        WeeklyRaidClearDTO dto = weeklyRaidClearCache.get(uuid);
        if (dto != null) {
            dto.setWeekStart(currentWeekStart);
            dto.setClearCount(newClearCount);
        }
        return newClearCount;
    }

    // 다른 채널에 있거나 접속 중이 아닌 대상도 지정할 수 있도록 Player 객체 없이 기록한다.
    public void setClearCount(String uuid, String nickname, int clearCount) {
        String currentWeekStart = getCurrentWeekStart();
        writeToDatabase(uuid, nickname, clearCount, currentWeekStart);

        WeeklyRaidClearDTO dto = weeklyRaidClearCache.get(uuid);
        if (dto != null) {
            dto.setWeekStart(currentWeekStart);
            dto.setClearCount(clearCount);
        }
    }

    // 초기화권 사용 시 DB 기준으로 횟수를 깎는다. 0 아래로는 내려가지 않는다. 감소 후 횟수를 반환한다.
    public int decreaseClearCount(Player player, int amount) {
        String uuid = player.getUniqueId().toString();
        String currentWeekStart = getCurrentWeekStart();
        Document document = weeklyRaidClearCollection.find(new Document("uuid", uuid)).first();

        int clearCount = 0;
        if (document != null && currentWeekStart.equals(document.getString("weekStart"))) {
            clearCount = document.getInteger("clearCount", 0);
        }
        int newClearCount = Math.max(0, clearCount - amount);
        writeToDatabase(uuid, player.getName(), newClearCount, currentWeekStart);

        WeeklyRaidClearDTO dto = weeklyRaidClearCache.get(uuid);
        if (dto != null) {
            dto.setWeekStart(currentWeekStart);
            dto.setClearCount(newClearCount);
        }
        return newClearCount;
    }

    // 이번 주 기록이 있는 모든 플레이어의 횟수를 delta 만큼 더하거나 뺀다. 0 ~ MAX_WEEKLY_CLEAR 범위로 맞춘다.
    // 지난 주 기록은 어차피 0 으로 취급되므로 건드리지 않는다. 변경된 문서 수를 반환한다.
    // DB 조회가 많으므로 비동기 스레드에서 호출해야 한다.
    public int adjustAllClearCount(int delta) {
        String currentWeekStart = getCurrentWeekStart();
        int changed = 0;
        for (Document document : weeklyRaidClearCollection.find(new Document("weekStart", currentWeekStart))) {
            int clearCount = document.getInteger("clearCount", 0);
            int newClearCount = Math.max(0, Math.min(MAX_WEEKLY_CLEAR, clearCount + delta));
            if (newClearCount == clearCount) {
                continue;
            }
            weeklyRaidClearCollection.updateOne(
                    new Document("uuid", document.getString("uuid")),
                    new Document("$set", new Document("clearCount", newClearCount)));
            changed++;
        }
        reloadCachedClearCounts();
        return changed;
    }

    // 현재 채널 메모리에 올라온 플레이어들의 스냅샷을 DB 값으로 다시 맞춘다.
    // 다른 채널에서 일괄 조정을 한 뒤 이 채널의 메모리를 맞출 때도 사용한다.
    public int reloadCachedClearCounts() {
        int reloaded = 0;
        for (WeeklyRaidClearDTO dto : weeklyRaidClearCache.values()) {
            Document document = weeklyRaidClearCollection.find(new Document("uuid", dto.getUuid())).first();
            if (document == null) {
                continue;
            }
            dto.setWeekStart(document.getString("weekStart"));
            dto.setClearCount(document.getInteger("clearCount", 0));
            reloaded++;
        }
        return reloaded;
    }

    public Document findByNickname(String nickname) {
        return weeklyRaidClearCollection.find(new Document("nickname", nickname)).first();
    }

    public WeeklyRaidClearDTO loadUserData(Player player) {
        Document document = weeklyRaidClearCollection.find(new Document("uuid", player.getUniqueId().toString())).first();
        if (document == null) {
            document = insertDefaultDocument(player);
        }

        WeeklyRaidClearDTO dto = WeeklyRaidClearDTO.builder()
                .uuid(document.getString("uuid"))
                .nickname(document.getString("nickname"))
                .clearCount(document.getInteger("clearCount", 0))
                .weekStart(document.getString("weekStart"))
                .build();

        weeklyRaidClearCache.put(dto.getUuid(), dto);
        return dto;
    }

    public void unloadUserData(Player player) {
        weeklyRaidClearCache.remove(player.getUniqueId().toString());
    }

    private void writeToDatabase(Player player, int clearCount, String weekStart) {
        writeToDatabase(player.getUniqueId().toString(), player.getName(), clearCount, weekStart);
    }

    private void writeToDatabase(String uuid, String nickname, int clearCount, String weekStart) {
        Document document = new Document()
                .append("uuid", uuid)
                .append("nickname", nickname)
                .append("clearCount", clearCount)
                .append("weekStart", weekStart);

        weeklyRaidClearCollection.replaceOne(new Document("uuid", uuid), document, new ReplaceOptions().upsert(true));
    }

    public Document insertDefaultDocument(Player player) {
        Document document = new Document()
                .append("uuid", player.getUniqueId().toString())
                .append("nickname", player.getName())
                .append("clearCount", 0)
                .append("weekStart", getCurrentWeekStart());
        weeklyRaidClearCollection.insertOne(document);

        return document;
    }
}
