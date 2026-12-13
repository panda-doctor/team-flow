package com.teamflow.common.api;

import com.teamflow.common.error.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class ApiResponseTest {

    @Test
    void successCarriesCodeMessageDataAndTimestamp() {
        ApiResponse<String> response = ApiResponse.success("payload");

        assertEquals("SUCCESS", response.code());
        assertEquals("success", response.message());
        assertEquals("payload", response.data());
        assertNotNull(response.timestamp());
    }

    @Test
    void errorUsesStableCodeAndNullData() {
        ApiResponse<Void> response = ApiResponse.error(ErrorCode.RESOURCE_NOT_FOUND, "not found");

        assertEquals("RESOURCE_NOT_FOUND", response.code());
        assertEquals("not found", response.message());
        assertNull(response.data());
    }
}
