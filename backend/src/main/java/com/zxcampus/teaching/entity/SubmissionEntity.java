package com.zxcampus.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("assignment_submission")
public class SubmissionEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long batchId;
    private Long studentId;
    private Long classId;
    private Integer versionNo;
    private String status;
    private LocalDateTime submittedAt;
    private Boolean firstSubmissionFlag;
    private Long previousSubmissionId;
    private String summary;
    private String repoUrl;
    private String branchUrl;
    private Boolean snapshotSaved;
    private String snapshotNote;
    private Long latestReviewId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getBatchId() {
        return batchId;
    }

    public void setBatchId(Long batchId) {
        this.batchId = batchId;
    }

    public Long getStudentId() {
        return studentId;
    }

    public void setStudentId(Long studentId) {
        this.studentId = studentId;
    }

    public Long getClassId() {
        return classId;
    }

    public void setClassId(Long classId) {
        this.classId = classId;
    }

    public Integer getVersionNo() {
        return versionNo;
    }

    public void setVersionNo(Integer versionNo) {
        this.versionNo = versionNo;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public Boolean getFirstSubmissionFlag() {
        return firstSubmissionFlag;
    }

    public void setFirstSubmissionFlag(Boolean firstSubmissionFlag) {
        this.firstSubmissionFlag = firstSubmissionFlag;
    }

    public Long getPreviousSubmissionId() {
        return previousSubmissionId;
    }

    public void setPreviousSubmissionId(Long previousSubmissionId) {
        this.previousSubmissionId = previousSubmissionId;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getRepoUrl() {
        return repoUrl;
    }

    public void setRepoUrl(String repoUrl) {
        this.repoUrl = repoUrl;
    }

    public String getBranchUrl() {
        return branchUrl;
    }

    public void setBranchUrl(String branchUrl) {
        this.branchUrl = branchUrl;
    }

    public Boolean getSnapshotSaved() {
        return snapshotSaved;
    }

    public void setSnapshotSaved(Boolean snapshotSaved) {
        this.snapshotSaved = snapshotSaved;
    }

    public String getSnapshotNote() {
        return snapshotNote;
    }

    public void setSnapshotNote(String snapshotNote) {
        this.snapshotNote = snapshotNote;
    }

    public Long getLatestReviewId() {
        return latestReviewId;
    }

    public void setLatestReviewId(Long latestReviewId) {
        this.latestReviewId = latestReviewId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
