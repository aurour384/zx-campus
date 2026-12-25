package com.zxcampus.academic.dto;

import java.util.List;

public record OutlineImportView(int created, int skipped, List<String> skippedNames, List<OutlineItemView> items) {
}
