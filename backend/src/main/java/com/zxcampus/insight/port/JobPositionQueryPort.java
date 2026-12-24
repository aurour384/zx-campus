package com.zxcampus.insight.port;

import java.util.Optional;

/**
 * 平台招聘岗位查询端口：岗位由乙模块（A13）维护，丙只按引用读取来源、职责和技能要求。
 */
public interface JobPositionQueryPort {

    Optional<JobPosition> findById(String positionId);

    default boolean simulated() {
        return false;
    }
}
