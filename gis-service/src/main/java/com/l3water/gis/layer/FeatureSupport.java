package com.l3water.gis.layer;

import java.math.BigDecimal;
import java.math.RoundingMode;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

final class FeatureSupport {

    private FeatureSupport() {
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    static JsonNode featuresOf(JsonNode collection) {
        JsonNode features = collection == null ? null : collection.path("features");
        return features != null && features.isArray() ? features : MAPPER.createArrayNode();
    }

    static String textOf(JsonNode node) {
        return node == null || node.isMissingNode() || node.isNull() || node.isContainerNode()
                ? ""
                : node.asText().trim();
    }

    static double lengthOf(JsonNode properties) {
        JsonNode node = properties == null ? null : properties.path("LLENGTH");
        if (node == null) {
            return 0;
        }
        double value;
        if (node.isNumber()) {
            value = node.asDouble();
        } else if (node.isTextual()) {
            try {
                value = Double.parseDouble(node.asText().trim());
            } catch (NumberFormatException e) {
                return 0;
            }
        } else {
            return 0;
        }
        return Double.isFinite(value) && value > 0 ? value : 0;
    }

    static double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    static double round3(double value) {
        return BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).doubleValue();
    }

    static double round6(double value) {
        return BigDecimal.valueOf(value).setScale(6, RoundingMode.HALF_UP).doubleValue();
    }
}
