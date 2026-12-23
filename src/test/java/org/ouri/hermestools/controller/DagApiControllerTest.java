package org.ouri.hermestools.controller;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * DAG 契约面接口测试(裸 JSON 结构,Python live 解析依赖).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@SpringBootTest
@AutoConfigureMockMvc
class DagApiControllerTest {

    /** 静态临时目录(@DynamicPropertySource 要求静态可用) */
    @TempDir
    static Path tempDir;

    private static final String SAMPLE_JSON = """
            {
              "version": 1, "task": "契约面样例", "requirement": "r",
              "created": "2026-11-21T10:00:00+08:00", "updated": "2026-11-21T10:35:07+08:00",
              "state": "running",
              "nodes": [
                {"id":"A10.general","title":"解析","type":"general","status":"passed","deps":[],
                 "owner":"code","assign_ts":null,"started":null,"finished":null,"attempts":1,
                 "proc":null,"comments":[],"result":null},
                {"id":"C1.dev","title":"裁定","type":"dev","status":"arbitration","deps":["A10.general"],
                 "owner":null,"assign_ts":null,"started":null,"finished":null,"attempts":0,
                 "proc":null,"comments":[],"result":null}
              ]
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    /**
     * 注册指向临时目录的 dag.json 路径(内容在每个用例前重置).
     *
     * @param registry 动态属性注册器
     */
    @DynamicPropertySource
    static void dagProperties(DynamicPropertyRegistry registry) {
        registry.add("hermes.tools.dag.file-path", () -> tempDir.resolve("dag.json").toString());
    }

    /**
     * 每个用例前重置样例文件(用例间互不污染).
     *
     * @throws Exception 写样例失败
     */
    @BeforeEach
    void resetSample() throws Exception {
        Files.writeString(tempDir.resolve("dag.json"), SAMPLE_JSON, StandardCharsets.UTF_8);
    }

    @Test
    void testGetDagReturnsBareContractJson() throws Exception {
        mockMvc.perform(get("/api/dag"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.task").value("契约面样例"))
                .andExpect(jsonPath("$.state").value("running"))
                .andExpect(jsonPath("$.nodes.length()").value(2))
                // 裸 JSON:不存在 Result 包装的 code 字段(Python live 直接 json.loads)
                .andExpect(jsonPath("$.code").doesNotExist())
                // stats 由 Java 重算填充
                .andExpect(jsonPath("$.stats.total").value(2))
                .andExpect(jsonPath("$.stats.arbitration").value(1));
    }

    @Test
    void testCommandPauseAndArbitrate() throws Exception {
        mockMvc.perform(post("/api/dag/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cmd\":\"pause\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.status").value("paused"))
                .andExpect(jsonPath("$.error").doesNotExist());

        mockMvc.perform(post("/api/dag/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cmd\":\"arbitrate\",\"node\":\"C1.dev\",\"owner\":\"code\",\"note\":\"k1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.node").value("C1.dev"))
                .andExpect(jsonPath("$.status").value("running"));

        mockMvc.perform(get("/api/dag"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("paused"))
                .andExpect(jsonPath("$.nodes[1].status").value("running"))
                .andExpect(jsonPath("$.nodes[1].owner").value("code"));
    }

    @Test
    void testCommandRejectedReturnsOkFalse() throws Exception {
        mockMvc.perform(post("/api/dag/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cmd\":\"interrupt\",\"node\":\"A10.general\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.error").isNotEmpty());
    }
}
