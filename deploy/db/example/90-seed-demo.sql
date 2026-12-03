















USE `sjspipe`;



CREATE TABLE IF NOT EXISTS sys_token_revoke (
    jti        VARCHAR(64) NOT NULL,
    revoked_at BIGINT      NOT NULL,
    expires_at BIGINT      NOT NULL,
    PRIMARY KEY (jti),
    KEY idx_token_revoke_expires (expires_at)
) ENGINE = InnoDB;


INSERT INTO sys_user (ID, USERNAME, REALNAME, PASSWORD, STATUS, PWD_UPDATED_AT)
SELECT 1001, 'admin', '演示管理员', '{plain}Demo@2026', '1', NOW()
WHERE NOT EXISTS (SELECT 1 FROM sys_user WHERE USERNAME = 'admin');



INSERT INTO event
  (Event_ID, Event_Des, Event_Addr, Event_Level, Reg_Time, Is_Reg, Create_Time)
SELECT 'DEMO-EVENT-001', '演示：管网压力异常', '演示路 1 号', '1', NOW(), 0, NOW()
WHERE NOT EXISTS (SELECT 1 FROM event WHERE Event_ID = 'DEMO-EVENT-001');
