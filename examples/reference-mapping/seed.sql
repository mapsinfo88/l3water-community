INSERT INTO `orchard_member` (`member_key`, `member_label`) VALUES
  ('MEM-A', 'Ari'),
  ('MEM-B', 'Bora');

INSERT INTO `orchard_task`
  (`task_key`, `display_no`, `task_state`, `site_label`, `assignee_key`, `assigned_at`, `priority_score`, `note_text`)
VALUES
  ('ORCH-1001', 'GREEN-001', '2', 'North greenhouse', 'MEM-A', TIMESTAMP '2026-01-02 03:04:05', 8, NULL),
  ('ORCH-1002', 'GREEN-002', NULL, 'South greenhouse', NULL, NULL, 3, 'Needs review'),
  ('ORCH-1003', 'GREEN-003', '5', 'West greenhouse', 'MEM-B', TIMESTAMP '2026-01-03 04:05:06', 10, 'Confirmed');
