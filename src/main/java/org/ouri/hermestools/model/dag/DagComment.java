package org.ouri.hermestools.model.dag;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.Setter;

/**
 * DAG 节点信箱消息(契约 §1.1).
 * <p>
 * ts 为契约规定的 ISO 8601 带时区字符串;用 String 承载以原样保留外部写入方的格式。
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
@AllArgsConstructor
public class DagComment {

    /** 署名:main|&lt;bot&gt;|system */
    private String by;

    /** 消息类型 */
    private DagCommentKind kind;

    /** 内容 */
    private String text;

    /** 时间戳 */
    private String ts;
}
