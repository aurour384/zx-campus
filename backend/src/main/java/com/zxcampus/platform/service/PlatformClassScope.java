package com.zxcampus.platform.service;

import java.util.List;

/** 当前活动角色可访问的班级范围。allClasses 为 true 时不受 classIds 限制。 */
public record PlatformClassScope(boolean allClasses, List<Long> classIds) {

    public PlatformClassScope {
        classIds = classIds == null ? List.of() : List.copyOf(classIds);
    }

    public boolean covers(Long classId) {
        return allClasses || (classId != null && classIds.contains(classId));
    }

    public List<String> classIdStrings() {
        return classIds.stream().map(String::valueOf).toList();
    }
}
