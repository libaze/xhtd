package com.xhtd;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableAspectJAutoProxy(exposeProxy = true)
@MapperScan("com.xhtd.mapper")
@SpringBootApplication(excludeName = {
        "dev.langchain4j.community.store.embedding.redis.spring.RedisEmbeddingStoreAutoConfiguration"
})
@EnableScheduling
public class XHTDApplication {

    public static void main(String[] args) {
        SpringApplication.run(XHTDApplication.class, args);
    }

}
