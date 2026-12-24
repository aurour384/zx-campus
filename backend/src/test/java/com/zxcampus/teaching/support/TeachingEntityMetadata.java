package com.zxcampus.teaching.support;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;

/** 单元测试没有 MyBatis 上下文，先注册实体元数据，Lambda 条件构造器才能解析列名。 */
public final class TeachingEntityMetadata {

    private TeachingEntityMetadata() {
    }

    public static void init(Class<?>... entities) {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        for (Class<?> entity : entities) {
            TableInfoHelper.initTableInfo(assistant, entity);
        }
    }
}
