package com.zxcampus.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("academic_resource_version")
public class ResourceVersionEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    @TableField("resource_id")
    private Long resourceId;
    @TableField("version_no")
    private Integer versionNo;
    private String checklist;
    @TableField("file_ref_ids")
    private String fileRefIds;
    private String status;
    @TableField("created_at")
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getResourceId() { return resourceId; }
    public void setResourceId(Long resourceId) { this.resourceId = resourceId; }
    public Integer getVersionNo() { return versionNo; }
    public void setVersionNo(Integer versionNo) { this.versionNo = versionNo; }
    public String getChecklist() { return checklist; }
    public void setChecklist(String checklist) { this.checklist = checklist; }
    public String getFileRefIds() { return fileRefIds; }
    public void setFileRefIds(String fileRefIds) { this.fileRefIds = fileRefIds; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
