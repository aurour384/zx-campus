package com.zxcampus.insight.port;

/** 读取甲侧主数据目录（班级/课程版本/老师/学生/场次），供 A16 改进待办按班级/课程/批次筛选。 */
public interface OrgDirectoryPort {

    OrgDirectory load();
}
