package com.teamflow.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/** 扫描 Mapper 接口；XML 位于 resources/mapper，命名与接口全限定名一致。 */
@Configuration
@MapperScan("com.teamflow")
public class MyBatisConfig {
}
