package org.ouri.hermestools.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.ouri.hermestools.config.AppProperties;
import org.ouri.hermestools.model.dag.DagNode;
import org.ouri.hermestools.model.dag.DagNodeStatus;
import org.ouri.hermestools.model.dag.DagState;
import org.ouri.hermestools.model.dto.DagCommandRequest;
import org.ouri.hermestools.model.vo.DagCommandResponse;
import org.ouri.hermestools.service.impl.DagServiceImpl;
import org.ouri.hermestools.store.DagFileStore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * DAG 引擎服务单元测试(契约 dag-contract.md v1 状态机).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
class DagServiceTest {

    /** 每个用例独立的临时数据目录 */
    @TempDir
    Path tempDir;

    /** 契约形状样例(六态覆盖、无 stats——Python init 现状,验证 Java 读时重算) */
    private static final String SAMPLE_JSON = """
            {
              "version": 1,
              "task": "联调样例",
              "requirement": "覆盖六态",
              "created": "2026-11-21T10:00:00+08:00",
              "updated": "2026-11-21T10:35:07+08:00",
              "state": "running",
              "nodes": [
                {"id":"A10.general","title":"解析","type":"general","status":"passed","deps":[],
                 "owner":"code","assign_ts":null,"started":null,"finished":null,"attempts":1,
                 "proc":null,"comments":[],"result":{"ok":true,"summary":"完成","artifacts":[]}},
                {"id":"A5.dev","title":"流式","type":"dev","status":"running","deps":["A10.general"],
                 "owner":"code","assign_ts":"2026-11-21T10:30:00+08:00","started":null,"finished":null,
                 "attempts":1,"proc":{"pid":123,"bot":"code"},"comments":[],"result":null},
                {"id":"C1.dev","title":"裁定","type":"dev","status":"arbitration","deps":["A5.dev"],
                 "owner":null,"assign_ts":null,"started":null,"finished":null,"attempts":0,
                 "proc":null,"comments":[],"result":null},
                {"id":"C2.dev","title":"待派","type":"dev","status":"pending","deps":["C1.dev"],
                 "owner":null,"assign_ts":null,"started":null,"finished":null,"attempts":0,
                 "proc":null,"comments":[],"result":null},
                {"id":"B12.dev","title":"打断","type":"dev","status":"interrupted","deps":["A5.dev"],
                 "owner":"winbot","assign_ts":null,"started":null,"finished":null,"attempts":1,
                 "proc":null,"comments":[],"result":null},
                {"id":"B3.dev","title":"失败","type":"dev","status":"failed","deps":["A5.dev"],
                 "owner":"code","assign_ts":null,"started":null,"finished":null,"attempts":2,
                 "proc":null,"comments":[],"result":{"ok":false,"summary":"越界","artifacts":[]}}
              ]
            }
            """;

    private DagService dagService;

    /**
     * 每个用例前重建样例文件与服务实例.
     *
     * @throws Exception 写样例文件失败
     */
    @BeforeEach
    void setUp() throws Exception {
        AppProperties properties = new AppProperties();
        properties.getDag().setFilePath(tempDir.resolve("dag.json").toString());
        Files.createDirectories(tempDir);
        Files.writeString(tempDir.resolve("dag.json"), SAMPLE_JSON, StandardCharsets.UTF_8);
        dagService = new DagServiceImpl(new DagFileStore(properties), new DagEventPublisher());
    }

    @Test
    void testGetDagRecomputesStats() {
        DagState state = dagService.getDag();
        assertEquals("联调样例", state.getTask());
        assertNotNull(state.getStats());
        assertEquals(6, state.getStats().getTotal());
        assertEquals(1, state.getStats().getPassed());
        assertEquals(1, state.getStats().getRunning());
        assertEquals(1, state.getStats().getPending());
        assertEquals(1, state.getStats().getArbitration());
        assertEquals(1, state.getStats().getFailed());
    }

    @Test
    void testPauseAndResumeTask() {
        DagCommandResponse paused = dagService.executeCommand(new DagCommandRequest("pause", null, null, null, null, null, null));
        assertTrue(paused.ok());
        assertEquals("paused", paused.status());
        assertEquals("paused", dagService.getDag().getState().toValue());

        DagCommandResponse resumed = dagService.executeCommand(new DagCommandRequest("resume", null, null, null, null, null, null));
        assertEquals("running", resumed.status());
    }

    @Test
    void testInterruptOnlyRunningOrPending() {
        DagCommandResponse ok = dagService.executeCommand(
                new DagCommandRequest("interrupt", "C2.dev", null, "测试打断", null, null, null));
        assertTrue(ok.ok());
        assertEquals("interrupted", ok.status());
        DagState state = dagService.getDag();
        DagNode node = findNode(state, "C2.dev");
        assertEquals(DagNodeStatus.INTERRUPTED, node.getStatus());
        assertFalse(node.getComments().isEmpty());
        // 消息格式与看板 Python 端一致:"打断: <原因>"
        assertEquals("打断: 测试打断", node.getComments().get(node.getComments().size() - 1).getText());

        DagCommandResponse rejected = dagService.executeCommand(
                new DagCommandRequest("interrupt", "A10.general", null, null, null, null, null));
        assertFalse(rejected.ok());
        assertTrue(rejected.error().contains("不可打断"));
    }

    @Test
    void testArbitrateOnlyArbitration() {
        DagCommandResponse ok = dagService.executeCommand(
                new DagCommandRequest("arbitrate", "C1.dev", "winbot", "涉及进程树", null, null, null));
        assertTrue(ok.ok());
        assertEquals("running", ok.status());
        DagNode node = findNode(dagService.getDag(), "C1.dev");
        assertEquals("winbot", node.getOwner());
        assertEquals(1, node.getAttempts());
        assertEquals(DagNodeStatus.RUNNING, node.getStatus());
        assertNotNull(node.getStarted());

        DagCommandResponse rejected = dagService.executeCommand(
                new DagCommandRequest("arbitrate", "A10.general", "code", null, null, null, null));
        assertFalse(rejected.ok());
        assertTrue(rejected.error().contains("不可裁定"));
    }

    @Test
    void testRedispatchOnlyFailedOrInterrupted() {
        DagCommandResponse ok = dagService.executeCommand(
                new DagCommandRequest("redispatch", "B12.dev", null, null, "换个方式清理", null, null));
        assertTrue(ok.ok());
        assertEquals("pending", ok.status());
        DagNode node = findNode(dagService.getDag(), "B12.dev");
        assertEquals(DagNodeStatus.PENDING, node.getStatus());
        assertEquals(2, node.getAttempts());
        assertNull(node.getResult());

        DagCommandResponse rejected = dagService.executeCommand(
                new DagCommandRequest("redispatch", "A10.general", null, null, null, null, null));
        assertFalse(rejected.ok());
        assertTrue(rejected.error().contains("不可重派"));
    }

    @Test
    void testAddComment() {
        DagCommandResponse ok = dagService.executeCommand(
                new DagCommandRequest("addComment", "A5.dev", null, null, null, "上游已就绪", "main"));
        assertTrue(ok.ok());
        DagNode node = findNode(dagService.getDag(), "A5.dev");
        assertEquals("上游已就绪", node.getComments().get(node.getComments().size() - 1).getText());
        assertEquals("main", node.getComments().get(node.getComments().size() - 1).getBy());
    }

    @Test
    void testUnknownAndMissing() {
        assertFalse(dagService.executeCommand(
                new DagCommandRequest("no-such-cmd", null, null, null, null, null, null)).ok());
        assertFalse(dagService.executeCommand(
                new DagCommandRequest("interrupt", "NOPE.dev", null, null, null, null, null)).ok());
        assertFalse(dagService.executeCommand(
                new DagCommandRequest("interrupt", null, null, null, null, null, null)).ok());
    }

    @Test
    void testCommandPersistsToDiskAtomically() {
        dagService.executeCommand(new DagCommandRequest("pause", null, null, null, null, null, null));
        // 模拟重启:全新服务实例从盘上读
        AppProperties properties = new AppProperties();
        properties.getDag().setFilePath(tempDir.resolve("dag.json").toString());
        DagService restarted = new DagServiceImpl(new DagFileStore(properties), new DagEventPublisher());
        assertEquals("paused", restarted.getDag().getState().toValue());
        // 临时文件不残留
        assertFalse(Files.exists(tempDir.resolve("dag.json.tmp")));
    }

    /**
     * 按节点 id 找节点.
     *
     * @param state  全量状态
     * @param nodeId 节点 id
     * @return 节点
     */
    private DagNode findNode(DagState state, String nodeId) {
        return state.getNodes().stream()
                .filter(n -> n.getId().equals(nodeId))
                .findFirst()
                .orElseThrow();
    }
}
