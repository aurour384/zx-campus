package com.zxcampus.teaching.dto;

/** 乙07 · S09：本人履历中可加入求职材料的候选项（已学的课程进度、已提交的作品）。 */
public record JobMaterialCandidateView(
        String materialType,
        String refId,
        String label,
        String detail) {
}
