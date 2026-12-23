import { http } from '@/api/http';
import type {
  ClassCreateRequest,
  ClassView,
  RosterView,
  StudentCreateRequest,
  StudentView,
  TeacherCreateRequest,
  TeacherView,
} from '../types';

export async function fetchTeachers(): Promise<TeacherView[]> {
  const { data } = await http.get<TeacherView[]>('/academic/teachers');
  return data;
}

export async function createTeacher(request: TeacherCreateRequest): Promise<TeacherView> {
  const { data } = await http.post<TeacherView>('/academic/teachers', request);
  return data;
}

export async function bindTeacherAccount(teacherId: string, accountId: string): Promise<TeacherView> {
  const { data } = await http.put<TeacherView>(
    `/academic/teachers/${encodeURIComponent(teacherId)}/account`,
    { accountId },
  );
  return data;
}

export async function fetchClasses(): Promise<ClassView[]> {
  const { data } = await http.get<ClassView[]>('/academic/classes');
  return data;
}

export async function createClass(request: ClassCreateRequest): Promise<ClassView> {
  const { data } = await http.post<ClassView>('/academic/classes', request);
  return data;
}

export async function fetchRoster(classId: string): Promise<RosterView> {
  const { data } = await http.get<RosterView>(`/academic/classes/${encodeURIComponent(classId)}/roster`);
  return data;
}

export async function fetchStudents(): Promise<StudentView[]> {
  const { data } = await http.get<StudentView[]>('/academic/students');
  return data;
}

export async function fetchUnassignedStudents(): Promise<StudentView[]> {
  const { data } = await http.get<StudentView[]>('/academic/students/unassigned');
  return data;
}

export async function createStudent(request: StudentCreateRequest): Promise<StudentView> {
  const { data } = await http.post<StudentView>('/academic/students', request);
  return data;
}

export async function assignStudentClass(studentId: string, classId: string): Promise<StudentView> {
  const { data } = await http.post<StudentView>(
    `/academic/students/${encodeURIComponent(studentId)}/class`,
    { classId },
  );
  return data;
}
