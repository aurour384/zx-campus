package com.zxcampus.academic.dto;

import java.util.List;

public record RosterView(ClassView classInfo, TeacherView headTeacher, List<StudentView> students) {
}
