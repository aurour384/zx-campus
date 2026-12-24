package com.zxcampus.insight.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("insight_ai_skill_version")
public class AiSkillVersionEntity {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long skillId;
    private String version;
    private String status;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String configText;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String testOutput;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String testFailureReason;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String testedBy;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDateTime testedAt;
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Boolean simulated;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getSkillId() {
        return skillId;
    }

    public void setSkillId(Long skillId) {
        this.skillId = skillId;
    }

    public String getVersion() {
        return version;
    }

    public void setVersion(String version) {
        this.version = version;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getConfigText() {
        return configText;
    }

    public void setConfigText(String configText) {
        this.configText = configText;
    }

    public String getTestOutput() {
        return testOutput;
    }

    public void setTestOutput(String testOutput) {
        this.testOutput = testOutput;
    }

    public String getTestFailureReason() {
        return testFailureReason;
    }

    public void setTestFailureReason(String testFailureReason) {
        this.testFailureReason = testFailureReason;
    }

    public String getTestedBy() {
        return testedBy;
    }

    public void setTestedBy(String testedBy) {
        this.testedBy = testedBy;
    }

    public LocalDateTime getTestedAt() {
        return testedAt;
    }

    public void setTestedAt(LocalDateTime testedAt) {
        this.testedAt = testedAt;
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

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
