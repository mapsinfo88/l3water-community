





CREATE DATABASE IF NOT EXISTS `sjspipe` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
USE `sjspipe`;

DROP TABLE IF EXISTS `sys_user`;
CREATE TABLE `sys_user` (
  `ID` VARCHAR(64) NOT NULL COMMENT '主键',
  `USERNAME` VARCHAR(64) NOT NULL COMMENT '登录名',
  `REALNAME` VARCHAR(64) DEFAULT NULL COMMENT '姓名（姓名本身是演示值，非真实人员）',
  `PASSWORD` VARCHAR(128) NOT NULL COMMENT '{plain} 前缀=存量明文，首登自动升 PBKDF2',
  `STATUS` CHAR(1) DEFAULT '1' COMMENT '1=启用',
  `PWD_UPDATED_AT` DATETIME DEFAULT NULL COMMENT '口令更新时间（到期检查用）',
  PRIMARY KEY (`ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='sys_user（demo 虚构数据）';

DROP TABLE IF EXISTS `sys_token_revoke`;
CREATE TABLE `sys_token_revoke` (
  `jti` VARCHAR(64) NOT NULL COMMENT 'JWT id',
  `revoked_at` BIGINT NOT NULL COMMENT '吊销时间戳',
  `expires_at` BIGINT NOT NULL COMMENT '过期时间戳',
  PRIMARY KEY (`jti`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='sys_token_revoke（demo 虚构数据）';


INSERT INTO sys_user (ID, USERNAME, REALNAME, PASSWORD, STATUS, PWD_UPDATED_AT)
VALUES ('demo-admin-0001', 'admin', '演示管理员', '{plain}Demo@2026', '1', NOW());

DROP TABLE IF EXISTS `demo_event`;
CREATE TABLE `demo_event` (
  `Demo_ID` VARCHAR(64) NOT NULL,
  `Demo_Source` VARCHAR(64) DEFAULT NULL,
  `Demo_Des` VARCHAR(500) DEFAULT NULL,
  `Demo_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_Level` VARCHAR(16) DEFAULT NULL,
  `Demo_Reg_Time` DATETIME DEFAULT NULL,
  `Demo_Is_Reg` INT DEFAULT NULL COMMENT '1=已立案 2=已派单 0=待立案 -1=不予立案',
  `Demo_Addr_X` DECIMAL(12,8) DEFAULT NULL,
  `Demo_Addr_Y` DECIMAL(12,8) DEFAULT NULL,
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_User_Tel` VARCHAR(32) DEFAULT NULL,
  `Demo_Video` VARCHAR(255) DEFAULT NULL,
  `Demo_Image` VARCHAR(255) DEFAULT NULL,
  `Demo_Reason` VARCHAR(255) DEFAULT NULL,
  `Demo_Limit_Time` DATETIME DEFAULT NULL,
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_event（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_event_ref`;
CREATE TABLE `demo_event_ref` (
  `Demo_Ref_ID` VARCHAR(64) NOT NULL COMMENT '事件主键引用',
  `Demo_User_ID` VARCHAR(64) DEFAULT NULL COMMENT '报案人（sys_user.ID）',
  PRIMARY KEY (`Demo_Ref_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_event_ref（demo 虚构数据）';


INSERT INTO demo_event (Demo_ID, Demo_Source, Demo_Des, Demo_Addr, Demo_Level, Demo_Reg_Time, Demo_Is_Reg, Demo_Addr_X, Demo_Addr_Y, Demo_Create_Time, Demo_User_Tel, Demo_Send_Time) VALUES
('E-0001', 'SRC-A', 'demo 管网压力异常上报（演示数据）', 'demo 市解放路 1 号', '1', '2026-11-20 09:00:00', 1, 116.397128, 39.916527, '2026-11-20 08:30:00', '13800000000', '2026-11-20 10:00:00'),
('E-0002', 'SRC-B', 'demo 表井冒水（演示数据）', 'demo 市建设路 2 号', '2', '2026-11-21 09:00:00', 0, 116.398000, 39.917000, '2026-11-21 08:30:00', '13800000001', NULL),
('E-0003', 'SRC-A', 'demo 消防栓漏水（演示数据）', 'demo 市人民路 3 号', '1', '2026-11-22 09:00:00', 2, 116.399000, 39.918000, '2026-11-22 08:30:00', '13800000002', '2026-11-22 11:00:00');
INSERT INTO demo_event_ref (Demo_Ref_ID, Demo_User_ID) VALUES ('E-0001', 'demo-admin-0001');

DROP TABLE IF EXISTS `demo_work_leak`;
CREATE TABLE `demo_work_leak` (
  `Demo_Leak_ID` VARCHAR(64) NOT NULL,
  `Demo_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单',
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  `Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号',
  `Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）',
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Name` VARCHAR(128) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_Finish_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_Leak_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_work_leak（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_work_equip`;
CREATE TABLE `demo_work_equip` (
  `Demo_Form_ID` VARCHAR(64) NOT NULL,
  `Demo_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单',
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  `Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号',
  `Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）',
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Name` VARCHAR(128) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_Finish_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_Form_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_work_equip（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_work_repair`;
CREATE TABLE `demo_work_repair` (
  `Demo_Repair_ID` VARCHAR(64) NOT NULL,
  `Demo_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单',
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  `Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号',
  `Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）',
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Name` VARCHAR(128) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_Finish_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_Repair_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_work_repair（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_work_water`;
CREATE TABLE `demo_work_water` (
  `Demo_Water_ID` VARCHAR(64) NOT NULL,
  `Demo_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单',
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  `Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号',
  `Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）',
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Name` VARCHAR(128) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_Finish_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_Water_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_work_water（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_work_locate`;
CREATE TABLE `demo_work_locate` (
  `Demo_Loc_ID` VARCHAR(64) NOT NULL,
  `Demo_Loc_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单',
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  `Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号',
  `Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）',
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Name` VARCHAR(128) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_Finish_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_Loc_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_work_locate（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_work_supply`;
CREATE TABLE `demo_work_supply` (
  `Demo_Supply_ID` VARCHAR(64) NOT NULL,
  `Demo_Addr` VARCHAR(255) DEFAULT NULL,
  `Demo_State` VARCHAR(16) DEFAULT NULL COMMENT '1=待处理 2=处理中 3=已完成 -1=退单',
  `Demo_Send_Time` DATETIME DEFAULT NULL,
  `Demo_Code` VARCHAR(64) DEFAULT NULL COMMENT '工单单号',
  `Demo_Operator` VARCHAR(64) DEFAULT NULL COMMENT '接单人（sys_user.ID）',
  `Demo_Batch` VARCHAR(64) DEFAULT NULL,
  `Demo_Name` VARCHAR(128) DEFAULT NULL,
  `Demo_Create_Time` DATETIME DEFAULT NULL,
  `Demo_Finish_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Demo_Supply_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_work_supply（demo 虚构数据）';


INSERT INTO demo_work_leak (Demo_Leak_ID, Demo_Addr, Demo_State, Demo_Send_Time, Demo_Code, Demo_Operator, Demo_Batch, Demo_Name, Demo_Create_Time) VALUES
('W-0001', 'demo 市解放路 1 号', '2', '2026-11-20 10:00:00', 'DOC-2026-001', 'demo-admin-0001', 'B-0001', 'demo 测漏工单一', '2026-11-20 09:30:00'),
('W-0002', 'demo 市人民路 3 号', '3', '2026-11-22 11:00:00', 'DOC-2026-002', 'demo-admin-0001', 'B-0002', 'demo 测漏工单二', '2026-11-22 09:30:00');

DROP TABLE IF EXISTS `attachment`;
CREATE TABLE `attachment` (
  `Id` VARCHAR(64) NOT NULL,
  `Batch_Num` VARCHAR(64) DEFAULT NULL,
  `File_Name` VARCHAR(255) DEFAULT NULL,
  `File_Suffixes` VARCHAR(16) DEFAULT NULL,
  `Path` VARCHAR(255) DEFAULT NULL,
  `From_User` VARCHAR(64) DEFAULT NULL,
  `Create_Time` DATETIME DEFAULT NULL,
  PRIMARY KEY (`Id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='attachment（demo 虚构数据）';

DROP TABLE IF EXISTS `demo_cut_reason`;
CREATE TABLE `demo_cut_reason` (
  `Demo_Cut_ID` VARCHAR(64) NOT NULL,
  `Demo_Cut_Reason` VARCHAR(255) DEFAULT NULL,
  PRIMARY KEY (`Demo_Cut_ID`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='demo_cut_reason（demo 虚构数据）';

INSERT INTO attachment (Id, Batch_Num, File_Name, File_Suffixes, Path, From_User, Create_Time)
VALUES ('A-0001', 'B-0001', 'demo 现场照片.jpg', 'jpg', '/demo/attach/A-0001.jpg', 'demo-admin-0001', '2026-11-20 10:05:00');






