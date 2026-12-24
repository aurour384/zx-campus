package com.zxcampus.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("academic_teaching_assignment")
public class TeachingAssignmentEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("training_plan_id")
    private Long trainingPlanId;

    @TableField("course_version_id")
    private Long courseVersionId;

    @TableField("outline_item_id")
    private Long outlineItemId;

    @TableField("teacher_id")
    private Long teacherId;

    private String status;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTrainingPlanId() { return trainingPlanId; }
    public void setTrainingPlanId(Long trainingPlanId) { this.trainingPlanId = trainingPlanId; }
    public Long getCourseVersionId() { return courseVersionId; }
    public void setCourseVersionId(Long courseVersionId) { this.courseVersionId = courseVersionId; }
    public Long getOutlineItemId() { return outlineItemId; }
    public void setOutlineItemId(Long outlineItemId) { this.outlineItemId = outlineItemId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
