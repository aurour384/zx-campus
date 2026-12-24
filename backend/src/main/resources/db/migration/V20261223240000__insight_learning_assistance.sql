-- 丙07 / 3.16 · I12、I02 学习与求职辅助服务（业务页面属乙，这里保存服务结果与依据）
CREATE TABLE insight_learning_assist_record (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    student_id VARCHAR(64) NOT NULL COMMENT '发起学生',
    viewer_id VARCHAR(64) NOT NULL COMMENT '查看者，必须与发起学生一致（结果只返回本人）',
    service_type VARCHAR(24) NOT NULL COMMENT 'QA/INTERVIEW/RESUME/JOB_MATCH',
    position_ref VARCHAR(64) NULL COMMENT '平台岗位引用（乙维护的岗位）',
    job_requirement VARCHAR(1024) NULL COMMENT '岗位要求：自填要求或平台岗位的技能要求',
    selected_materials VARCHAR(1024) NOT NULL COMMENT '本次选定材料引用，逗号分隔',
    input_text VARCHAR(2000) NULL COMMENT '答疑问题或补充说明',
    result_text VARCHAR(4000) NULL COMMENT '服务结果',
    evidence_basis VARCHAR(1024) NULL COMMENT '匹配或回答依据：列明所用材料与岗位',
    evidence_gaps VARCHAR(1024) NULL COMMENT '欠缺的证据说明',
    simulated TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=模拟结果，0=真实调用',
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_learning_assist_student (student_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '学习与求职辅助服务记录：仅使用选定材料，返回依据与缺口';
