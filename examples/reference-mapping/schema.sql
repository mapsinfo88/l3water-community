DROP TABLE IF EXISTS `orchard_task`;
DROP TABLE IF EXISTS `orchard_member`;

CREATE TABLE `orchard_member` (
  `member_key` VARCHAR(32) NOT NULL PRIMARY KEY,
  `member_label` VARCHAR(80) NOT NULL
);

CREATE TABLE `orchard_task` (
  `task_key` VARCHAR(32) NOT NULL PRIMARY KEY,
  `display_no` VARCHAR(32) NOT NULL,
  `task_state` VARCHAR(8) NULL,
  `site_label` VARCHAR(120) NOT NULL,
  `assignee_key` VARCHAR(32) NULL,
  `assigned_at` DATETIME NULL,
  `priority_score` INTEGER NOT NULL,
  `note_text` VARCHAR(240) NULL,
  CONSTRAINT `fk_orchard_task_member`
    FOREIGN KEY (`assignee_key`) REFERENCES `orchard_member` (`member_key`)
);
