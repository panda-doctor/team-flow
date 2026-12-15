-- 评论通知只保留 taskId/commentId 与安全提示文案，不再保存评论正文摘录。
-- 清理历史通知以及尚未投递的 COMMENT_ADDED Outbox 事件中的 excerpt。
UPDATE notifications
SET payload_json = payload_json - 'excerpt'
WHERE type = 'COMMENT_ADDED'
  AND payload_json ? 'excerpt';

UPDATE outbox_events
SET payload = jsonb_set(payload, '{data}', (payload -> 'data') - 'excerpt', false)
WHERE event_type = 'COMMENT_ADDED'
  AND jsonb_typeof(payload -> 'data') = 'object'
  AND (payload -> 'data') ? 'excerpt';
