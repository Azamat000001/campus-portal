package ru.campus.portal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.campus.portal.model.PortalUserDetails;

@Service
public class AuditService {
    private final JdbcTemplate db;
    private final ObjectMapper json;
    public AuditService(JdbcTemplate db, ObjectMapper json) { this.db=db; this.json=json; }

    public List<Map<String,Object>> recent(int requestedLimit) {
        int limit=Math.max(1,Math.min(requestedLimit,500));
        return db.queryForList("SELECT a.id,a.action,a.object_type AS \"objectType\",a.object_id AS \"objectId\",a.old_value AS \"oldValue\",a.new_value AS \"newValue\",a.created_at AS \"createdAt\",u.username AS actor,u.role AS \"actorRole\" FROM audit_log a LEFT JOIN user_accounts u ON u.id=a.actor_account_id ORDER BY a.created_at DESC LIMIT ?",limit);
    }

    @Transactional
    public void record(PortalUserDetails actor, String action, String objectType, Long objectId, Object before, Object after) {
        try {
            db.update("INSERT INTO audit_log(actor_account_id,action,object_type,object_id,old_value,new_value) VALUES (?,?,?,?,?::jsonb,?::jsonb)",
                    actor == null ? null : actor.id(), action, objectType, objectId, encode(before), encode(after));
        } catch (JsonProcessingException e) { throw new IllegalStateException("Не удалось записать аудит", e); }
    }
    private String encode(Object value) throws JsonProcessingException { return value == null ? null : json.writeValueAsString(value); }
}
