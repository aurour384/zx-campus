package com.zxcampus.insight.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("insight_learning_assist_record")
public class LearningAssistRecordEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String studentId;
    private String viewerId;
    private String serviceType;
    private String positionRef;
    private String jobRequirement;
    private String selectedMaterials;
    private String inputText;
    private String resultText;
    private String evidenceBasis;
    private String evidenceGaps;
    private Boolean simulated;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getStudentId() {
        return studentId;
    }

    public void setStudentId(String studentId) {
        this.studentId = studentId;
    }

    public String getViewerId() {
        return viewerId;
    }

    public void setViewerId(String viewerId) {
        this.viewerId = viewerId;
    }

    public String getServiceType() {
        return serviceType;
    }

    public void setServiceType(String serviceType) {
        this.serviceType = serviceType;
    }

    public String getPositionRef() {
        return positionRef;
    }

    public void setPositionRef(String positionRef) {
        this.positionRef = positionRef;
    }

    public String getJobRequirement() {
        return jobRequirement;
    }

    public void setJobRequirement(String jobRequirement) {
        this.jobRequirement = jobRequirement;
    }

    public String getSelectedMaterials() {
        return selectedMaterials;
    }

    public void setSelectedMaterials(String selectedMaterials) {
        this.selectedMaterials = selectedMaterials;
    }

    public String getInputText() {
        return inputText;
    }

    public void setInputText(String inputText) {
        this.inputText = inputText;
    }

    public String getResultText() {
        return resultText;
    }

    public void setResultText(String resultText) {
        this.resultText = resultText;
    }

    public String getEvidenceBasis() {
        return evidenceBasis;
    }

    public void setEvidenceBasis(String evidenceBasis) {
        this.evidenceBasis = evidenceBasis;
    }

    public String getEvidenceGaps() {
        return evidenceGaps;
    }

    public void setEvidenceGaps(String evidenceGaps) {
        this.evidenceGaps = evidenceGaps;
    }

    public Boolean getSimulated() {
        return simulated;
    }

    public void setSimulated(Boolean simulated) {
        this.simulated = simulated;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
