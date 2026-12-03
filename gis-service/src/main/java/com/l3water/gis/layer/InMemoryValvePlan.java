package com.l3water.gis.layer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

import com.l3water.gis.layer.ValvePlanPort.Plan;
import com.l3water.gis.layer.ValvePlanPort.Summary;

@Configuration
@Profile("test")
public class InMemoryValvePlan {

    @Bean
    public ValvePlanPort inMemoryValvePlanPort() {
        return new Impl();
    }

    static class Impl implements ValvePlanPort {

        private final Map<String, Plan> rows = new LinkedHashMap<>();

        @Override
        public synchronized List<Summary> list() {
            List<Summary> out = new ArrayList<>();
            for (Plan p : rows.values()) {
                out.add(new Summary(
                        p.name(), p.kind(), p.edgeId(), p.sourceNodeId(), p.createdAt(), p.createdBy()));
            }
            out.sort(Comparator.comparing(Summary::createdAt).reversed()
                    .thenComparing(Summary::name));
            return out;
        }

        @Override
        public synchronized Plan findByName(String name) {
            return rows.get(name);
        }

        @Override
        public synchronized boolean insert(Plan plan) {
            if (rows.containsKey(plan.name())) {
                return false;
            }
            rows.put(plan.name(), plan);
            return true;
        }

        @Override
        public synchronized boolean delete(String name) {
            return rows.remove(name) != null;
        }
    }
}
