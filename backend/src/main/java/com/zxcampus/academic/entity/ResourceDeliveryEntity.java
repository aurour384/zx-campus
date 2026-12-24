package com.zxcampus.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("academic_resource_delivery")
public class ResourceDeliveryEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    @TableField("resource_version_id")
    private Long resourceVersionId;
    @TableField("class_id")
    private Long classId;
    @TableField("teacher_id")
    private Long teacherId;
    @TableField("course_version_id")
    private Long courseVersionId;
    @TableField("outline_item_id")
    private Long outlineItemId;
    @TableField("resource_name")
    private String resourceName;
    @TableField("version_no")
    private Integer versionNo;
    @TableField("repo_url")
    private String repoUrl;
    private String checklist;
    @TableField("file_ref_ids")
    private String fileRefIds;
    private String status;
    @TableField("delivered_by")
    private Long deliveredBy;
    @TableField("delivered_at")
    private LocalDateTime deliveredAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getResourceVersionId() { return resourceVersionId; }
    public void setResourceVersionId(Long resourceVersionId) { this.resourceVersionId = resourceVersionId; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public Long getTeacherId() { return teacherId; }
    public void setTeacherId(Long teacherId) { this.teacherId = teacherId; }
    public Long getCourseVersionId() { return courseVersionId; }
    public void setCourseVersionId(Long courseVersionId) { this.courseVersionId = courseVersionId; }
    public Long getOutlineItemId() { return outlineItemId; }
    public void setOutlineItemId(Long outlineItemId) { this.outlineItemId = outlineItemId; }
    public String getResourceName() { return resourceName; }
    public void setResourceName(String resourceName) { this.resourceName = resourceName; }
    public Integer getVersionNo() { return versionNo; }
    public void setVersionNo(Integer versionNo) { this.versionNo = versionNo; }
    public String getRepoUrl() { return repoUrl; }
    public void setRepoUrl(String repoUrl) { this.repoUrl = repoUrl; }
    public String getChecklist() { return checklist; }
    public void setChecklist(String checklist) { this.checklist = checklist; }
    public String getFileRefIds() { return fileRefIds; }
    public void setFileRefIds(String fileRefIds) { this.fileRefIds = fileRefIds; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public Long getDeliveredBy() { return deliveredBy; }
    public void setDeliveredBy(Long deliveredBy) { this.deliveredBy = deliveredBy; }
    public LocalDateTime getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(LocalDateTime deliveredAt) { this.deliveredAt = deliveredAt; }
}
