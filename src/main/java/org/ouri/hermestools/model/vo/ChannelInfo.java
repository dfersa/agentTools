package org.ouri.hermestools.model.vo;

import lombok.Getter;
import lombok.Setter;

/**
 * 渠道信息(清单接口用).
 *
 * @author HermesTools
 * @date 2026-11-21
 */
@Getter
@Setter
public class ChannelInfo {

    /** 渠道 id */
    private String id;

    /** 显示名 */
    private String name;

    /** 是否已实现 */
    private boolean implemented;

    /** 是否启用(配置) */
    private boolean enabled;

    /** 是否有消息正在处理 */
    private boolean busy;
}
