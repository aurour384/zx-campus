package com.zxcampus.insight.dto;

/**
 * 学生在一份作业批次中的状态（按最新提交版本推导）。
 * 只有已提交的作品才进入名单状态；未提交草稿不参与统计。
 */
public enum StudentStatus {
    /** 已下发到本人，尚无任何提交 */
    PENDING_SUBMIT,
    /** 最新版本已提交/已补交，等待老师审核 */
    PENDING_REVIEW,
    /** 最新版本被退回，待修改补交 */
    RETURNED,
    /** 最新版本已通过 */
    PASSED
}
