package com.l3water.dispatch.workquery;

import com.l3water.dispatch.config.DispatchDbUrlPresentCondition;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.context.annotation.Conditional;
import org.springframework.stereotype.Component;

@Component
@Conditional(DispatchDbUrlPresentCondition.class)
public class MappingReleaseHealthContributor implements HealthIndicator {

    private final SwitchableWorkQuery query;

    public MappingReleaseHealthContributor(SwitchableWorkQuery query) {
        this.query = query;
    }

    @Override
    public Health health() {
        SwitchableWorkQuery.MappingHealth state = query.health();
        Health.Builder builder = state.loadError() == null && state.consumerHealthError() == null
                ? Health.up() : Health.down();
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("engine", state.engine());
        details.put("mappingLocation", state.mappingLocation());
        details.put("releaseId", state.releaseId());
        details.put("sha256", state.sha256());
        details.put("loadedAt", state.loadedAt());
        details.put("loadError", state.loadError());
        details.put("consumerHealthError", state.consumerHealthError());
        return builder.withDetails(details).build();
    }
}
