package com.zxcampus.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

@TableName("assignment_submission_item")
public class SubmissionItemEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long submissionId;
    private Long batchItemId;
    private String itemType;
    private String textContent;
    private String fileId;
    private String externalUrl;
    private Boolean missingFlag;
    private Integer sortNo;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSubmissionId() {
        return submissionId;
    }

    public void setSubmissionId(Long submissionId) {
        this.submissionId = submissionId;
    }

    public Long getBatchItemId() {
        return batchItemId;
    }

    public void setBatchItemId(Long batchItemId) {
        this.batchItemId = batchItemId;
    }

    public String getItemType() {
        return itemType;
    }

    public void setItemType(String itemType) {
        this.itemType = itemType;
    }

    public String getTextContent() {
        return textContent;
    }

    public void setTextContent(String textContent) {
        this.textContent = textContent;
    }

    public String getFileId() {
        return fileId;
    }

    public void setFileId(String fileId) {
        this.fileId = fileId;
    }

    public String getExternalUrl() {
        return externalUrl;
    }

    public void setExternalUrl(String externalUrl) {
        this.externalUrl = externalUrl;
    }

    public Boolean getMissingFlag() {
        return missingFlag;
    }

    public void setMissingFlag(Boolean missingFlag) {
        this.missingFlag = missingFlag;
    }

    public Integer getSortNo() {
        return sortNo;
    }

    public void setSortNo(Integer sortNo) {
        this.sortNo = sortNo;
    }
}
