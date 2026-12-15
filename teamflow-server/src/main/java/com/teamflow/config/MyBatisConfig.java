package com.teamflow.config;

import org.apache.ibatis.annotations.Mapper;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/** 只扫描显式标注 @Mapper 的接口；XML 位于 resources/mapper，命名与接口全限定名一致。 */
@Configuration
@MapperScan(basePackages = "com.teamflow", annotationClass = Mapper.class)
public class MyBatisConfig {
}
