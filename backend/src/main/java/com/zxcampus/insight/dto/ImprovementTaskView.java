package com.zxcampus.insight.dto;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A16 管理待办「改进」栏的一条任务：来自丙02 教学监督中未办结的问题。
 * 口径：已指派、老师尚未提交落实说明（ASSIGNED）或管理者尚未办结（EVIDENCE_SUBMITTED），
 * 即 status != CLOSED；已办结（含无需改进直接结束）不计入，已办结后又被重新指派回未办结状态时计入。
 * 补交（乙侧退回后重新提交）属于作业提交口径，不在本名单中统计。
 */
public record ImprovementTaskView(
        long id,
        String title,
        String description,
        String teacherId,
        String teacherName,
        String scopeType,
        String scopeRef,
        String scopeLabel,
        String recordType,
        String recordRef,
        String requirement,
        String status,
        String progress,
        String followUpReason,
        List<String> classIds,
        List<String> classNames,
        List<String> courseVersionIds,
        List<String> courseNames,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
