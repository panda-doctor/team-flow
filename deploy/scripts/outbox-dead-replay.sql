-- 受控运维：将指定 DEAD 事件重投，重置重试次数与租约，由后台 worker 重新领取。
-- 用法：psql -v outbox_id=123 -U <db_user> -d <db_name> -f outbox-dead-replay.sql
UPDATE outbox_events
SET status = 'PENDING',
    retry_count = 0,
    next_attempt_at = now(),
    lease_token = NULL,
    last_error = NULL
WHERE id = :outbox_id
  AND status = 'DEAD'
RETURNING id, event_id, workspace_id, event_type;
