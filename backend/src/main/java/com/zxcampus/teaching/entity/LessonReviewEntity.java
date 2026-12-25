package com.zxcampus.teaching.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDateTime;

@TableName("academic_lesson_review")
public class LessonReviewEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private Long prepId;
    private Long materialId;
    private String reviewType;
    private String content;
    private Integer late;
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getPrepId() { return prepId; }
    public void setPrepId(Long prepId) { this.prepId = prepId; }
    public Long getMaterialId() { return materialId; }
    public void setMaterialId(Long materialId) { this.materialId = materialId; }
    public String getReviewType() { return reviewType; }
    public void setReviewType(String reviewType) { this.reviewType = reviewType; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public Integer getLate() { return late; }
    public void setLate(Integer late) { this.late = late; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
