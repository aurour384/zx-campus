export interface TeacherView {
  teacherId: string;
  employeeNo: string;
  name: string;
  accountId: string | null;
  teachingDirection: string | null;
  qualification: string | null;
  phone: string | null;
  email: string | null;
  status: string;
}

export interface ClassView {
  classId: string;
  classCode: string;
  name: string;
  headTeacherId: string | null;
  courseVersionId: string | null;
  status: string;
}

export interface StudentView {
  studentId: string;
  studentNo: string;
  name: string;
  major: string | null;
  phone: string | null;
  email: string | null;
  accountId: string | null;
  classId: string | null;
  status: string;
  unassigned: boolean;
}

export interface RosterView {
  classInfo: ClassView;
  headTeacher: TeacherView | null;
  students: StudentView[];
}

export interface TeacherCreateRequest {
  employeeNo: string;
  name: string;
  accountId?: string;
  teachingDirection?: string;
  qualification?: string;
  phone?: string;
  email?: string;
}

export interface ClassCreateRequest {
  classCode: string;
  name: string;
  headTeacherId?: string;
  courseVersionId?: string;
}

export interface StudentCreateRequest {
  studentNo: string;
  name: string;
  major?: string;
  phone?: string;
  email?: string;
  accountId?: string;
  classId?: string;
}
