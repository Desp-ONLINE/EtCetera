package org.swlab.etcetera.Repositories;

import com.mongodb.client.MongoCollection;
import com.mongodb.client.model.FindOneAndUpdateOptions;
import com.mongodb.client.model.ReturnDocument;
import com.mongodb.client.model.UpdateOptions;
import org.bson.Document;
import org.swlab.etcetera.Database.DatabaseRegister;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 특수무기 획득권 보관함. 아이템 대신 유저별 개수로 DB 에 저장한다.
 * 문서 형식 : { uuid, nickname, tickets: { "<무기 이름>": 개수 } }
 * 여러 채널에서 동시에 접근해도 꼬이지 않도록 증감은 모두 $inc 원자 연산으로 처리한다.
 */
public class SpecialWeaponTicketRepository {

    private static SpecialWeaponTicketRepository instance;

    private final MongoCollection<Document> collection =
            DatabaseRegister.getInstance().getMongoDatabase().getCollection("SpecialWeaponTicket");

    public static SpecialWeaponTicketRepository getInstance() {
        if (instance == null) {
            instance = new SpecialWeaponTicketRepository();
        }
        return instance;
    }

    /** 무기 이름별 보유 개수 (0 개는 제외). */
    public Map<String, Integer> getTickets(String uuid) {
        Map<String, Integer> result = new LinkedHashMap<>();
        Document document = collection.find(new Document("uuid", uuid)).first();
        if (document == null) return result;
        Document tickets = document.get("tickets", Document.class);
        if (tickets == null) return result;
        for (Map.Entry<String, Object> entry : tickets.entrySet()) {
            if (entry.getValue() instanceof Number number && number.intValue() > 0) {
                result.put(entry.getKey(), number.intValue());
            }
        }
        return result;
    }

    public int getCount(String uuid, String name) {
        return getTickets(uuid).getOrDefault(name, 0);
    }

    public void add(String uuid, String nickname, String name, int amount) {
        if (amount <= 0) return;
        collection.updateOne(
                new Document("uuid", uuid),
                new Document("$inc", new Document("tickets." + name, amount))
                        .append("$set", new Document("nickname", nickname)),
                new UpdateOptions().upsert(true));
    }

    /** 보유량이 amount 이상일 때만 차감한다. 부족하면 차감하지 않고 false. */
    public boolean consume(String uuid, String name, int amount) {
        if (amount <= 0) return false;
        String field = "tickets." + name;
        Document updated = collection.findOneAndUpdate(
                new Document("uuid", uuid).append(field, new Document("$gte", amount)),
                new Document("$inc", new Document(field, -amount)),
                new FindOneAndUpdateOptions().returnDocument(ReturnDocument.AFTER));
        return updated != null;
    }
}
