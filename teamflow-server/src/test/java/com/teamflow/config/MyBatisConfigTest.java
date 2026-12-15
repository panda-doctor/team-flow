package com.teamflow.config;

import org.apache.ibatis.annotations.Mapper;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.annotation.MapperScan;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MyBatisConfigTest {

    @Test
    void scansOnlyInterfacesExplicitlyAnnotatedAsMappers() {
        MapperScan scan = MyBatisConfig.class.getAnnotation(MapperScan.class);

        assertNotNull(scan);
        assertEquals(Mapper.class, scan.annotationClass());
        assertTrue(Arrays.asList(scan.basePackages()).contains("com.teamflow"));
    }
}
