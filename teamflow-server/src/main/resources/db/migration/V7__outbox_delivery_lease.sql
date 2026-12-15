-- V7: Outbox 投递租约 fencing 与失败原因，防止过期 worker 回写已发布/重领事件。
ALTER TABLE outbox_events ADD COLUMN lease_token UUID;
ALTER TABLE outbox_events ADD COLUMN last_error TEXT;
