-- 受控运维：列出进入 DEAD 的 Outbox 事件，供排查与决定是否重投。
-- 用法：psql -U <db_user> -d <db_name> -f outbox-dead-list.sql
SELECT id, event_id, workspace_id, event_type, aggregate_id,
       retry_count, last_error, created_at
FROM outbox_events
WHERE status = 'DEAD'
ORDER BY id;
