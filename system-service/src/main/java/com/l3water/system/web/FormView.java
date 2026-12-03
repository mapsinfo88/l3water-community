package com.l3water.system.web;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record FormView(String formId, String title, List<FieldView> fields) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FieldView(
            String key,
            String type,
            String label,
            Boolean required,
            String hint,
            Boolean multiline,
            Integer maxLength,
            String unit,
            Double min,
            Double max,
            Integer decimals,
            Integer minCount,
            Integer maxCount,
            Boolean autoFillFromGps,
            List<OptionView> options) {
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record OptionView(String value, String label) {
    }
}
