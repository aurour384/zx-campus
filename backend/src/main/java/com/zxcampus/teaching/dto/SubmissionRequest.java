package com.zxcampus.teaching.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** 乙03：首次提交。summary 可为空；分支地址只记录地址，不声称留存代码快照。 */
public record SubmissionRequest(
        String summary,
        String repoUrl,
        String branchUrl,
        @NotEmpty List<@Valid Item> items) {

    public record Item(
            @NotBlank String batchItemId,
            String textContent,
            String fileId,
            String externalUrl) {
    }
}
