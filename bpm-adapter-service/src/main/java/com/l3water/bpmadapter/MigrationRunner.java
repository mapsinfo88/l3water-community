package com.l3water.bpmadapter;

import java.sql.Connection;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class MigrationRunner implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    public MigrationRunner(@Qualifier("bpmJdbcTemplate") JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        try {
            requireDeployLogTable();
            requireActdeployidColumn();
            requireFormBindingTable();
        } catch (Exception e) {
            throw new IllegalStateException(
                    "BPM 数据库结构校验失败，已停止启动；请按 UPGRADE.md 和 db/migration/<release-id> 检查数据库、权限和手工增量。", e);
        }
    }

    private void requireDeployLogTable() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            SchemaMetadata.requireTable(connection, "bpm_version_deploy_log",
                    "缺少 bpm_version_deploy_log；启动器不自动建表");
        }
    }

    private void requireFormBindingTable() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            SchemaMetadata.requireTable(connection, "l3_form_binding",
                    "缺少 l3_form_binding；请按 db/migration/0.1.0-m0 执行手工增量，启动器不自动建表");
        }
    }

    private void requireActdeployidColumn() throws Exception {
        try (Connection connection = jdbc.getDataSource().getConnection()) {
            SchemaMetadata.requireColumn(connection, "bpm_definition_version", "ACTDEPLOYID",
                    "缺少 bpm_definition_version.ACTDEPLOYID；启动器不自动改列或回填");
        }
    }
}
