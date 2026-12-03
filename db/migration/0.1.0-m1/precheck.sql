

DROP PROCEDURE IF EXISTS `_l3_precheck_0_1_0_m1_schema_version`;
DELIMITER $$
CREATE PROCEDURE `_l3_precheck_0_1_0_m1_schema_version`()
BEGIN
  IF DATABASE() IS NULL OR DATABASE() = '' THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: 必须显式选择目标 schema';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding'
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: 缺少 0.1.0-m0 的 l3_form_binding';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding' AND ENGINE = 'InnoDB'
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_form_binding 必须使用 InnoDB';
  END IF;

  IF (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding'
  ) <> 6 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_form_binding 列数不是 6';
  END IF;

  IF (
    SELECT COUNT(*) FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding'
      AND (
        (COLUMN_NAME = 'ID' AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'NO')
        OR (COLUMN_NAME = 'VERSIONID' AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'NO')
        OR (COLUMN_NAME = 'NODEID' AND COLUMN_TYPE = 'varchar(128)' AND IS_NULLABLE = 'NO')
        OR (COLUMN_NAME = 'FORM_ID' AND COLUMN_TYPE = 'varchar(128)' AND IS_NULLABLE = 'NO')
        OR (COLUMN_NAME = 'UPDATED_AT' AND COLUMN_TYPE = 'datetime' AND IS_NULLABLE = 'NO')
        OR (COLUMN_NAME = 'UPDATED_BY' AND COLUMN_TYPE = 'varchar(64)' AND IS_NULLABLE = 'YES')
      )
  ) <> 6 THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_form_binding 列类型或非空约束不兼容';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding' AND INDEX_NAME = 'PRIMARY'
      AND NON_UNIQUE = 0
    GROUP BY INDEX_NAME
    HAVING COUNT(*) = 1
      AND SUM(COLUMN_NAME = 'ID' AND SEQ_IN_INDEX = 1) = 1
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_form_binding 缺少 ID 主键';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding'
      AND INDEX_NAME = 'uk_binding_version_node'
      AND NON_UNIQUE = 0
    GROUP BY INDEX_NAME
    HAVING COUNT(*) = 2
      AND SUM(COLUMN_NAME = 'VERSIONID' AND SEQ_IN_INDEX = 1) = 1
      AND SUM(COLUMN_NAME = 'NODEID' AND SEQ_IN_INDEX = 2) = 1
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_form_binding 缺少版本+节点唯一索引';
  END IF;

  IF NOT EXISTS (
    SELECT 1 FROM information_schema.STATISTICS
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_form_binding'
      AND INDEX_NAME = 'idx_binding_version'
      AND NON_UNIQUE = 1
    GROUP BY INDEX_NAME
    HAVING COUNT(*) = 1
      AND SUM(COLUMN_NAME = 'VERSIONID' AND SEQ_IN_INDEX = 1) = 1
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_form_binding 缺少版本查询索引';
  END IF;

  
  
  
  
  
  IF EXISTS (
    SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_token_revoke'
  ) THEN
    IF (
      SELECT COUNT(*) FROM information_schema.COLUMNS
      WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'sys_token_revoke'
        AND (
          (COLUMN_NAME = 'revoked_at' AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO')
          OR (COLUMN_NAME = 'expires_at' AND DATA_TYPE = 'bigint' AND IS_NULLABLE = 'NO')
        )
    ) <> 2 THEN
      SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: sys_token_revoke.revoked_at/expires_at 必须为 BIGINT NOT NULL（代码按秒级 epoch 绑定，见 F-25）';
    END IF;
  END IF;

  IF EXISTS (
    SELECT 1 FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'l3_schema_version'
  ) THEN
    SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'L3 precheck: l3_schema_version 已存在；请核对台账或按回退方案处理';
  END IF;
END$$
DELIMITER ;
CALL `_l3_precheck_0_1_0_m1_schema_version`();
DROP PROCEDURE `_l3_precheck_0_1_0_m1_schema_version`;
SELECT 'L3 precheck OK' AS result;
