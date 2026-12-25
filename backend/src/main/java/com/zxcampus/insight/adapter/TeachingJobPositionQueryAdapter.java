package com.zxcampus.insight.adapter;

import com.zxcampus.insight.port.JobPosition;
import com.zxcampus.insight.port.JobPositionQueryPort;
import com.zxcampus.teaching.entity.JobPositionEntity;
import com.zxcampus.teaching.service.JobPositionService;
import java.util.Optional;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 真实岗位适配器：复用乙（teaching）维护的平台招聘岗位，丙07 只按引用读取来源、职责与技能要求。
 * 默认启用（zx.teaching.job.source=teaching），仅返回可匹配（ENABLED）岗位，simulated=false；
 * 设为 sample 时回退 {@link SampleJobPositionQueryPort} 的样例岗位。
 */
@Component
@Primary
@ConditionalOnProperty(prefix = "zx.teaching.job", name = "source", havingValue = "teaching", matchIfMissing = true)
public class TeachingJobPositionQueryAdapter implements JobPositionQueryPort {

    private final JobPositionService positionService;

    public TeachingJobPositionQueryAdapter(JobPositionService positionService) {
        this.positionService = positionService;
    }

    @Override
    public Optional<JobPosition> findById(String positionId) {
        return positionService.findById(positionId)
                .filter(entity -> "ENABLED".equals(entity.getStatus()))
                .map(TeachingJobPositionQueryAdapter::toPort);
    }

    private static JobPosition toPort(JobPositionEntity entity) {
        return new JobPosition(
                String.valueOf(entity.getId()), entity.getTitle(), entity.getSource(),
                entity.getDuties(), entity.getSkillRequirements(), false);
    }
}
