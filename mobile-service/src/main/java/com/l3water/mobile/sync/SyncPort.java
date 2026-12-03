package com.l3water.mobile.sync;

import java.util.List;

public interface SyncPort {

    BatchResult submit(String userId, String bearer, String batchNum, List<SyncItem> items);

    record BatchResult(
            String batchNum,
            int total,
            int success,
            int failed,
            boolean duplicate,
            List<SyncResult> results
    ) {
    }
}
