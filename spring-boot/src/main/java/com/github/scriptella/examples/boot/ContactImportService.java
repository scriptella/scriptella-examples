package com.github.scriptella.examples.boot;

import java.util.Map;

import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import scriptella.driver.spring.EtlExecutorBean;
import scriptella.execution.ExecutionStatistics;

@Service
public class ContactImportService {
    private final BeanFactory beans;
    private final Resource script;
    private final String sourceSystem;

    public ContactImportService(BeanFactory beans,
                                @Value("classpath:etl/contacts.etl.xml") Resource script,
                                @Value("${import.source-system}") String sourceSystem) {
        this.beans = beans;
        this.script = script;
        this.sourceSystem = sourceSystem;
    }

    public ExecutionStatistics importContacts(String importId) throws Exception {
        return executorFor(importId).execute();
    }

    EtlExecutorBean executorFor(String importId) throws Exception {
        var executor = new EtlExecutorBean();
        executor.setBeanFactory(beans);
        executor.setConfigLocation(script);
        executor.setProperties(Map.of("importId", importId, "sourceSystem", sourceSystem));
        executor.afterPropertiesSet();
        return executor;
    }
}
