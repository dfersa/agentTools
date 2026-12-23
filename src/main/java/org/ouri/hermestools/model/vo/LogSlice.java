package org.ouri.hermestools.model.vo;

import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * 日志行片段(log 接口断点续读用).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class LogSlice {

    /** 当前日志总行数 */
    private long totalLines;

    /** 本次返回的起始行号(0 起) */
    private long fromLine;

    /** 行内容 */
    private List<String> lines;
}
