package com.zxcampus.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("academic_course_outline_item")
public class CourseOutlineItemEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("course_version_id")
    private Long courseVersionId;

    @TableField("parent_id")
    private Long parentId;

    private String level;

    private String name;

    @TableField("core_technology")
    private String coreTechnology;

    @TableField("standard_hours")
    private Integer standardHours;

    @TableField("sort_order")
    private Integer sortOrder;

    private String status;

    @TableField("ai_reviewed")
    private Boolean aiReviewed;

    @TableField("created_at")
    private LocalDateTime createdAt;

    @TableField("updated_at")
    private LocalDateTime updatedAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getCourseVersionId() { return courseVersionId; }
    public void setCourseVersionId(Long courseVersionId) { this.courseVersionId = courseVersionId; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getCoreTechnology() { return coreTechnology; }
    public void setCoreTechnology(String coreTechnology) { this.coreTechnology = coreTechnology; }
    public Integer getStandardHours() { return standardHours; }
    public void setStandardHours(Integer standardHours) { this.standardHours = standardHours; }
    public Integer getSortOrder() { return sortOrder; }
    public void setSortOrder(Integer sortOrder) { this.sortOrder = sortOrder; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Boolean getAiReviewed() { return aiReviewed; }
    public void setAiReviewed(Boolean aiReviewed) { this.aiReviewed = aiReviewed; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
