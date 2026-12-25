package com.zxcampus.insight.adapter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.zxcampus.academic.service.AcademicCourseService;
import com.zxcampus.academic.service.AcademicDirectoryService;
import com.zxcampus.insight.port.BatchRecordQueryPort;
import com.zxcampus.teaching.service.AssignmentBatchService;
import com.zxcampus.teaching.service.AssignmentSubmissionService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** zx.insight.batch.source 切换：默认样例、显式 teaching、属性缺失均有且仅有一个 BatchRecordQueryPort。 */
class BatchSourceWiringTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withBean(AssignmentBatchService.class, () -> mock(AssignmentBatchService.class))
            .withBean(AssignmentSubmissionService.class, () -> mock(AssignmentSubmissionService.class))
            .withBean(AcademicDirectoryService.class, () -> mock(AcademicDirectoryService.class))
            .withBean(AcademicCourseService.class, () -> mock(AcademicCourseService.class))
            .withUserConfiguration(SampleBatchRecordAdapter.class, TeachingBatchRecordQueryAdapter.class);

    @Test
    void sampleIsDefaultInApplicationYml() {
        runner.withPropertyValues("zx.insight.batch.source=sample")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(BatchRecordQueryPort.class);
                    assertThat(context).doesNotHaveBean(TeachingBatchRecordQueryAdapter.class);
                    assertThat(context.getBean(BatchRecordQueryPort.class))
                            .isInstanceOf(SampleBatchRecordAdapter.class);
                });
    }

    @Test
    void teachingSelectsRealAdapterOnly() {
        runner.withPropertyValues("zx.insight.batch.source=teaching")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(BatchRecordQueryPort.class);
                    assertThat(context).doesNotHaveBean(SampleBatchRecordAdapter.class);
                    assertThat(context.getBean(BatchRecordQueryPort.class))
                            .isInstanceOf(TeachingBatchRecordQueryAdapter.class);
                });
    }

    @Test
    void missingPropertyStillProvidesOneAdapter() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(BatchRecordQueryPort.class);
            assertThat(context).doesNotHaveBean(SampleBatchRecordAdapter.class);
            assertThat(context.getBean(BatchRecordQueryPort.class))
                    .isInstanceOf(TeachingBatchRecordQueryAdapter.class);
        });
    }
}
