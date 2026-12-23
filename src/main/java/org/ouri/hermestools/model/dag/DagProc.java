package org.ouri.hermestools.model.dag;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * DAG 节点运行进程信息(契约 §1,仅 running 时存在).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
@AllArgsConstructor
public class DagProc {

    /** 子进程 id */
    private long pid;

    /** 执行 bot */
    private String bot;
}
