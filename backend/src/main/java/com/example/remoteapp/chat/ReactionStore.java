package com.example.remoteapp.chat;

import com.example.remoteapp.chat.dto.ReactionResponse;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Lưu reaction idempotent bằng unique index, thuộc module chat.
 * @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
@Repository
public class ReactionStore {
    public static final Map<String, String> EMOJI = Map.of("thumbsup", "👍", "heart", "❤️", "laugh", "😂", "tada", "🎉", "eyes", "👀", "check", "✅");
    private final JdbcTemplate jdbc;
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public ReactionStore(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public void set(UUID messageId, UUID actorId, String key, boolean added) {
        if (added) jdbc.update("insert into message_reactions(id,message_id,user_id,emoji_key) values (?,?,?,?) on conflict do nothing", UUID.randomUUID(), messageId, actorId, key);
        else jdbc.update("delete from message_reactions where message_id=? and user_id=? and emoji_key=?", messageId, actorId, key);
    }
    /** @reference docs/plan-backend/03-chuc-nang-dac-ta-va-implementation.md §F2 */
    public List<ReactionResponse> list(UUID messageId) {
        return jdbc.query("select emoji_key, user_id from message_reactions where message_id=? order by emoji_key,created_at", (rs, row) -> Map.entry(rs.getString(1), rs.getObject(2, UUID.class)), messageId)
                .stream().collect(java.util.stream.Collectors.groupingBy(Map.Entry::getKey, java.util.TreeMap::new,
                    java.util.stream.Collectors.mapping(Map.Entry::getValue, java.util.stream.Collectors.toList())))
                .entrySet().stream().map(entry -> new ReactionResponse(entry.getKey(), EMOJI.get(entry.getKey()), entry.getValue().size(), entry.getValue())).toList();
    }
}
