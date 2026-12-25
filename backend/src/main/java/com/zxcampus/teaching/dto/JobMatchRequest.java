package com.zxcampus.teaching.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/**
 * 乙07：岗位匹配请求。可选择平台岗位，也可自行填写岗位要求；两者都缺时提示补充。
 * materialIds 必须是本人仍在选择中的材料，服务端不接受任意文本材料。
 */
public record JobMatchRequest(
        String positionId,
        @Size(max = 2000) String jobRequirement,
        @NotEmpty(message = "至少选择一项材料") List<String> materialIds) {
}
