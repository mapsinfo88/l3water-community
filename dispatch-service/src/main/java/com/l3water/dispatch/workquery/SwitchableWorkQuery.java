package com.l3water.dispatch.workquery;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.l3water.connector.WorkListQuery;
import com.l3water.connector.WorkOrderConnector;
import com.l3water.connector.jdbc.JdbcWorkOrderConnector;
import com.l3water.connector.mapping.MappingRelease;
import com.l3water.connector.mapping.MappingReleaseReader;
import com.l3water.connector.mapping.MappingValidator;
import com.l3water.connector.mapping.SqlMapping;
import com.l3water.connector.mapping.SqlMappingCompiler;
import com.l3water.connector.mapping.WorkListSqlCompiler;
import com.l3water.connector.mapping.YamlMappingLoader;
import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;
import com.l3water.dispatch.work.WorkDomain;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import jakarta.annotation.PreDestroy;
import javax.sql.DataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Primary
@Conditional(DispatchDbUrlPresentCondition.class)
public class SwitchableWorkQuery implements WorkQueryPort {

    static final String LOAD_ERROR = "MAPPING_RELEASE_LOAD_FAILED";
    private static final Logger log = LoggerFactory.getLogger(SwitchableWorkQuery.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final WorkQueryPort legacy;
    private final DataSource dataSource;
    private final String engine;
    private final String mappingLocation;
    private final boolean fileMapping;
    private final Path mappingDir;
    private final String mappingId;
    private final String consumerId = "dispatch-service";
    private final String instanceId = UUID.randomUUID().toString();
    private final Path consumerHealthFile;

    private volatile RuntimeState runtime;
    private volatile String consumerHealthError;
    private boolean closed;

    public SwitchableWorkQuery(JdbcWorkListQuery legacy, JdbcTemplate dispatchJdbcTemplate,
                               String engine, String mappingLocation) {
        this(legacy, dispatchJdbcTemplate, engine, mappingLocation, "");
    }

    @Autowired
    public SwitchableWorkQuery(JdbcWorkListQuery legacy,
                               JdbcTemplate dispatchJdbcTemplate,
                               @Value("${l3.work.query.engine:legacy}") String engine,
                               @Value("${l3.work.query.mapping:mappings/demo-work-order.yaml}") String mappingLocation,
                               @Value("${l3.mapping.dir:}") String mappingDir) {
        this.legacy = legacy;
        this.engine = engine == null ? "legacy" : engine.trim().toLowerCase();
        this.mappingLocation = mappingLocation == null ? "" : mappingLocation.trim();
        this.fileMapping = this.mappingLocation.startsWith("file:");
        this.dataSource = dispatchJdbcTemplate == null ? null : dispatchJdbcTemplate.getDataSource();
        this.mappingDir = blankToNull(mappingDir);
        boolean releaseMapping = "connector".equals(this.engine) && this.fileMapping;
        this.mappingId = this.mappingDir == null || !releaseMapping
                ? null : mappingIdOf(this.mappingLocation);
        this.consumerHealthFile = this.mappingDir == null || !releaseMapping ? null
                : this.mappingDir.resolve(".consumers")
                        .resolve(consumerId + "-" + instanceId + ".json").normalize();

        if (!"connector".equals(this.engine)) {
            this.runtime = new RuntimeState(null, null, null, null, null, null);
            return;
        }
        if (this.dataSource == null) {
            throw new IllegalStateException(
                    "l3.work.query.engine=connector 但取不到 DataSource，无法装配 connector");
        }

        if (this.fileMapping && this.mappingDir != null) {
            Optional<MappingRelease> active;
            try {
                active = MappingReleaseReader.readActive(this.mappingDir, this.mappingId);
            } catch (IOException | RuntimeException e) {
                writeConsumerHealth(new RuntimeState(null, null, null, null, null, LOAD_ERROR), false);
                throw new IllegalStateException("活动映射发布加载失败", e);
            }
            if (active.isEmpty()) {
                writeConsumerHealth(new RuntimeState(null, null, null, null, null, LOAD_ERROR), false);
                throw new IllegalStateException("没有已提交的活动映射发布：" + mappingId);
            }
            try {
                this.runtime = loadRelease(active.get());
            } catch (RuntimeException e) {
                writeConsumerHealth(new RuntimeState(null, null, null, null, null, LOAD_ERROR), false);
                throw new IllegalStateException("活动映射发布加载失败", e);
            }
        } else {
            SqlMapping mapping = YamlMappingLoader.loadByLocation(this.mappingLocation);
            this.runtime = new RuntimeState(mapping, new JdbcWorkOrderConnector(mapping, dataSource),
                    null, null, Instant.now(), null);
        }
        writeConsumerHealth(runtime);
        log.info("工单查询引擎=connector，映射={}，发布={}", mappingLocation, runtime.releaseId);
    }

    public String engine() {
        return runtime.connector() == null ? "legacy" : engine;
    }

    public MappingHealth health() {
        RuntimeState state = runtime;
        return new MappingHealth(engine(), mappingLocation, state.releaseId, state.sha256,
                state.loadedAt, state.loadError, consumerHealthError);
    }

    @Scheduled(fixedDelay = 5000)
    public synchronized void refresh() {
        RuntimeState current = runtime;
        if (closed || !"connector".equals(engine) || !fileMapping || mappingDir == null) {
            return;
        }
        try {
            Optional<MappingRelease> active = MappingReleaseReader.readActive(mappingDir, mappingId);
            if (active.isEmpty()) {
                fail(current);
                return;
            }
            MappingRelease release = active.get();
            if (release.releaseId().equals(current.releaseId())
                    && release.sha256().equals(current.sha256())) {
                if (current.loadError() != null) {
                    RuntimeState recovered = current.withLoadError(null);
                    runtime = recovered;
                    writeConsumerHealth(recovered);
                } else {
                    writeConsumerHealth(current);
                }
                return;
            }
            RuntimeState loaded = loadRelease(release);
            runtime = loaded;
            writeConsumerHealth(loaded);
            log.info("活动映射已切换：mapping={}, release={}, version={}, action={}",
                    mappingId, release.releaseId(), release.version(), release.action());
        } catch (IOException | RuntimeException e) {
            fail(current);
        }
    }

    @PreDestroy
    public synchronized void close() {
        closed = true;
        if (consumerHealthFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(safeConsumerHealthPath());
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            log.warn("注销映射消费者健康文件失败：instance={}, failure={}",
                    instanceId, e.getClass().getSimpleName());
        }
    }

    @Override
    public Page list(WorkDomain d, Filters f, int pageNo, int pageSize) {
        RuntimeState state = runtime;
        if (state.connector() == null) {
            return legacy.list(d, f, pageNo, pageSize);
        }
        String domainKey = d.resolveMappingKey(state.mapping().domains().keySet());
        WorkListQuery q = toQuery(f, pageNo, pageSize);
        var rows = state.connector().list(domainKey, q);
        long total = state.connector().count(domainKey, q);
        int pages = (int) ((total + pageSize - 1) / pageSize);
        return new Page(rows, pageNo, pageSize, total, pages);
    }

    @Override
    public Map<String, Object> detail(WorkDomain d, String id) {
        RuntimeState state = runtime;
        if (state.connector() == null) {
            return legacy.detail(d, id);
        }
        String domainKey = d.resolveMappingKey(state.mapping().domains().keySet());
        Map<String, Object> row = state.connector().detail(domainKey, id);
        return row == null ? null : new LinkedHashMap<>(row);
    }

    private RuntimeState loadRelease(MappingRelease release) {
        try {

            String yaml = MappingReleaseReader.readVerifiedYaml(mappingDir, release);
            SqlMapping mapping = YamlMappingLoader.load(yaml);
            return new RuntimeState(mapping, compile(mapping), release.releaseId(), release.sha256(),
                    Instant.now(), null);
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("活动映射发布加载失败", e);
        }
    }

    private WorkOrderConnector compile(SqlMapping mapping) {
        MappingValidator.Report report = MappingValidator.validate(mapping);
        if (report.hasErrors()) {
            throw new IllegalArgumentException("活动映射静态校验失败");
        }
        WorkListQuery query = WorkListQuery.of(null, null, null, null, null, 1, 20);
        if (mapping.domains().isEmpty()) {
            throw new IllegalArgumentException("活动映射缺少 domains");
        }
        for (WorkDomain domain : WorkDomain.values()) {
            String key = domain.resolveMappingKey(mapping.domains().keySet());
            requireCompiled(WorkListSqlCompiler.listQuery(mapping, key, query));
            requireCompiled(WorkListSqlCompiler.countQuery(mapping, key, query));
            requireCompiled(WorkListSqlCompiler.detailQuery(mapping, key, "compile-check"));
        }
        return new JdbcWorkOrderConnector(mapping, dataSource);
    }

    private static void requireCompiled(SqlMappingCompiler.CompiledSql compiled) {
        if (compiled.sql() == null || compiled.sql().isBlank() || compiled.sql().contains("${")) {
            throw new IllegalArgumentException("活动映射 SQL 未完整编译");
        }
    }

    private void fail(RuntimeState current) {
        RuntimeState failed = current.withLoadError(LOAD_ERROR);
        runtime = failed;
        writeConsumerHealth(failed);

        log.warn("活动映射发布加载失败，保留上一份可用映射：mapping={}, release={}",
                mappingId, current.releaseId());
    }

    private void writeConsumerHealth(RuntimeState state) {
        writeConsumerHealth(state, true);
    }

    private void writeConsumerHealth(RuntimeState state, boolean online) {
        if (consumerHealthFile == null) {
            return;
        }
        ConsumerHealth health = new ConsumerHealth(consumerId, instanceId, mappingId, state.releaseId(),
                state.sha256(), state.loadedAt() == null ? null : state.loadedAt().toString(),
                state.loadError(), (online ? Instant.now() : Instant.EPOCH).toString());
        try {
            Path healthFile = safeConsumerHealthPath();
            Files.createDirectories(healthFile.getParent());
            Path tmp = Files.createTempFile(healthFile.getParent(), ".consumer-", ".tmp");
            try {
                Files.write(tmp, JSON.writeValueAsBytes(health));
                try {
                    Files.move(tmp, healthFile, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException e) {
                    Files.move(tmp, healthFile, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(tmp);
            }
            consumerHealthError = null;
        } catch (IOException | SecurityException | IllegalArgumentException e) {
            consumerHealthError = "MAPPING_CONSUMER_HEALTH_WRITE_FAILED";
            try {
                Files.deleteIfExists(safeConsumerHealthPath());
            } catch (IOException | SecurityException | IllegalArgumentException cleanup) {
                log.debug("清理过期消费者健康文件失败：instance={}", instanceId);
            }
            log.warn("写入映射消费者健康文件失败：instance={}, failure={}",
                    instanceId, e.getClass().getSimpleName());
        }
    }

    private Path safeConsumerHealthPath() {
        Path root = mappingDir.toAbsolutePath().normalize();
        if (Files.isSymbolicLink(root)
                || (Files.exists(root) && !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS))) {
            throw new IllegalArgumentException("映射根目录不允许是符号链接或非目录");
        }
        Path current = root;
        for (Path part : root.relativize(consumerHealthFile)) {
            current = current.resolve(part);
            if (Files.isSymbolicLink(current)) {
                throw new IllegalArgumentException("消费者健康路径不允许经过符号链接");
            }
        }
        return consumerHealthFile;
    }

    private static String mappingIdOf(String location) {
        if (!location.startsWith("file:")) {
            throw new IllegalArgumentException("配置映射目录时映射位置必须使用 file: 前缀");
        }
        String path = location.substring("file:".length());
        if (path.isBlank()) {
            throw new IllegalArgumentException("file: 映射位置不能为空");
        }
        Path fileName = Path.of(path).getFileName();
        if (fileName == null || !fileName.toString().endsWith(".yaml")) {
            throw new IllegalArgumentException("外部映射文件名必须以 .yaml 结尾");
        }
        return fileName.toString().substring(0, fileName.toString().length() - ".yaml".length());
    }

    private static Path blankToNull(String value) {
        return value == null || value.isBlank() ? null : Path.of(value.trim()).toAbsolutePath().normalize();
    }

    private static WorkListQuery toQuery(Filters f, int pageNo, int pageSize) {
        if (f == null) {
            return WorkListQuery.of(null, null, null, null, null, pageNo, pageSize);
        }
        return WorkListQuery.of(
                f.taskStatuses() == null ? null : new java.util.ArrayList<>(f.taskStatuses()),
                f.startTime(), f.endTime(), f.keyword(),
                f.operators() == null ? null : new java.util.ArrayList<>(f.operators()),
                pageNo, pageSize);
    }

    public record MappingHealth(String engine, String mappingLocation, String releaseId,
                                String sha256, Instant loadedAt, String loadError,
                                String consumerHealthError) {
    }

    private record ConsumerHealth(String consumerId, String instanceId, String mappingId,
                                  String releaseId, String sha256, String loadedAt, String loadError,
                                  String heartbeatAt) {
    }

    private record RuntimeState(SqlMapping mapping, WorkOrderConnector connector, String releaseId,
                                String sha256, Instant loadedAt, String loadError) {
        private RuntimeState withLoadError(String error) {
            return new RuntimeState(mapping, connector, releaseId, sha256, loadedAt, error);
        }
    }
}
