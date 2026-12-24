package com.zxcampus.insight.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("insight_recording_evaluation")
public class RecordingEvaluationEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String recordingId;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String sessionRef;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String teachingRequirement;
    private String status;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String transcriptText;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String transcriptVersion;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String transcriptError;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Boolean transcriptSimulated;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String evaluationOutput;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String evaluationVersion;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String evaluationError;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Boolean simulated;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String createdBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getRecordingId() {
        return recordingId;
    }

    public void setRecordingId(String recordingId) {
        this.recordingId = recordingId;
    }

    public String getSessionRef() {
        return sessionRef;
    }

    public void setSessionRef(String sessionRef) {
        this.sessionRef = sessionRef;
    }

    public String getTeachingRequirement() {
        return teachingRequirement;
    }

    public void setTeachingRequirement(String teachingRequirement) {
        this.teachingRequirement = teachingRequirement;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTranscriptText() {
        return transcriptText;
    }

    public void setTranscriptText(String transcriptText) {
        this.transcriptText = transcriptText;
    }

    public String getTranscriptVersion() {
        return transcriptVersion;
    }

    public void setTranscriptVersion(String transcriptVersion) {
        this.transcriptVersion = transcriptVersion;
    }

    public String getTranscriptError() {
        return transcriptError;
    }

    public void setTranscriptError(String transcriptError) {
        this.transcriptError = transcriptError;
    }

    public Boolean getTranscriptSimulated() {
        return transcriptSimulated;
    }

    public void setTranscriptSimulated(Boolean transcriptSimulated) {
        this.transcriptSimulated = transcriptSimulated;
    }

    public String getEvaluationOutput() {
        return evaluationOutput;
    }

    public void setEvaluationOutput(String evaluationOutput) {
        this.evaluationOutput = evaluationOutput;
    }

    public String getEvaluationVersion() {
        return evaluationVersion;
    }

    public void setEvaluationVersion(String evaluationVersion) {
        this.evaluationVersion = evaluationVersion;
    }

    public String getEvaluationError() {
        return evaluationError;
    }

    public void setEvaluationError(String evaluationError) {
        this.evaluationError = evaluationError;
    }

    public Boolean getSimulated() {
        return simulated;
    }

    public void setSimulated(Boolean simulated) {
        this.simulated = simulated;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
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
