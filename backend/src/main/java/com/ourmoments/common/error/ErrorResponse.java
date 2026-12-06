package com.ourmoments.common.error;

import java.util.List;

public record ErrorResponse(String code, String message, List<FieldViolation> fields) {
}
