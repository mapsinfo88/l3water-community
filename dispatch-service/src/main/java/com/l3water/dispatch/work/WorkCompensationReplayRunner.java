package com.l3water.dispatch.work;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class WorkCompensationReplayRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WorkCompensationReplayRunner.class);

    private final WorkCompensationReplay replay;
    private final int limit;

    public WorkCompensationReplayRunner(WorkCompensationReplay replay,
                                        @Value("${l3.compensation.replay-on-start:0}") int limit) {
        this.replay = replay;
        this.limit = limit;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (limit <= 0) {
            return;
        }
        log.info("按启动参数重放补偿台账，上限 {} 条", limit);
        try {
            int ok = replay.replay(limit);
            log.info("补偿重放完成：成功 {} 条（剩余 pending 请用对账脚本或再次启动查看）", ok);
        } catch (RuntimeException e) {

            log.error("补偿重放异常，已跳过；台账内容未丢失", e);
        }
    }
}
