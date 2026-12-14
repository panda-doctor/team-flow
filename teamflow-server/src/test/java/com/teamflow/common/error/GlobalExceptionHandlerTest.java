package com.teamflow.common.error;

import com.teamflow.common.api.ApiResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统一错误出口的契约测试：400/404/409/500 与稳定错误码、不泄露堆栈。
 */
class GlobalExceptionHandlerTest {

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StubController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void businessExceptionMapsTo404() throws Exception {
        mockMvc.perform(post("/stub/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.data").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void invalidStateTransitionMapsTo409() throws Exception {
        mockMvc.perform(post("/stub/transition"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATE_TRANSITION"));
    }

    @Test
    void validationFailureMapsTo400WithFieldMessage() throws Exception {
        mockMvc.perform(post("/stub/payload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("name")));
    }

    @Test
    void malformedJsonMapsTo400() throws Exception {
        mockMvc.perform(post("/stub/payload")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{oops}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void unexpectedExceptionMapsTo500WithoutInternalDetails() throws Exception {
        mockMvc.perform(post("/stub/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("Internal server error"));
    }

    @Test
    void invalidEnumParameterMapsTo400() throws Exception {
        mockMvc.perform(get("/stub/typed").param("status", "BOGUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void invalidPathVariableMapsTo400() throws Exception {
        mockMvc.perform(get("/stub/numeric/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void missingRequiredParameterMapsTo400() throws Exception {
        mockMvc.perform(get("/stub/required"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @RestController
    static class StubController {

        @PostMapping("/stub/missing")
        void missing() {
            throw new BusinessException(ErrorCode.RESOURCE_NOT_FOUND, "资源不存在");
        }

        @PostMapping("/stub/transition")
        void transition() {
            throw new BusinessException(ErrorCode.INVALID_STATE_TRANSITION, "非法状态转换");
        }

        @PostMapping("/stub/payload")
        void payload(@Valid @RequestBody StubPayload request) {
            // 仅用于触发参数校验
        }

        @PostMapping("/stub/boom")
        void boom() {
            throw new IllegalStateException("数据库密码是 secret");
        }

        @GetMapping("/stub/typed")
        void typed(@RequestParam DemoStatus status) {
            // 仅用于触发枚举参数转换
        }

        @GetMapping("/stub/numeric/{id}")
        void numeric(@PathVariable Long id) {
            // 仅用于触发数字路径变量转换
        }

        @GetMapping("/stub/required")
        void required(@RequestParam String q) {
            // 仅用于触发缺少必要参数
        }
    }

    record StubPayload(@NotBlank String name) {
    }

    enum DemoStatus {
        OK
    }
}
