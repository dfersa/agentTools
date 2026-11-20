package org.ouri.hermestools;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * HermesTools 启动类.
 * <p>
 * Web 化的 Agent 派单与监控平台(前后端分离),后端入口。
 *
 * @author HermesTools
 * @date 2026-11-20
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class HermesToolsApplication {

    /**
     * 程序入口.
     *
     * @param args 命令行参数
     */
    public static void main(String[] args) {
        SpringApplication.run(HermesToolsApplication.class, args);
    }
}
