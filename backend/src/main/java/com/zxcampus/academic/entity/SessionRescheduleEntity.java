package com.zxcampus.academic.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** 甲04：排课改期留痕（旧时间、旧教室、原因、操作人），原场次仅更新当前值、历史不覆盖。 */
@TableName("academic_session_reschedule")
public class SessionRescheduleEntity {

    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    @TableField("session_id")
    private Long sessionId;

    @TableField("class_id")
    private Long classId;

    @TableField("old_session_date")
    private LocalDate oldSessionDate;

    @TableField("old_start_time")
    private LocalTime oldStartTime;

    @TableField("old_end_time")
    private LocalTime oldEndTime;

    @TableField("old_classroom")
    private String oldClassroom;

    @TableField("new_session_date")
    private LocalDate newSessionDate;

    @TableField("new_start_time")
    private LocalTime newStartTime;

    @TableField("new_end_time")
    private LocalTime newEndTime;

    @TableField("new_classroom")
    private String newClassroom;

    private String reason;

    private String operator;

    @TableField("created_at")
    private LocalDateTime createdAt;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getSessionId() { return sessionId; }
    public void setSessionId(Long sessionId) { this.sessionId = sessionId; }
    public Long getClassId() { return classId; }
    public void setClassId(Long classId) { this.classId = classId; }
    public LocalDate getOldSessionDate() { return oldSessionDate; }
    public void setOldSessionDate(LocalDate oldSessionDate) { this.oldSessionDate = oldSessionDate; }
    public LocalTime getOldStartTime() { return oldStartTime; }
    public void setOldStartTime(LocalTime oldStartTime) { this.oldStartTime = oldStartTime; }
    public LocalTime getOldEndTime() { return oldEndTime; }
    public void setOldEndTime(LocalTime oldEndTime) { this.oldEndTime = oldEndTime; }
    public String getOldClassroom() { return oldClassroom; }
    public void setOldClassroom(String oldClassroom) { this.oldClassroom = oldClassroom; }
    public LocalDate getNewSessionDate() { return newSessionDate; }
    public void setNewSessionDate(LocalDate newSessionDate) { this.newSessionDate = newSessionDate; }
    public LocalTime getNewStartTime() { return newStartTime; }
    public void setNewStartTime(LocalTime newStartTime) { this.newStartTime = newStartTime; }
    public LocalTime getNewEndTime() { return newEndTime; }
    public void setNewEndTime(LocalTime newEndTime) { this.newEndTime = newEndTime; }
    public String getNewClassroom() { return newClassroom; }
    public void setNewClassroom(String newClassroom) { this.newClassroom = newClassroom; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getOperator() { return operator; }
    public void setOperator(String operator) { this.operator = operator; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
