package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.JobPosition;
import com.zxcampus.insight.port.JobPositionQueryPort;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * 平台岗位样例适配器（模拟，不是乙模块的真实岗位数据）。
 * 乙维护岗位（A13）后替换为真实适配器。
 */
@Component
public class SampleJobPositionQueryPort implements JobPositionQueryPort {

    private final Map<String, JobPosition> positions = Map.of(
            "job-backend-01", new JobPosition(
                    "job-backend-01", "Java 后端开发实习生", "校园招聘平台",
                    "参与教学平台后端接口开发与测试", "Java、Spring Boot、MySQL、接口测试", true),
            "job-frontend-01", new JobPosition(
                    "job-frontend-01", "前端开发实习生", "校园招聘平台",
                    "参与教学平台页面开发与联调", "Vue 3、TypeScript、Element Plus、单元测试", true));

    @Override
    public boolean simulated() {
        return true;
    }

    @Override
    public Optional<JobPosition> findById(String positionId) {
        return Optional.ofNullable(positions.get(positionId));
    }
}
